package io.github.carstenartur.postscript;

import java.util.*;
import io.github.carstenartur.postscript.Interpreter.State;
import io.github.carstenartur.postscript.Interpreter.State.CompositeChar;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.Interpreter.*;
import io.github.carstenartur.postscript.Interpreter.Dictionary;

/** Text layout, glyph execution and path construction for one interpreter job. */
final class TextOperators {
    private final State state;
    private final FontManager fonts;
    private final FontMetricsProvider fontMetrics;
    private final LanguageLevel languageLevel;

    TextOperators(State state,FontMetricsProvider fontMetrics,LanguageLevel languageLevel){
        this.state=state;
        this.fonts=state.fontManager;
        this.mapping=new CompositeMapping(state,languageLevel);
        this.fontMetrics=fontMetrics;
        this.languageLevel=languageLevel;
    }

    private Type3GlyphCache.Metrics glyphMetrics;
    private GlyphPath glyphPath;
    private int builderDepth;
    private boolean outerCacheDevice;

    boolean buildingGlyph(){return glyphMetrics!=null;}

    boolean collectCurrentPath(GraphicsModel.Paint paint){
        return glyphPath!=null&&collectPath(state.graphics.currentPath(),paint);
    }

    boolean collectPath(List<GraphicsModel.Segment> path,GraphicsModel.Paint paint){
        if(glyphPath==null)return false;
        glyphPath.capture(path,paint);
        return true;
    }

    private boolean strokeFont(){
        return integer(fonts.currentFont.get("FontType"))==1
                &&fonts.currentFont.get("PaintType") instanceof Number mode&&mode.doubleValue()==2;
    }

    private List<GraphicsModel.Segment> paintedOutline(List<GraphicsModel.Segment> path){
        if(!strokeFont()||path.isEmpty())return path;
        // StrokeWidth is a glyph-space distance. Expand before FontMatrix
        // placement so shear and nonuniform scaling affect the whole stroke.
        var pen=new GraphicsModel.Drawing(path,GraphicsModel.Paint.STROKE,state.graphics.color(),
                number(fonts.currentFont.getOrDefault("StrokeWidth",0d)),GraphicsModel.Matrix.identity());
        return new PortablePathResolver().strokeBoundary(pen,4096);
    }

    private void paintSingleGlyph(FontMetricsProvider.Glyph glyph,int depth){
        if(glyphPath!=null||!fontMetrics.individualGlyphs()||state.graphics.patternSpace()){
            paintTextOutline(glyph.advance(),glyph.path(),depth);
            return;
        }
        var origin=state.graphics.currentPoint();
        var transform=state.matrix(fonts.currentFont.get("FontMatrix"));
        state.graphics.paintGlyph(glyph.path(),origin,transform);
        advanceText(origin,transform,glyph.advance());
    }

    private void showGlyphOperand(Object operand,int depth){
        if(fonts.currentFont==null)throw error("invalidfont");
        if(!fonts.currentFont.containsKey("CIDFontType")||fonts.currentFont.cidLeaf){
            if(!(operand instanceof Name name))throw error("typecheck");
            state.graphics.requireCurrent();
            glyphShow(name,depth);
            return;
        }
        int cid=integer(operand);
        if(cid<0||cid>65535)throw error("rangecheck");
        state.graphics.requireCurrent();
        var source=fonts.currentFont;
        if(integer(source.get("CIDFontType"))==1){
            type3Glyph(procedure(source.get("BuildGlyph")),(double)cid,depth);
            return;
        }
        var parent=new Dictionary();
        parent.put("FontMatrix",List.of(1d,0d,0d,1d,0d,0d));
        parent.put("WMode",source.getOrDefault("WMode",0d));
        var item=state.cmaps.cidCharacter(parent,source,state.cmaps.missingCid(source,cid)?0:cid,1);
        try{fonts.currentFont=item.font();showText(item.text(),depth+1);}
        finally{fonts.currentFont=source;}
    }
    private void glyphShow(Name name,int depth) {
        if(state.graphics.collectText())state.graphics.unknownText();
        if(fonts.currentFont==null)throw error("invalidfont");
        auditTextFont();
        var sink=state.graphics.fontSink();
        if (sink!=null) {
            int missing=HostGlyphs.text(name.text())==null ? 1 : 0;
            inspectFont(sink,1-missing,missing);
        }
        int type=integer(fonts.currentFont.get("FontType"));
        if(FontSetProgram.indexed(type)){
            showIndexedGlyph(name,name,depth);return;
        }
        if(number(fonts.currentFont.get("FontType"))==1){
            var glyph=type1NamedGlyph(name,true);
            paintTextOutline(glyph.advance(),glyph.path(),depth);return;
        }
        if(number(fonts.currentFont.get("FontType"))!=3) throw error("invalidfont");
        if(fonts.currentFont.get("BuildGlyph") instanceof Procedure builder)type3Glyph(builder,name,depth);
        else{
            var encoding=fontEncoding();
            state.readable(encoding);
            int code=GlyphPath.lookup(encoding,name,state::tick);
            type3Glyph(procedure(fonts.currentFont.get("BuildChar")),(double)code,depth);
        }
    }
    private String hostText(String family,String glyph){
        String unicode=HostGlyphs.text(glyph);
        return unicode==null?null:fontMetrics.glyphText(family,glyph,unicode);
    }
    private FontMetricsProvider.Glyph type1NamedGlyph(Name name,boolean outlines){
        var program=state.programs.nativeFont();
        if(program==null){
            String font=type1Name(1),text=hostText(font,name.text());
            if(text==null){
                if(languageLevel==LanguageLevel.COMPATIBILITY)throw error("undefined: glyph");
                return undefinedHostGlyph();
            }
            return withMetrics(name,fontMetrics.advance(font,text),outlines?fontMetrics.outline(font,text):List.of());
        }
        var raw=program.glyph(name.text());
        return withMetrics(name,raw.advance(),outlines?raw.path():List.of());
    }
    private void type3Glyph(Procedure builder,Object argument,int depth){
        buildGlyph(builder,argument,depth,false);
    }

    private void buildGlyph(Procedure builder,Object argument,int depth,boolean charString){
        if(builderDepth>=8)throw error("limitcheck");
        var origin=state.graphics.currentPoint();
        var fontMatrix=state.matrix(fonts.currentFont.get("FontMatrix"));
        var ctm=state.graphics.matrix();
        var key=Type3GlyphCache.Key.of(argument,ctm,fontMatrix,verticalFont());
        var position=ctm.apply(origin.x(),origin.y());
        var cached=charString||glyphPath!=null?null:state.stencils.find(fonts.currentFont,key);
        if(cached!=null&&!state.graphics.patternSpace()&&state.graphics.colors().transfer.isIdentity()){
            var mask=cached.mask();
            for(int i=0;i<mask.height();i++)state.tick();
            state.graphics.image(new RasterImage(mask,position));
            advanceText(origin,fontMatrix,new GraphicsModel.Point(cached.x(),cached.y()));
            return;
        }
        int before=state.graphics.drawingCount();
        var metrics=new Type3GlyphCache.Metrics();
        var previous=fonts.selection();
        // Each BuildChar or BuildGlyph owns a width. A child still paints
        // into the parent's cache device, even when it uses setcharwidth.
        var outerMetrics=glyphMetrics;
        boolean guarded=outerCacheDevice;
        state.graphics.save();
        builderDepth++;
        outerCacheDevice=guarded||outerMetrics!=null&&outerMetrics.cacheDevice;
        glyphMetrics=metrics;
        try {
            // PLRM §8.2, setstrokeadjust. Type 3 builders start with adjustment off.
            state.graphics.strokeAdjust(false);
            state.graphics.concat(new GraphicsModel.Matrix(1,0,0,1,origin.x(),origin.y()));
            state.graphics.concat(fontMatrix);
            state.graphics.clear();
            if(charString)runCharString(builder,argument,depth);
            else{
                state.push(fonts.currentFont);state.push(argument);
                state.runProcedure(builder,depth+1);
            }
            if(!metrics.defined) throw error("invalidfont");
        } finally {
            builderDepth--;
            outerCacheDevice=guarded;
            glyphMetrics=outerMetrics;
            fonts.restoreSelection(previous);
            state.graphics.restore();
        }
        RasterImage image;
        if(!charString&&metrics.cacheDevice&&cached==null&&glyphPath==null
                &&(image=state.graphics.markGlyphStencil(before,position))!=null){
            state.stencils.store(fonts.currentFont,key,metrics,image,state.glyphBudget);
        }
        advanceText(origin,fontMatrix,new GraphicsModel.Point(metrics.x,metrics.y));
    }
    private void glyphWidth(double x,double y) {
        if(glyphMetrics==null)throw error("undefined");
        glyphMetrics.width(x,y);
    }
    private boolean verticalFont(){
        return fonts.currentFont!=null&&integer(fonts.currentFont.getOrDefault("WMode",0.0))==1;
    }
    private void cacheDevice(boolean dual){
        double vy=0,vx=0,w1y=0,w1x=0;
        if(dual){
            vy=state.stack.popNumber();vx=state.stack.popNumber();
            w1y=state.stack.popNumber();w1x=state.stack.popNumber();
        }
        double top=state.stack.popNumber(),right=state.stack.popNumber();
        double bottom=state.stack.popNumber(),left=state.stack.popNumber();
        double w0y=state.stack.popNumber(),w0x=state.stack.popNumber();
        if(dual&&verticalFont()){
            glyphWidth(w1x,w1y);
            state.graphics.concat(new GraphicsModel.Matrix(1,0,0,1,-vx,-vy));
        }else glyphWidth(w0x,w0y);
        glyphMetrics.bounds(state.graphics.matrix(),left,bottom,right,top);
    }
    void checkGlyphPaint(){
        if(outerCacheDevice||glyphMetrics!=null&&glyphMetrics.cacheDevice)throw error("undefined");
    }
    // A mapping gap means no reliable Unicode label, even when a glyph paints.
    private void inspectFont(AnalysisSink sink,int mapped,int missing) {
        if (state.noAccessObjects.contains(fonts.currentFont) || state.executeOnlyObjects.contains(fonts.currentFont)) return;
        String name=fonts.currentFont.get("FontName") instanceof Name face ? face.text() : "(unnamed)";
        String label=fonts.substitution(fonts.currentFont);
        sink.font(label==null ? name : label,label!=null,mapped,missing);
    }
    private void displayedText(int type,String text) {
        boolean collect=state.graphics.collectText();
        var sink=state.graphics.fontSink();
        if (!collect && sink==null) return;
        int missing=0;
        if ((type==1 || FontSetProgram.indexed(type)) && !fonts.currentFont.containsKey("__CIDGlyph")
                && fonts.currentFont.get("Encoding") instanceof List<?> codes) {
            var mapped=new StringBuilder();
            for (int i=0;i<text.length();i++) {
                int code=text.charAt(i);
                String value=code<codes.size() && codes.get(code) instanceof Name key
                        ? HostGlyphs.text(key.text()) : null;
                if (value==null) {
                    if (collect) state.graphics.unknownText();
                    if (sink==null) return;
                    missing++;
                    collect=false;
                } else if (collect) mapped.append(value);
            }
            if (collect) state.graphics.textRun(mapped.toString());
        } else {
            if (collect) state.graphics.unknownText();
            missing=text.length();
        }
        if (sink!=null && !text.isEmpty()) inspectFont(sink,text.length()-missing,missing);
    }

    private void auditTextFont() {
        if (!state.graphics.auditing() || state.noAccessObjects.contains(fonts.currentFont)
                || state.executeOnlyObjects.contains(fonts.currentFont)) return;
        if (fonts.currentFont.get("FontName") instanceof Name face) state.graphics.resource("font",face.text());
        if (fonts.currentFont.get("FontType") instanceof Number kind && kind.intValue()==1
                && fonts.currentFont.get("FontMatrix") instanceof List<?> values && values.size()==6
                && values.get(2) instanceof Number x && values.get(3) instanceof Number y) {
            var m=state.graphics.matrix();
            state.graphics.resource("font-size-pt",Double.toString(1000*Math.hypot(
                    m.a()*x.doubleValue()+m.c()*y.doubleValue(),m.b()*x.doubleValue()+m.d()*y.doubleValue())));
        }
        String label = fonts.substitution(fonts.currentFont);
        if (label != null) state.graphics.resource("substitution",label);
    }
    private List<?> fontEncoding(){
        if(!(fonts.currentFont.get("Encoding") instanceof List<?> encoding))throw error("invalidfont");
        return encoding;
    }
    private static Name encodedGlyph(List<?> encoding,int code){
        if(code>=encoding.size()||!(encoding.get(code) instanceof Name name))throw error("invalidfont");
        return name;
    }
    private void appendGlyph(List<GraphicsModel.Segment> path,List<GraphicsModel.Segment> outline,
                             double dx,double dy){
        for(var segment:outline){
            state.tick();
            path.add(switch(segment){
                case GraphicsModel.Move(var p)->new GraphicsModel.Move(offsetPoint(p,dx,dy));
                case GraphicsModel.Line(var p)->new GraphicsModel.Line(offsetPoint(p,dx,dy));
                case GraphicsModel.Curve(var a,var b,var p)->new GraphicsModel.Curve(
                        offsetPoint(a,dx,dy),offsetPoint(b,dx,dy),offsetPoint(p,dx,dy));
                case GraphicsModel.Close ignored->segment;
            });
        }
    }
    private static GraphicsModel.Point offsetPoint(GraphicsModel.Point p,double dx,double dy){
        return new GraphicsModel.Point(p.x()+dx,p.y()+dy);
    }
    // PLRM §5.9.3. A replacement gets a code for show and a name for glyphshow.
    private void runCharString(Procedure builder,Object argument,int depth){
        var saved=new ArrayList<>(state.dictionaries);
        try{
            state.enter(state.system);
            state.enter(fonts.currentFont);
            state.push(argument);
            state.runProcedure(builder,depth+1);
        }finally{
            state.restoreDictionaries(saved);
        }
    }

    private boolean copiedIndices(int type){
        return (type==2||type==14)&&fonts.currentFont.get("CharStrings") instanceof Dictionary chars
                &&chars.copiedIndices;
    }

    private static Object description(Dictionary chars,Name name){
        Object value=chars.get(name.text());
        if(value==null)value=chars.get(".notdef");
        if(value==null)throw error("invalidfont");
        return value;
    }

    private void showIndexedGlyph(Name name,Object argument,int depth){
        if(fonts.currentFont.get("CharStrings") instanceof Dictionary chars&&chars.copiedIndices
                &&description(chars,name) instanceof Procedure builder)
            buildGlyph(builder,argument,depth,true);
        else paintSingleGlyph(indexedGlyph(name,true),depth);
    }

    private FontMetricsProvider.Glyph indexedGlyph(Name name,boolean outline){
        if(!(fonts.currentFont.get("CharStrings") instanceof Dictionary glyphs))throw error("invalidfont");
        int glyph=integer(description(glyphs,name));
        int type=integer(fonts.currentFont.get("FontType"));
        if(type==2||type==14){
            if(glyphs.indexedProgram==null||glyphs.indexedProgram.fontType()!=type)
                throw error("invalidfont: missing FontSet program");
            var result=state.programs.indexedGlyph(glyphs.indexedProgram,glyph,outline);
            return withMetrics(name,result.advance(),result.path());
        }
        state.programs.dependOn(fonts.currentFont);state.programs.dependOn(glyphs);
        return state.programs.embeddedGlyph(glyph,outline);
    }
    private FontMetricsProvider.Glyph indexedText(String text,boolean outlines){
        if(fonts.currentFont.containsKey("__CIDGlyph")){
            int glyph=integer(fonts.currentFont.get("__CIDGlyph"));
            if(fonts.currentFont.cffProgram!=null)
                return state.programs.indexedGlyph(fonts.currentFont.cffProgram,glyph,outlines);
            return state.programs.embeddedGlyph(glyph,outlines);
        }
        var encoding=fontEncoding();
        return assembleGlyphs(text,outlines,code->{
            state.tick();
            return indexedGlyph(encodedGlyph(encoding,code),outlines);
        });
    }
    private FontMetricsProvider.Glyph assembleGlyphs(String text,boolean outlines,
            java.util.function.IntFunction<FontMetricsProvider.Glyph> lookup){
        double x=0,y=0;
        List<GraphicsModel.Segment> path=outlines?new ArrayList<>():List.of();
        for(int i=0;i<text.length();i++){
            var glyph=lookup.apply(text.charAt(i));
            if(outlines)appendGlyph(path,glyph.path(),x,y);
            x+=glyph.advance().x();y+=glyph.advance().y();
        }
        return new FontMetricsProvider.Glyph(new GraphicsModel.Point(x,y),path);
    }
    private void paintBitmapGlyph(int depth){
        var glyph=fonts.currentFont.bitmapGlyph;
        var origin=state.graphics.currentPoint();
        var transform=state.matrix(fonts.currentFont.get("FontMatrix"));
        boolean vertical=integer(fonts.currentFont.get("WMode"))==1;
        if(glyph.mask().length!=0){
            var corner=glyph.corner(vertical);
            var placement=state.graphics.matrix().concat(new GraphicsModel.Matrix(1,0,0,1,origin.x(),origin.y()))
                    .concat(transform).concat(new GraphicsModel.Matrix(1,0,0,1,corner.x(),corner.y()));
            state.images.paintSamples(RasterImage.Format.MASK8,glyph.width(),glyph.height(),glyph.mask(),placement,depth,false);
        }
        advanceText(origin,transform,glyph.advance(vertical));
    }
    final CompositeMapping mapping;
    private void showUnit(CompositeMapping.Unit unit,int depth){
        if(number(fonts.currentFont.get("FontType"))!=0){
            showText(unit.bytes(),depth);
            return;
        }
        var previous=fonts.selection();
        if(fonts.rootFont==null)fonts.rootFont=fonts.currentFont;
        try{
            var item=mapping.resolve(previous.current(),unit);
            fonts.currentFont=item.font();
            if(item.glyph()!=null)glyphShow(item.glyph(),depth+1);
            else showText(item.text(),depth+1);
        }finally{fonts.restoreSelection(previous);}
    }
    private void forEachDescendant(String text,java.util.function.Consumer<CompositeChar> action){
        var saved=fonts.selection();
        if(fonts.rootFont==null)fonts.rootFont=fonts.currentFont;
        try{
            for(var unit:mapping.units(text)){
                var item=mapping.resolve(saved.current(),unit);
                fonts.currentFont=item.font();
                try{action.accept(item);}
                finally{fonts.currentFont=saved.current();}
            }
        }finally{fonts.restoreSelection(saved);}
    }
    private record ProxyGlyph(int code,int cid){}
    private ProxyGlyph proxyGlyph;

    private void showText(String text,int depth) {
        if(proxyGlyph!=null&&text.length()==1&&text.charAt(0)==proxyGlyph.code()
                &&fonts.currentFont!=null&&fonts.currentFont.containsKey("CIDFontType")&&!fonts.currentFont.cidLeaf){
            var proxy=proxyGlyph;
            proxyGlyph=null;
            try{showGlyphOperand((double)proxy.cid(),depth+1);}
            finally{proxyGlyph=proxy;}
            return;
        }
        if(fonts.currentFont==null)throw error("invalidfont");
        int type=integer(fonts.currentFont.get("FontType"));
        if(type==0){
            forEachDescendant(text,item->{
                if(item.glyph()!=null)glyphShow(item.glyph(),depth+1);
                else showText(item.text(),depth+1);
            });
            return;
        }
        if (!text.isEmpty()) auditTextFont();
        displayedText(type,text);
        if(fonts.currentFont.bitmapGlyph!=null){paintBitmapGlyph(depth);return;}
        if(type==1&&glyphPath==null&&fontMetrics.individualGlyphs()&&!state.graphics.patternSpace()){
            String family=type1Name(type);
            var program=state.programs.nativeFont();
            var transform=state.matrix(fonts.currentFont.get("FontMatrix"));
            for(int i=0;i<text.length();i++){
                state.tick();
                var origin=state.graphics.currentPoint();
                var glyph=type1Glyph(program,family,text.charAt(i),true);
                if(program!=null)for(int j=glyph.path().size();j>0;j--)state.tick();
                state.graphics.paintGlyph(paintedOutline(glyph.path()),origin,transform);
                advanceText(origin,transform,glyph.advance());
            }
            return;
        }
        if(FontSetProgram.indexed(type)){
            if(copiedIndices(type)||fontMetrics.individualGlyphs()&&!state.graphics.patternSpace()&&!fonts.currentFont.containsKey("__CIDGlyph")){
                var encoding=fontEncoding();
                for(int i=0;i<text.length();i++){
                    state.tick();
                    int code=text.charAt(i);
                    showIndexedGlyph(encodedGlyph(encoding,code),(double)code,depth);
                }
            }else{
                var glyph=indexedText(text,true);
                paintTextOutline(glyph.advance(),glyph.path(),depth);
            }
            return;
        }
        if(type==10&&fonts.currentFont.procedureCid>=0){
            type3Glyph(procedure(fonts.currentFont.get("BuildGlyph")),(double)fonts.currentFont.procedureCid,depth);
            return;
        }
        if(type==3){
            for(int i=0;i<text.length();i++){
                state.tick();int code=text.charAt(i);
                var saved=proxyGlyph;
                if(fonts.currentFont.procedureCid>=0)proxyGlyph=new ProxyGlyph(code,fonts.currentFont.procedureCid);
                try{
                    // PLRM Table 5.6. A dual builder serves both profiles.
                    if(languageLevel!=LanguageLevel.LEVEL_1&&fonts.currentFont.get("BuildGlyph") instanceof Procedure builder)
                        type3Glyph(builder,encodedGlyph(fontEncoding(),code),depth);
                    else type3Glyph(procedure(fonts.currentFont.get("BuildChar")),(double)code,depth);
                }finally{proxyGlyph=saved;}
            }
            return;
        }
        var name=type1Name(type);
        for(int i=0;i<text.length();i++)state.tick();
        var glyph=type1Text(name,text,true);
        paintTextOutline(glyph.advance(),glyph.path(),depth);
    }

    private String type1Name(int type){
        if(type!=1)throw error("invalidfont");
        Object glyphs=fonts.currentFont.get("CharStrings");
        String family=fonts.hostFamilies.get(glyphs);
        if(family!=null)return family;
        // PLRM Table 5.2. Embedded charstrings are independent of FontName.
        if(!fonts.currentFont.containsKey("FontName")){
            if(glyphs instanceof Dictionary)return "";
            throw error("invalidfont");
        }
        return state.dictionaryKey(fonts.currentFont.get("FontName"));
    }
    private FontMetricsProvider.Glyph withMetrics(Name key,GraphicsModel.Point advance,List<GraphicsModel.Segment> path){
        if(fonts.currentFont.get("Metrics") instanceof Dictionary metrics){
            state.readable(metrics);
            Object entry=metrics.get(key.text());
            if(PsNumbers.numeric(entry))advance=new GraphicsModel.Point(number(entry),0);
            else if(entry instanceof List<?> values){
                state.readable(values);
                if(values.size()!=2&&values.size()!=4)throw error("invalidfont: Metrics");
                double dx=number(values.getFirst()),dy=values.size()==4?number(values.get(1)):0;
                advance=values.size()==2?new GraphicsModel.Point(number(values.get(1)),0):
                    new GraphicsModel.Point(number(values.get(2)),number(values.get(3)));
                var shifted=new ArrayList<GraphicsModel.Segment>(path.size());
                appendGlyph(shifted,path,dx,dy);path=shifted;
            }else if(entry!=null)throw error("invalidfont: Metrics");
        }
        return new FontMetricsProvider.Glyph(advance,path);
    }
    // PLRM §5.3 permits a font-specific .notdef appearance. On the host
    // adapter use a blank, zero-width glyph unless Metrics supplies a width.
    private FontMetricsProvider.Glyph undefinedHostGlyph(){
        return withMetrics(new Name(".notdef"),new GraphicsModel.Point(0,0),List.of());
    }

    private FontMetricsProvider.Glyph type1Glyph(Type1FontProgram program,String family,char code,boolean outlines){
        var key=encodedGlyph(fontEncoding(),code);
        if(program!=null){
            state.tick();
            var glyph=program.glyph(key.text());
            var result=withMetrics(key,glyph.advance(),outlines?glyph.path():List.of());
            if(Boolean.TRUE.equals(fonts.currentFont.get("__VerticalCID"))&&result.advance().y()==0&&result.advance().x()!=0)
                throw error("invalidfont: vertical CID requires an explicit sbw displacement");
            return result;
        }
        String text=hostText(family,key.text());
        if(text==null){
            if(languageLevel!=LanguageLevel.COMPATIBILITY)return undefinedHostGlyph();
            text=String.valueOf(code);
        }
        return withMetrics(key,fontMetrics.advance(family,text),outlines?fontMetrics.outline(family,text):List.of());
    }
    private FontMetricsProvider.Glyph type1Text(String name,String text,boolean outlines){
        var program=state.programs.nativeFont();
        if(program!=null||fonts.currentFont.get("Metrics") instanceof Dictionary){
            return assembleGlyphs(text,outlines,code->type1Glyph(program,name,(char)code,outlines));
        }
        if(fonts.currentFont.get("Encoding") instanceof List<?> codes&&fonts.hostFamilies.containsKey(fonts.currentFont.get("CharStrings"))){
            state.readable(codes);
            var converted=new StringBuilder(text.length());
            for(int i=0;i<text.length();i++){
                char ch=text.charAt(i);
                String mapped=ch<codes.size()&&codes.get(ch) instanceof Name glyph?hostText(name,glyph.text()):null;
                if(mapped==null&&languageLevel!=LanguageLevel.COMPATIBILITY)
                    return assembleGlyphs(text,outlines,code->type1Glyph(null,name,(char)code,outlines));
                if(mapped==null)converted.append(ch);else converted.append(mapped);
            }
            text=converted.toString();
        }
        return new FontMetricsProvider.Glyph(fontMetrics.advance(name,text),
                outlines?fontMetrics.outline(name,text):List.of());
    }
    private GraphicsModel.Point textWidth(String text,int depth){return textWidth(text,null,depth);}
    private GraphicsModel.Point textWidth(String text,Name selector,int depth){
        if(fonts.currentFont==null)throw error("invalidfont");
        if(fonts.currentFont.bitmapGlyph!=null)return fontAdvance(fonts.currentFont.bitmapGlyph.advance(integer(fonts.currentFont.get("WMode"))==1));
        int type=integer(fonts.currentFont.get("FontType"));
        if(FontSetProgram.indexed(type)&&!copiedIndices(type)){
            var glyph=selector==null?indexedText(text,false):indexedGlyph(selector,false);
            return fontAdvance(glyph.advance());
        }
        if(type==0){
            double[] sum={0,0};
            forEachDescendant(text,item->{
                var width=textWidth(item.text(),item.glyph(),depth+1);
                sum[0]=finite(sum[0]+width.x());
                sum[1]=finite(sum[1]+width.y());
            });
            return new GraphicsModel.Point(sum[0],sum[1]);
        }
        if(type==3||type==10&&fonts.currentFont.procedureCid>=0||copiedIndices(type)){
            state.graphics.save();state.graphics.beginMeasure();var previous=fonts.currentFont;
            var outerPath=glyphPath;
            glyphPath=null;
            try{
                state.graphics.move(0,0);
                if(selector==null)showText(text,depth);else glyphShow(selector,depth);
                return state.graphics.currentPoint();
            }finally{glyphPath=outerPath;fonts.currentFont=previous;state.graphics.endMeasure();state.graphics.restore();}
        }
        var name=type1Name(type);
        for(int i=0;i<text.length();i++)state.tick();
        var glyph=selector==null?type1Text(name,text,false):type1NamedGlyph(selector,false);
        return fontAdvance(glyph.advance());
    }
    private GraphicsModel.Point fontAdvance(GraphicsModel.Point advance){
        var m=state.matrix(fonts.currentFont.get("FontMatrix"));
        return new GraphicsModel.Point(finite(m.a()*advance.x()+m.c()*advance.y()),
                finite(m.b()*advance.x()+m.d()*advance.y()));
    }
    private void charPath(String text,Name selector,boolean expand,int depth){
        if(fonts.currentFont==null)throw error("invalidfont");
        if(fonts.currentFont.bitmapGlyph!=null)return;
        int type=integer(fonts.currentFont.get("FontType"));
        if(type==0){
            forEachDescendant(text,item->charPath(item.text(),item.glyph(),expand,depth+1));
            return;
        }
        if(type==3||type==10&&fonts.currentFont.procedureCid>=0||copiedIndices(type)){
            state.graphics.requireCurrent();
            if(glyphPath!=null)throw error("limitcheck");
            var path=new GlyphPath(expand,state.userPaths::strokeOutline,state::tick);
            glyphPath=path;
            state.graphics.beginMeasure();
            var origin=state.graphics.currentPoint();
            try{
                if(selector==null)showText(text,depth);else glyphShow(selector,depth);
            }finally{state.graphics.endMeasure();glyphPath=null;}
            var end=state.graphics.currentPoint();
            state.graphics.move(origin.x(),origin.y());
            path.appendTo(state.graphics,protectedOutline(type));
            state.graphics.move(end.x(),end.y());
            return;
        }
        // Indexed fonts resolve the glyph before checking the current point.
        FontMetricsProvider.Glyph glyph;
        GraphicsModel.Point origin;
        GraphicsModel.Matrix m;
        if(FontSetProgram.indexed(type)){
            glyph=selector==null?indexedText(text,true):indexedGlyph(selector,true);
            origin=state.graphics.currentPoint();
            m=state.matrix(fonts.currentFont.get("FontMatrix"));
        }else{
            var name=type1Name(type);
            origin=state.graphics.currentPoint();
            m=state.matrix(fonts.currentFont.get("FontMatrix"));
            glyph=selector==null?type1Text(name,text,true):type1NamedGlyph(selector,true);
        }
        state.graphics.appendOutline(expand?paintedOutline(glyph.path()):glyph.path(),
                new GraphicsModel.Matrix(1,0,0,1,origin.x(),origin.y()).concat(m),protectedOutline(type));
        advanceText(origin,m,glyph.advance());
    }
    private boolean protectedOutline(int type){
        if(languageLevel==LanguageLevel.LEVEL_1)return true;
        if(languageLevel==LanguageLevel.COMPATIBILITY||type==3||type==10)return false;
        String face=type==1?type1Name(type):fonts.currentFont.get("FontName") instanceof Name n?n.text():"";
        return fontMetrics.protectedOutlines(face);
    }
    private void advanceText(GraphicsModel.Point origin,GraphicsModel.Matrix m,GraphicsModel.Point advance){
        state.graphics.move(origin.x()+m.a()*advance.x()+m.c()*advance.y(),
                origin.y()+m.b()*advance.x()+m.d()*advance.y());
    }
    // PLRM §8.2. Restore the selected font, but preserve other callback effects.
    private void invokeTextProcedure(Procedure proc,int depth,Dictionary original){
        var previous=fonts.rootFont;
        try{state.runProcedure(proc,depth+1);}
        finally{fonts.currentFont=original;fonts.rootFont=previous;}
    }
    private void kernText(int depth){
        String text=state.textOperand(state.pop());
        var proc=state.controlProcedure();
        var original=fonts.currentFont;
        if(original==null||number(original.get("FontType"))==0||original.cidLeaf)
            throw error("invalidfont");
        state.graphics.requireCurrent();
        state.looping(()->{
            for(int i=0;i<text.length();i++){
                state.tick();
                showText(text.substring(i,i+1),depth);
                if(i+1<text.length()){
                    state.push((double)text.charAt(i));
                    state.push((double)text.charAt(i+1));
                    invokeTextProcedure(proc,depth,original);
                }
            }
        });
    }
    private record CidCallback(Dictionary font,int code,String mapped){}
    private CidCallback cidCallback;
    private String showOperand(Object operand){
        String text=state.textOperand(operand);
        if(cidCallback==null||fonts.currentFont!=cidCallback.font())return text;
        if(text.length()!=1||text.charAt(0)!=cidCallback.code())throw error("rangecheck");
        return cidCallback.mapped();
    }
    private void mapText(int depth){
        Object last=state.pop(),first=state.pop();
        String text=state.textOperand(last instanceof Procedure?first:last);
        var proc=state.controlProcedure(last instanceof Procedure?last:first);
        var original=fonts.currentFont;
        if(original==null)throw error("invalidfont");
        boolean composite=number(original.get("FontType"))==0;
        var outerRoot=fonts.rootFont;
        var outerCid=cidCallback;
        if(fonts.rootFont==null)fonts.rootFont=original;
        try{
            state.looping(()->{
                for(var unit:mapping.units(text)){
                    state.tick();
                    var item=composite?mapping.resolve(original,unit)
                            :new CompositeChar(original,unit.bytes(),unit.bytes().charAt(0),1);
                    fonts.currentFont=item.font();
                    int code=item.code();
                    if(fonts.currentFont.cidLeaf){
                        code=unit.bytes().charAt(unit.bytes().length()-1);
                        cidCallback=new CidCallback(fonts.currentFont,code,item.text());
                    }
                    var width=textWidth(item.text(),item.glyph(),depth+1);
                    state.push((double)code);
                    state.pushCoordinates(width);
                    invokeTextProcedure(proc,depth,original);
                    cidCallback=outerCid;
                }
            });
        }finally{
            fonts.currentFont=original;
            fonts.rootFont=outerRoot;
            cidCallback=outerCid;
        }
    }
    private void ensureTextFont(){
        if(fonts.currentFont==null&&languageLevel!=LanguageLevel.COMPATIBILITY)fonts.currentFont=fonts.activeFont();
    }
    private void positionedText(Opcode op,int depth){
        Object target=state.pop();
        String text=showOperand(state.pop());
        var displacements=state.numericSequence(target,1);
        int stride=op==Opcode.XYSHOW?2:1;
        var units=mapping.units(text);
        if(units.size()>displacements.length/stride)throw error("rangecheck");
        state.graphics.requireCurrent();
        int index=0;
        for(var unit:units){
            state.tick();
            double dx=op==Opcode.YSHOW?0:displacements[index++];
            double dy=op==Opcode.XSHOW?0:displacements[index++];
            var origin=state.graphics.currentPoint();
            showUnit(unit,depth);
            state.graphics.move(origin.x()+dx,origin.y()+dy);
        }
    }
    private void spacedText(String text,double ax,double ay,int character,double cx,double cy,int depth){
        state.graphics.requireCurrent();
        for(var unit:mapping.units(text)){
            state.tick();showUnit(unit,depth);
            int code=cidCallback!=null&&fonts.currentFont==cidCallback.font()?cidCallback.code():unit.code();
            state.graphics.relativeMove(ax+(code==character?cx:0),ay+(code==character?cy:0));
        }
    }
    private void paintTextOutline(GraphicsModel.Point advance,List<GraphicsModel.Segment> outline,int depth){
        var origin=state.graphics.currentPoint();
        var m=state.matrix(fonts.currentFont.get("FontMatrix"));
        state.graphics.save();
        try {
            state.graphics.concat(new GraphicsModel.Matrix(1,0,0,1,origin.x(),origin.y()));
            state.graphics.concat(m);state.graphics.clear();
            for(var segment:paintedOutline(outline)) {
                state.tick();
                switch(segment) {
                    case GraphicsModel.Move(var p) -> state.graphics.move(p.x(),p.y());
                    case GraphicsModel.Line(var p) -> state.graphics.line(p.x(),p.y());
                    case GraphicsModel.Curve(var a,var b,var p) -> state.graphics.curve(a.x(),a.y(),b.x(),b.y(),p.x(),p.y());
                    case GraphicsModel.Close ignored -> state.graphics.close();
                }
            }
            if(!collectCurrentPath(GraphicsModel.Paint.FILL)){
                if(state.graphics.patternSpace())state.paintCurrent(GraphicsModel.Paint.FILL,depth);
                else state.graphics.paint(GraphicsModel.Paint.FILL,true);
            }
        } finally {state.graphics.restore();}
        advanceText(origin,m,advance);
    }

    void execute(Opcode opcode,int depth){
        switch(opcode){
            case SETCHARWIDTH,SETCACHEDEVICE,SETCACHEDEVICE2 -> { /* builder already active */ }
            default -> ensureTextFont();
        }
        switch(opcode){
            case SHOW -> {
                String text=showOperand(state.pop());
                state.graphics.requireCurrent();
                showText(text,depth);
            }
            case ASHOW -> {String text=showOperand(state.pop());double ay=state.stack.popNumber(),ax=state.stack.popNumber();spacedText(text,ax,ay,-1,0,0,depth);}
            case WIDTHSHOW, AWIDTHSHOW -> {
                String text=showOperand(state.pop());double ax=0,ay=0;
                if(opcode==Opcode.AWIDTHSHOW){ay=state.stack.popNumber();ax=state.stack.popNumber();}
                int code=integer(state.pop());double cy=state.stack.popNumber(),cx=state.stack.popNumber();
                if(fonts.currentFont==null)throw error("invalidfont");
                if(code<0||code>65535||(code>255&&number(fonts.currentFont.get("FontType"))!=0))
                    throw error("rangecheck");
                spacedText(text,ax,ay,code,cx,cy,depth);
            }
            case XSHOW,YSHOW,XYSHOW -> positionedText(opcode,depth);
            case KSHOW -> kernText(depth);
            case CSHOW -> mapText(depth);
            case CHARPATH -> {boolean expand=bool(state.pop());charPath(state.textOperand(state.pop()),null,expand,depth);}
            case STRINGWIDTH -> state.pushCoordinates(textWidth(state.textOperand(state.pop()),depth));
            case GLYPHSHOW -> showGlyphOperand(state.pop(),depth);
            case SETCHARWIDTH -> {double y=state.stack.popNumber(),x=state.stack.popNumber();glyphWidth(x,y);}
            case SETCACHEDEVICE,SETCACHEDEVICE2 -> cacheDevice(opcode==Opcode.SETCACHEDEVICE2);
            default -> throw new AssertionError(opcode);
        }
    }
}
