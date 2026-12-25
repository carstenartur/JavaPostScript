package io.github.carstenartur.postscript;

import java.util.*;
import java.io.InputStream;
import java.io.BufferedInputStream;
import java.util.function.DoubleBinaryOperator;

/** Bounded experimental interpreter. Each execution starts with fresh state. */
public final class Interpreter {
    public record Name(String text) {}
    public static final class Procedure {
        private List<Object> body;
        private Instructions instructions;
        public Procedure(List<Object> body) {
            this.body=List.copyOf(body);
            this.instructions=new Instructions(this.body);
        }
        public List<Object> body() {return body;}
        private void replaceBody(List<Object> replacement) {
            body=List.copyOf(replacement);
            instructions=null;
        }
        private Instructions executable(){
            if(instructions==null)instructions=new Instructions(body);
            return instructions;
        }
        @Override public boolean equals(Object other) {
            return other instanceof Procedure p && body.equals(p.body);
        }
        @Override public int hashCode() {return body.hashCode();}
    }
    private enum Opcode {
        ADD("add"), SUB("sub"), MUL("mul"), DIV("div"), NEG("neg"), ABS("abs"), SQRT("sqrt"), EXP("exp"), LN("ln"), LOG("log"), SIN("sin"), COS("cos"), ATAN("atan"), FLOOR("floor"), CEILING("ceiling"), ROUND("round"), TRUNCATE("truncate"), IDIV("idiv"), MOD("mod"), DUP("dup"), COUNT("count"), INDEX("index"), COPY("copy"), ROLL("roll"), EXCH("exch"), POP("pop"), CLEAR("clear"), MARK("mark"), CLEARTOMARK("cleartomark"), COUNTTOMARK("counttomark"), NULL("null"), TRUE("true"), FALSE("false"), TYPE("type"), CVN("cvn"), CVX("cvx"), CVLIT("cvlit"), XCHECK("xcheck"), CVI("cvi"), CVR("cvr"), CVRS("cvrs"), EQ("eq"), NE("ne"), LE("le"), GE("ge"), AND("and"), OR("or"), XOR("xor"), NOT("not"), BITSHIFT("bitshift"), LT("lt"), GT("gt"), DEF("def"), DICT("dict"), BEGIN("begin"), END("end"), CURRENTDICT("currentdict"), COUNTDICTSTACK("countdictstack"), DICTSTACK("dictstack"), CLEARDICTSTACK("cleardictstack"), DEFINEFONT("definefont"), FINDFONT("findfont"), SCALEFONT("scalefont"), MAKEFONT("makefont"), SETFONT("setfont"), SELECTFONT("selectfont"), CURRENTFONT("currentfont"), GLYPHSHOW("glyphshow"), STRINGWIDTH("stringwidth"), SHOW("show"), ASHOW("ashow"), WIDTHSHOW("widthshow"), AWIDTHSHOW("awidthshow"), XSHOW("xshow"), YSHOW("yshow"), XYSHOW("xyshow"), KSHOW("kshow"), CSHOW("cshow"), CHARPATH("charpath"), IMAGE("image"), COLORIMAGE("colorimage"), IMAGEMASK("imagemask"), SETCHARWIDTH("setcharwidth"), SETCACHEDEVICE("setcachedevice"), SETCACHEDEVICE2("setcachedevice2"), UNDEFINEFONT("undefinefont"), FONTDIRECTORY("FontDirectory"), SYSTEMDICT("systemdict"), STATUSDICT("statusdict"), ISOLATIN1ENCODING("ISOLatin1Encoding"), USERDICT("userdict"), GLOBALDICT("globaldict"), SETGLOBAL("setglobal"), CURRENTGLOBAL("currentglobal"), FILTER("filter"), CURRENTFILE("currentfile"), READ("read"), READSTRING("readstring"), READHEXSTRING("readhexstring"), EEXEC("eexec"), CLOSEFILE("closefile"), KNOWN("known"), WHERE("where"), UNDEF("undef"), STORE("store"), LOAD("load"), ARRAY_OPEN("["), ARRAY_CLOSE("]"), DICT_OPEN("<<"), DICT_CLOSE(">>"), ARRAY("array"), STRING("string"), ALOAD("aload"), ASTORE("astore"), LENGTH("length"), GET("get"), GETINTERVAL("getinterval"), PUTINTERVAL("putinterval"), PUT("put"), SAVE("save"), RESTORE("restore"), GSAVE("gsave"), GRESTORE("grestore"), GRESTOREALL("grestoreall"), NEWPATH("newpath"), MOVETO("moveto"), RMOVETO("rmoveto"), RLINETO("rlineto"), RCURVETO("rcurveto"), CURRENTPOINT("currentpoint"), PATHBBOX("pathbbox"), PATHFORALL("pathforall"), FLATTENPATH("flattenpath"), REVERSEPATH("reversepath"), SETFLAT("setflat"), CURRENTFLAT("currentflat"), LINETO("lineto"), CURVETO("curveto"), ARC("arc"), ARCN("arcn"), ARCT("arct"), ARCTO("arcto"), CLOSEPATH("closepath"), STROKE("stroke"), SHOWPAGE("showpage"), COPYPAGE("copypage"), ERASEPAGE("erasepage"), INITCLIP("initclip"), INITGRAPHICS("initgraphics"), FILL("fill"), EOFILL("eofill"), CLIP("clip"), RECTCLIP("rectclip"), RECTFILL("rectfill"), RECTSTROKE("rectstroke"), EOCLIP("eoclip"), SETLINEWIDTH("setlinewidth"), CURRENTLINEWIDTH("currentlinewidth"), SETMITERLIMIT("setmiterlimit"), CURRENTMITERLIMIT("currentmiterlimit"), SETLINECAP("setlinecap"), CURRENTLINECAP("currentlinecap"), SETLINEJOIN("setlinejoin"), CURRENTLINEJOIN("currentlinejoin"), SETDASH("setdash"), CURRENTDASH("currentdash"), SETCOLORSPACE("setcolorspace"), CURRENTCOLORSPACE("currentcolorspace"), SETCOLOR("setcolor"), CURRENTCOLOR("currentcolor"), SETCMYKCOLOR("setcmykcolor"), CURRENTCMYKCOLOR("currentcmykcolor"), SETGRAY("setgray"), CURRENTGRAY("currentgray"), SETRGBCOLOR("setrgbcolor"), SETHSBCOLOR("sethsbcolor"), CURRENTHSBCOLOR("currenthsbcolor"), CURRENTRGBCOLOR("currentrgbcolor"), MATRIX("matrix"), MAKEPATTERN("makepattern"), CURRENTMATRIX("currentmatrix"), DEFAULTMATRIX("defaultmatrix"), SETMATRIX("setmatrix"), CONCAT("concat"), CONCATMATRIX("concatmatrix"), INVERTMATRIX("invertmatrix"), TRANSFORM("transform"), DTRANSFORM("dtransform"), ITRANSFORM("itransform"), IDTRANSFORM("idtransform"), TRANSLATE("translate"), SCALE("scale"), ROTATE("rotate"), READONLY("readonly"), EXECUTEONLY("executeonly"), NOACCESS("noaccess"), RCHECK("rcheck"), WCHECK("wcheck"), BIND("bind"), EXEC("exec"), IF("if"), IFELSE("ifelse"), REPEAT("repeat"), FOR("for"), FORALL("forall"), LOOP("loop"), EXIT("exit"), UNKNOWN("");
        final String text;
        Opcode(String text) { this.text=text; }
        static final Map<String,Opcode> BY_NAME;
        static {
            var map=new HashMap<String,Opcode>();
            for(var op:values()) if(op!=UNKNOWN) map.put(op.text,op);
            BY_NAME=Map.copyOf(map);
        }
    }
    static Set<String> registeredNames() {return Opcode.BY_NAME.keySet();}
    private record Command(String text,Opcode opcode) {
        Command(String text) { this(text,Opcode.BY_NAME.getOrDefault(text,Opcode.UNKNOWN)); }
        private static final Map<String,Command> BUILTINS=commands();
        private static Map<String,Command> commands(){
            var result=new HashMap<String,Command>();
            Opcode.BY_NAME.forEach((name,opcode)->result.put(name,new Command(name,opcode)));
            return Map.copyOf(result);
        }
        static Command of(String text){
            var known=BUILTINS.get(text);
            return known!=null?known:new Command(text,Opcode.UNKNOWN);
        }
    }
    private static final class Instructions {
        private static final byte NUMBER=0, OBJECT=1, COMMAND=2, BOUND=3;
        final byte[] kinds;
        final double[] numbers;
        final Object[] operands;
        Instructions(List<Object> body) {
            int n=body.size();
            kinds=new byte[n];numbers=new double[n];operands=new Object[n];
            for(int i=0;i<n;i++) {
                Object item=body.get(i);
                if(item instanceof Double value) {
                    kinds[i]=NUMBER;numbers[i]=value;
                } else {
                    kinds[i]=item instanceof Command?COMMAND:item instanceof Opcode?BOUND:OBJECT;
                    operands[i]=item;
                }
            }
        }
    }
    /** Immutable parsed program, reusable across independent executions. */
    public static final class Program {
        private final Instructions body;
        private final int tokenCount;
        private Program(List<Object> body,int tokenCount) {
            this.body=new Instructions(body);this.tokenCount=tokenCount;
        }
    }
    private enum Mark { ARRAY, DICTIONARY }
    public enum NullValue { INSTANCE }
    private static final class Dictionary extends HashMap<String,Object> {
        private static final long serialVersionUID = 1L;
        Dictionary(){super();}
        Dictionary(int expectedSize){super((int)Math.ceil(expectedSize/0.75));}
        boolean readOnly;
        void writable() {if(readOnly) throw error("invalidaccess");}
    }
    private final int limit;
    private final int maxSourceChars,maxImageSamples,maxImagePixels;
    private final FontMetricsProvider fontMetrics;
    private final DctDecoder dctDecoder;
    private final CmykColorTransform cmykTransform;
    public Interpreter(int limit) {this(limit,(name,text)->{throw error("unsupported font metrics: "+name);});}
    public Interpreter(int limit,FontMetricsProvider fontMetrics) {this(limit,fontMetrics,1_000_000,limit,limit);}
    public Interpreter(int limit,FontMetricsProvider fontMetrics,int maxSourceChars,int maxImageSamples,int maxImagePixels) {
        this(limit,fontMetrics,maxSourceChars,maxImageSamples,maxImagePixels,null);
    }
    public Interpreter(int limit,FontMetricsProvider fontMetrics,int maxSourceChars,int maxImageSamples,int maxImagePixels,DctDecoder dctDecoder){
        this(limit,fontMetrics,maxSourceChars,maxImageSamples,maxImagePixels,dctDecoder,null);
    }
    public Interpreter(int limit,FontMetricsProvider fontMetrics,int maxSourceChars,int maxImageSamples,int maxImagePixels,DctDecoder dctDecoder,CmykColorTransform cmykTransform){
        this.fontMetrics=Objects.requireNonNull(fontMetrics);this.dctDecoder=dctDecoder;this.cmykTransform=cmykTransform;
        if (limit <= 0||maxSourceChars<=0||maxImageSamples<=0||maxImagePixels<=0) throw new IllegalArgumentException("limit");
        this.limit = limit;
        this.maxSourceChars=maxSourceChars;this.maxImageSamples=maxImageSamples;this.maxImagePixels=maxImagePixels;
    }
    public List<Double> execute(String source) {
        return executeObjects(source).stream().map(Interpreter::number).toList();
    }
    public List<Object> executeObjects(String source) {
        return executeObjects(compile(source));
    }
    public List<Object> executeObjects(Program program) {
        return evaluate(program).stack.snapshot();
    }
    public List<Double> execute(Program program) {
        return executeObjects(program).stream().map(Interpreter::number).toList();
    }
    public GraphicsModel.Page render(String source) { return render(compile(source)); }
    public GraphicsModel.Page render(Program program) { return evaluate(program).graphics.page(); }
    public List<GraphicsModel.Page> renderPages(String source) {return renderPages(compile(source));}
    public List<GraphicsModel.Page> renderPages(Program program) {return evaluate(program).graphics.pages();}
    public Program compile(String source) {
        var tokens = Lexer.scan(source,limit,maxSourceChars);
        var frames = new ArrayDeque<List<Object>>();
        frames.push(new ArrayList<>());
        for (var token : tokens) {
            parseToken(frames,token);
        }
        if (frames.size() != 1) throw error("unclosed procedure");
        return new Program(frames.pop(),tokens.size());
    }
    private static void parseToken(ArrayDeque<List<Object>> frames,Lexer.Token token) {
            switch (token.kind()) {
                case NUMBER -> frames.peek().add(finite(Double.parseDouble(token.text())));
                case NAME -> frames.peek().add(Command.of(token.text()));
                case LITERAL_NAME -> frames.peek().add(new Name(token.text()));
                case STRING -> frames.peek().add(token.text());
                case DELIMITER -> {
                    if (token.text().equals("{")) {
                        if (frames.size() >= 128) throw error("syntax nesting limit");
                        frames.push(new ArrayList<>());
                    } else if (token.text().equals("}") && frames.size() > 1) {
                        var proc = new Procedure(frames.pop());
                        frames.peek().add(proc);
                    } else if (token.text().equals("[") || token.text().equals("]") || token.text().equals("<<") || token.text().equals(">>")) {
                        frames.peek().add(Command.of(token.text()));
                    } else throw error("unsupported delimiter: " + token.text());
                }
            }
    }
    /** Execute top-level objects incrementally, preserving a single runtime state. */
    public List<Object> executeStreaming(String source) {return evaluateStreaming(source).stack.snapshot();}
    public GraphicsModel.Page renderStreaming(String source) {return evaluateStreaming(source).graphics.page();}
    /** The caller owns the stream; reading is buffered and raw bytes use Latin-1 semantics. */
    public List<Object> executeStreaming(InputStream source) {return evaluateStreaming(streamCursor(source)).stack.snapshot();}
    public GraphicsModel.Page renderStreaming(InputStream source) {return evaluateStreaming(streamCursor(source)).graphics.page();}
    public List<GraphicsModel.Page> renderPagesStreaming(InputStream source) {return evaluateStreaming(streamCursor(source)).graphics.pages();}
    public List<GraphicsModel.Page> renderPagesStreaming(String source) {return evaluateStreaming(source).graphics.pages();}
    /** Emits completed pages synchronously, without retaining previous pages in the interpreter. */
    public void renderPagesStreaming(InputStream source,java.util.function.Consumer<GraphicsModel.Page> sink){
        evaluateStreaming(streamCursor(source),Objects.requireNonNull(sink)).graphics.finishPages();
    }
    private Lexer.Cursor streamCursor(InputStream source){
        return Lexer.Cursor.fromStream(source instanceof BufferedInputStream?source:new BufferedInputStream(Objects.requireNonNull(source)),limit,maxSourceChars);
    }
    private State evaluateStreaming(String source) {return evaluateStreaming(new Lexer.Cursor(source,limit,maxSourceChars));}
    private State evaluateStreaming(Lexer.Cursor cursor) {return evaluateStreaming(cursor,null);}
    private State evaluateStreaming(Lexer.Cursor cursor,java.util.function.Consumer<GraphicsModel.Page> sink) {
        var state=new State(sink);
        state.input=cursor;
        try {executeCursor(state,cursor,0);}finally{state.closeFilters();}
        if(state.operatorPairs!=null){
            var ops=Opcode.values();
            for(int a=0;a<ops.length;a++)for(int b=0;b<ops.length;b++){
                long count=state.operatorPairs[a*ops.length+b];
                if(count!=0)System.err.println("postscript.pair\t"+ops[a].name()+"\t"+ops[b].name()+"\t"+count);
                long bound=state.boundPairs[a*ops.length+b];
                if(bound!=0)System.err.println("postscript.boundpair\t"+ops[a].name()+"\t"+ops[b].name()+"\t"+bound);
            }
        }
        if(state.operatorCounts!=null){
            for(var opcode:Opcode.values()){
                long count=state.operatorCounts[opcode.ordinal()];
                if(count!=0)System.err.println("postscript.operator\t"+opcode.name()+"\t"+count);
            }
        }
        return state;
    }
    private void executeCursor(State state,Lexer.Cursor cursor,int depth) {
        var frames=new ArrayDeque<List<Object>>();
        frames.push(new ArrayList<>());
        for(Lexer.Token token;state.input==cursor&&(token=cursor.next())!=null;) {
            parseToken(frames,token);
            if(frames.size()==1&&!frames.peek().isEmpty()) {
                cursor.consumeTokenSeparator();
                try {state.runSingle(frames.peek().getFirst(),depth);}
                catch(IllegalArgumentException e){throw new IllegalArgumentException(e.getMessage()+" [source offset "+token.offset()+", token "+token.kind()+"]",e); }
                frames.peek().clear();
            }
        }
        if(frames.size()!=1) throw error("unclosed procedure");
    }
    private State evaluate(Program program) {
        Objects.requireNonNull(program);
        if(program.tokenCount>limit) throw error("token limit");
        var state = new State();
        try {state.run(program.body, 0);}finally{state.closeFilters();}
        return state;
    }
    private static IllegalArgumentException error(String message) { return new IllegalArgumentException(message); }
    private static double finite(double n) {
        if (!Double.isFinite(n)) throw error("undefinedresult");
        return n;
    }
    private static double number(Object o) {
        if (o instanceof Double n) return n;
        throw error("typecheck");
    }
    private static int integer(Object o) {
        double n=number(o);
        if(n!=Math.rint(n)||n<Integer.MIN_VALUE||n>Integer.MAX_VALUE) throw error("typecheck");
        return (int)n;
    }
    private static boolean bool(Object o) {
        if (o instanceof Boolean b) return b;
        throw error("typecheck");
    }
    private static Procedure procedure(Object o) {
        if (o instanceof Procedure p) return p;
        throw error("typecheck");
    }
    private static final class LoopExit extends RuntimeException {
        private static final long serialVersionUID=1L;
        LoopExit() {super(null,null,false,false);}
    }
    private final class State {
        Lexer.Cursor input;
        Lexer.Cursor encryptedInput;
        final List<DecodeFilter> filters=new ArrayList<>();
        void closeFilters(){for(var filter:filters)filter.close();}
        boolean isFile(Object file){return file instanceof DecodeFilter||file instanceof Lexer.Cursor&&file==input;}
        int readFile(Object file){
            if(file instanceof DecodeFilter filter)return filter.readByte();
            if(file instanceof Lexer.Cursor cursor&&cursor==input)return cursor.readByte();
            throw error("typecheck");
        }
        java.util.function.IntSupplier filterSource(Object source){
            readable(source);
            if(isFile(source))return ()->readFile(source);
            if(source instanceof String||source instanceof PsString){
                int[] offset={0};
                if(source instanceof String str)return ()->offset[0]<str.length()?str.charAt(offset[0]++)&255:-1;
                PsString str=(PsString)source;return ()->offset[0]<str.length()?str.get(offset[0]++):-1;
            }
            throw error("typecheck");
        }
        void filter(){
            if(!(pop() instanceof Name name))throw error("typecheck");
            Object source=pop();int earlyChange=1,predictor=1,colors=1,bits=8,columns=1,transform=-1;
            if(source instanceof Dictionary params){
                readable(params);boolean compression=name.text().equals("LZWDecode")||name.text().equals("FlateDecode");
                for(String key:params.keySet()){
                    tick();int value=integer(params.get(key));
                    switch(key){
                        case "EarlyChange" -> {if(!name.text().equals("LZWDecode"))throw error("unsupported filter parameter: "+key);earlyChange=value;}
                        case "Predictor" -> {if(!compression)throw error("unsupported filter parameter: "+key);predictor=value;}
                        case "Colors" -> {if(!compression)throw error("unsupported filter parameter: "+key);colors=value;}
                        case "BitsPerComponent" -> {if(!compression)throw error("unsupported filter parameter: "+key);bits=value;}
                        case "Columns" -> {if(!compression)throw error("unsupported filter parameter: "+key);columns=value;}
                        case "ColorTransform" -> {if(!name.text().equals("DCTDecode"))throw error("unsupported filter parameter: "+key);transform=value;if(value<0)throw error("rangecheck");}
                        default -> throw error("unsupported filter parameter: "+key);
                    }
                }
                source=pop();
            }
            if(filters.size()>=128)throw error("limitcheck");
            var options=new DecodeFilter.Options(earlyChange,predictor,colors,bits,columns,transform);
            var filter=new DecodeFilter(name.text(),filterSource(source),this::tick,options,dctDecoder,maxSourceChars,maxImageSamples,maxImagePixels);
            filters.add(filter);push(filter);
        }
        int loopDepth;
        void looping(Runnable action) {
            loopDepth++;
            try {action.run();} catch(LoopExit ignored) { /* nearest loop */ }
            finally {loopDepth--;}
        }
        final OperandStack stack = new OperandStack(limit);
        final ArrayList<Dictionary> dictionaries = new ArrayList<>();
        final Dictionary system=new Dictionary(Opcode.BY_NAME.size()+8),global=new Dictionary(),user=new Dictionary();
        final Dictionary fonts=new Dictionary();
        final Dictionary status=new Dictionary();
        Dictionary currentFont;
        private static final class GlyphMetrics {
            double x,y;
            boolean defined;
        }
        GlyphMetrics glyphMetrics;
        void glyphShow(Name name,int depth) {
            if(currentFont==null)throw error("invalidfont");
            if(number(currentFont.get("FontType"))==1){
                var program=nativeFont();if(program==null)throw error("invalidfont");
                var glyph=program.glyph(name.text());paintTextOutline(glyph.advance(),glyph.path());return;
            }
            if(number(currentFont.get("FontType"))!=3) throw error("invalidfont");
            if(glyphMetrics!=null) throw error("limitcheck");
            type3Glyph(procedure(currentFont.get("BuildGlyph")),name,depth);
        }
        void type3Glyph(Procedure builder,Object argument,int depth){
            if(glyphMetrics!=null)throw error("limitcheck");
            var origin=graphics.currentPoint();
            var fontMatrix=matrix(currentFont.get("FontMatrix"));
            var metrics=new GlyphMetrics();
            var previousFont=currentFont;
            graphics.save();
            glyphMetrics=metrics;
            try {
                graphics.concat(new GraphicsModel.Matrix(1,0,0,1,origin.x(),origin.y()));
                graphics.concat(fontMatrix);
                graphics.clear();
                push(currentFont);push(argument);
                run(builder.executable(),depth+1);
                if(!metrics.defined) throw error("invalidfont");
            } finally {
                glyphMetrics=null;currentFont=previousFont;graphics.restore();
            }
            graphics.move(origin.x()+fontMatrix.a()*metrics.x+fontMatrix.c()*metrics.y,
                          origin.y()+fontMatrix.b()*metrics.x+fontMatrix.d()*metrics.y);
        }
        void glyphWidth(double x,double y) {
            if(glyphMetrics==null||glyphMetrics.defined) throw error("undefined");
            glyphMetrics.x=x;glyphMetrics.y=y;glyphMetrics.defined=true;
        }
        final ArrayList<Dictionary> savedFonts=new ArrayList<>();
        Dictionary font(Object value) {
            if(!(value instanceof Dictionary d)||!d.containsKey("FontType")||!d.containsKey("FontMatrix")) throw error("invalidfont");
            return d;
        }
        private static final Set<String> STANDARD_FONTS=Set.of(
            "Courier","Courier-Bold","Courier-Oblique","Courier-BoldOblique",
            "Helvetica","Helvetica-Bold","Helvetica-Oblique","Helvetica-BoldOblique",
            "Helvetica-Narrow","Helvetica-Narrow-Bold","Helvetica-Narrow-Oblique","Helvetica-Narrow-BoldOblique",
            "Times-Roman","Times-Bold","Times-Italic","Times-BoldItalic",
            "AvantGarde-Book","AvantGarde-BookOblique","AvantGarde-Demi","AvantGarde-DemiOblique",
            "Bookman-Light","Bookman-LightItalic","Bookman-Demi","Bookman-DemiItalic",
            "NewCenturySchlbk-Roman","NewCenturySchlbk-Bold","NewCenturySchlbk-Italic","NewCenturySchlbk-BoldItalic",
            "Palatino-Roman","Palatino-Bold","Palatino-Italic","Palatino-BoldItalic",
            "Symbol","ZapfDingbats","ZapfChancery-MediumItalic");
        Dictionary standardFont(String name) {
            var result=allocated(new Dictionary());
            result.put("FontName",new Name(name));
            result.put("FontType",1.0);
            var matrix=allocated(new ArrayList<>(List.of(0.001,0.0,0.0,0.001,0.0,0.0)));
            readOnlyObjects.add(matrix);
            result.put("FontMatrix",matrix);
            result.readOnly=true;
            mutations.put(fonts,name,result);
            return result;
        }
        Dictionary findFont(Object key) {
            String name;
            if(key instanceof Name n) name=n.text();
            else if(key instanceof String s) name=s;
            else throw error("typecheck");
            Object value=fonts.get(name);
            if(value==null&&STANDARD_FONTS.contains(name)) return standardFont(name);
            if(value==null) throw error("invalidfont: "+name);
            return font(value);
        }
        Dictionary transformedFont(Dictionary source,GraphicsModel.Matrix transform) {
            var m=matrix(source.get("FontMatrix")).concat(transform);
            var result=allocated(new Dictionary());
            for(var entry:source.entrySet()) {tick();result.put(entry.getKey(),entry.getValue());}
            result.put("FontMatrix",allocated(new ArrayList<>(List.of(m.a(),m.b(),m.c(),m.d(),m.e(),m.f()))));
            result.readOnly=true;
            return result;
        }
        State(){this(null);}
        State(java.util.function.Consumer<GraphicsModel.Page> sink) {
            graphics=new GraphicsState(this::tick,sink,cmykTransform);
            for(var entry:Opcode.BY_NAME.entrySet()) system.put(entry.getKey(),entry.getValue());
            system.put("true",Boolean.TRUE);system.put("false",Boolean.FALSE);system.put("null",NullValue.INSTANCE);
            system.put("FontDirectory",fonts);
            system.put("statusdict",status);
            var encoding=Latin1Encoding.create();
            readOnlyObjects.add(encoding);
            system.put("ISOLatin1Encoding",encoding);
            system.put("systemdict",system);system.put("globaldict",global);system.put("userdict",user);
            system.readOnly=true;
            dictionaries.add(system);dictionaries.add(global);dictionaries.add(user);
        }
        Dictionary containing(String name) {
            for(int i=dictionaries.size()-1;i>=0;i--) {
                var dictionary=dictionaries.get(i);
                if(dictionary.containsKey(name)) return dictionary;
            }
            return null;
        }
        Object lookup(String name) {
            if(dictionaries.size()==3){
                Object value=user.isEmpty()?null:user.get(name);
                if(value!=null)return value;
                value=global.isEmpty()?null:global.get(name);
                return value!=null?value:system.get(name);
            }
            for(int i=dictionaries.size()-1;i>=0;i--) {
                Object value=dictionaries.get(i).get(name);
                if(value!=null) return value;
            }
            return null;
        }
        final IdentityHashMap<Procedure,Procedure> runtimeProcedures=new IdentityHashMap<>();
        Procedure materialize(Procedure template,int depth) {
            if(depth>=128) throw error("execution nesting limit");
            var existing=runtimeProcedures.get(template);
            if(existing!=null) return existing;
            var body=new ArrayList<Object>(template.body().size());
            for(Object item:template.body()) {
                tick();
                body.add(item instanceof Procedure nested?materialize(nested,depth+1):item);
            }
            var result=allocated(new Procedure(body));
            runtimeProcedures.put(template,result);
            runtimeProcedures.put(result,result);
            return result;
        }
        int remaining = limit;
        final GraphicsState graphics;
        void tick() { if (remaining-- <= 0) throw error("execution limit"); }
        void push(Object o) { stack.push(o); }
        void push(double n) { stack.push(n); }
        Object pop() {
            if (stack.isEmpty()) throw error("stackunderflow");
            return stack.pop();
        }
        void binary(DoubleBinaryOperator op) {
            double b=stack.popNumber(), a=stack.popNumber();
            push(finite(op.applyAsDouble(a,b)));
        }
        /** Execute one parsed top-level object without allocating instruction arrays. */
        void runSingle(Object item,int depth) {
            if(depth>=128)throw error("execution nesting limit");
            tick();
            if(item instanceof Double value) push(value.doubleValue());
            else if(item instanceof Command cmd) {
                try {command(cmd,depth);} catch(IllegalArgumentException e){if(input==null)throw e;throw new IllegalArgumentException(e.getMessage()+" [operator "+cmd.text()+"]",e);}
            } else if(item instanceof Procedure p) push(materialize(p,depth+1));
            else push(item);
        }
        void run(Instructions body, int depth) {
            if (depth >= 128) throw error("execution nesting limit");
            for(int i=0;i<body.kinds.length;i++) {
                tick();
                switch(body.kinds[i]) {
                    case Instructions.NUMBER -> push(body.numbers[i]);
                    case Instructions.OBJECT -> {
                        Object item=body.operands[i];
                        push(item instanceof Procedure p?materialize(p,depth+1):item);
                    }
                    case Instructions.COMMAND -> {
                        Command cmd=(Command)body.operands[i];
                        try {command(cmd,depth);} catch(IllegalArgumentException e){if(input==null)throw e;throw new IllegalArgumentException(e.getMessage()+" [operator "+cmd.text()+"]",e);}
                    }
                    case Instructions.BOUND -> {
                        Opcode op=(Opcode)body.operands[i];
                        if(boundPairs!=null&&i>0&&body.kinds[i-1]==Instructions.BOUND){
                            Opcode previous=(Opcode)body.operands[i-1];
                            boundPairs[previous.ordinal()*opcodeCount+op.ordinal()]++;
                        }
                        try {operator(op,depth);} catch(IllegalArgumentException e){if(input==null)throw e;throw new IllegalArgumentException(e.getMessage()+" [operator "+op.text+"]",e);}
                    }
                    default -> throw new AssertionError("Invalid instruction");
                }
            }
        }
        int size(Object o) {
            return checkedSize(number(o));
        }
        int checkedSize(double n) {
            if (n<0 || n!=Math.rint(n) || n>limit) throw error("rangecheck");
            return (int)n;
        }
        @SuppressWarnings("unchecked")
        void setArray(List<?> a,int i,Object value) { writable(a);checkGlobalReference(a,value);clearNativeFonts();if(globalObject(a)) ((List<Object>)a).set(i,value);else mutations.set((List<Object>)a,i,value); }
        private boolean globalAllocation;
        private final Set<Object> globalObjects=Collections.newSetFromMap(new IdentityHashMap<>());
        boolean globalObject(Object o){return o==global||o==system||globalObjects.contains(o);}
        void checkGlobalReference(Object target,Object value){if(globalObject(target)&&composite(value)&&!globalObject(value)) throw error("invalidaccess");}
        String dictionaryKey(Object key){if(key instanceof Name n)return n.text();if(key instanceof String s){readable(s);return s;}if(key instanceof PsString s){readable(s);return s.toString();}throw error("typecheck");}
        void putDictionary(Dictionary target,String key,Object value){writable(target);checkGlobalReference(target,value);invalidateFontDictionary(target);if(globalObject(target)) target.put(key,value);else mutations.put(target,key,value);}
        void removeDictionary(Dictionary target,String key){writable(target);invalidateFontDictionary(target);if(globalObject(target)) target.remove(key);else mutations.remove(target,key);}
        private record VmSave(VmUndoLog.Checkpoint token,long epoch,GraphicsState.Checkpoint graphics,Dictionary font,List<Dictionary> fontStack) {}
        private final ArrayList<VmSave> vmSaves=new ArrayList<>();
        private void saveVm() {
            var checkpoint=graphics.checkpoint();
            var token=undoLog.save();
            var save=new VmSave(token,lifetime.checkpoint(),checkpoint,currentFont,new ArrayList<>(savedFonts));
            vmSaves.add(save);
            push(save);
        }
        private void restoreVm(Object value) {
            if(!(value instanceof VmSave save)) throw error("typecheck");
            int index=vmSaves.indexOf(save);
            if(index<0) throw error("invalidrestore");
            stack.validateLifetime(lifetime,save.epoch(),this::tick);
            lifetime.validate(save.epoch(),dictionaries,this::tick);
            undoLog.restore(save.token());
            clearNativeFonts();
            graphics.restoreCheckpoint(save.graphics());
            currentFont=save.font();
            savedFonts.clear();savedFonts.addAll(save.fontStack());
            runtimeProcedures.entrySet().removeIf(entry->lifetime.newerThan(save.epoch(),entry.getValue()));
            lifetime.discardAfter(save.epoch());
            vmSaves.subList(index,vmSaves.size()).clear();
        }
        private final VmObjectLifetime lifetime=new VmObjectLifetime();
        private <T> T allocated(T value) {
            if(globalAllocation) {
                if(!(value instanceof PsArray||value instanceof PsString||value instanceof Dictionary)) throw error("unsupported: global VM allocation");
                tick();globalObjects.add(value);return value;
            }
            if(undoLog.active()) {tick();return lifetime.allocated(value);}
            return value;
        }
        private final VmUndoLog undoLog=new VmUndoLog(this::tick);
        private final VmMutations mutations=new VmMutations(undoLog);
        void command(Command command,int depth) {
            String name=command.text();
            Object value=lookup(name);
            if (value != null) {
                if (value instanceof Procedure p) {if(noAccessObjects.contains(p))throw error("invalidaccess");run(p.executable(),depth+1);}
                else if(value instanceof Opcode op) operator(op,depth);
                else if(value instanceof Command cmd) {if(depth>=127)throw error("limitcheck");command(cmd,depth+1);}
                else push(value);
                return;
            }
            if(command.opcode()==Opcode.UNKNOWN) throw error("undefined: "+name);
            operator(command.opcode(),depth);
        }
        final Set<Object> noAccessObjects=Collections.newSetFromMap(new IdentityHashMap<>());
        void readable(Object o){if(noAccessObjects.contains(o)||executeOnlyObjects.contains(o))throw error("invalidaccess");}
        final Set<Object> executeOnlyObjects=Collections.newSetFromMap(new IdentityHashMap<>());
        final Set<Object> readOnlyObjects=Collections.newSetFromMap(new IdentityHashMap<>());
        boolean composite(Object o) {return o instanceof Dictionary||o instanceof List<?>||o instanceof Procedure||o instanceof String||o instanceof PsString;}
        List<?> arrayView(List<?> source,int start,int end) {
            var view=source.subList(start,end);
            if(globalObject(source)) {tick();globalObjects.add(view);}
            else if(undoLog.active()) {tick();lifetime.view(view,source);}
            if(!isWritable(source)) readOnlyObjects.add(view);
            return view;
        }
        void makeReadonly(Object value) {
            if(value instanceof Dictionary d) {
                if(!d.readOnly&&undoLog.active()&&!globalObject(d)) undoLog.record(()->d.readOnly=false);
                d.readOnly=true;
            } else {
                if(!readOnlyObjects.contains(value)&&undoLog.active()&&!globalObject(value)) undoLog.record(()->readOnlyObjects.remove(value));
                readOnlyObjects.add(value);
            }
        }
        boolean isWritable(Object o) {return composite(o)&&!noAccessObjects.contains(o)&&!executeOnlyObjects.contains(o)&&!readOnlyObjects.contains(o)&&(!(o instanceof Dictionary d)||!d.readOnly);}
        void writable(Object o) {if(!isWritable(o)) throw error("invalidaccess");}
        Procedure bind(Procedure p,int depth) {
            if(!isWritable(p)) return p;
            if(depth>=128) throw error("execution nesting limit");
            var body=new ArrayList<Object>(p.body().size());
            for(Object item:p.body()) {
                tick();
                if(item instanceof Command c && lookup(c.text()) instanceof Opcode op) body.add(op);
                else if(item instanceof Procedure nested) body.add(bind(nested,depth+1));
                else body.add(item);
            }
            if(undoLog.active()) {
                var oldBody=p.body;
                var oldInstructions=p.instructions;
                undoLog.record(()->{p.body=oldBody;p.instructions=oldInstructions;});
            }
            p.replaceBody(body);
            return p;
        }
        GraphicsModel.Matrix matrix(Object value) {
            if(!(value instanceof List<?> a)||a.size()!=6) throw error("typecheck");
            return new GraphicsModel.Matrix(number(a.get(0)),number(a.get(1)),number(a.get(2)),number(a.get(3)),number(a.get(4)),number(a.get(5)));
        }
        void writeMatrix(Object value,GraphicsModel.Matrix m) {
            if(!(value instanceof List<?> a)||a.size()!=6) throw error("typecheck");
            double[] v={finite(m.a()),finite(m.b()),finite(m.c()),finite(m.d()),finite(m.e()),finite(m.f())};
            for(int i=0;i<6;i++) setArray(a,i,v[i]);
            push(a);
        }
        void rasterImage(RasterImage.Format format,int depth){
            Object source=pop();
            if(source instanceof Dictionary dictionary){dictionaryImage(dictionary,format==RasterImage.Format.MASK8,depth);return;}
            var m=matrix(pop());
            boolean mask=format==RasterImage.Format.MASK8;
            boolean polarity=!mask||bool(pop());
            int bits=mask?1:integer(pop()),height=size(pop()),width=size(pop());
            double[] decode=null;
            if(!polarity)decode=new double[]{1,0};
            rasterImage(format,width,height,bits,m,List.of(source),false,decode,depth);
        }
        RasterImage.Format imageFormat(){return switch(graphics.space()){
            case DeviceGray -> RasterImage.Format.GRAY8;
            case DeviceRGB -> RasterImage.Format.RGB8;
            case DeviceCMYK -> RasterImage.Format.CMYK8;
        };}
        void dictionaryImage(Dictionary dictionary,boolean mask,int depth){
            readable(dictionary);
            if(integer(dictionary.get("ImageType"))!=1)throw error("rangecheck: unsupported ImageType");
            var format=mask?RasterImage.Format.MASK8:imageFormat();
            int width=size(dictionary.get("Width")),height=size(dictionary.get("Height")),bits=integer(dictionary.get("BitsPerComponent"));
            if(mask&&bits!=1)throw error("rangecheck");
            if(bool(dictionary.getOrDefault("Interpolate",false)))throw error("unsupported image interpolation");
            boolean multiple=bool(dictionary.getOrDefault("MultipleDataSources",false));
            if(mask&&multiple)throw error("rangecheck");
            if(!(dictionary.get("Decode") instanceof List<?> values)||values.size()!=format.components()*2)throw error("rangecheck");
            readable(values);
            double[] decode=new double[values.size()];
            for(int index=0;index<decode.length;index++)decode[index]=number(values.get(index));
            if(mask){
                if(!((decode[0]==0&&decode[1]==1)||(decode[0]==1&&decode[1]==0)))throw error("rangecheck");
                decode[0]=1-decode[0];decode[1]=1-decode[1];
            }
            Object source=dictionary.get("DataSource");
            List<?> sources;
            if(multiple){if(!(source instanceof List<?> list)||list.size()!=format.components())throw error("rangecheck");readable(list);sources=list;}
            else {if(source==null)throw error("typecheck");sources=List.of(source);}
            rasterImage(format,width,height,bits,matrix(dictionary.get("ImageMatrix")),sources,multiple,decode,depth);
        }
        void colorImage(int depth){
            int components=integer(pop());boolean multiple=bool(pop());
            var format=switch(components){case 1 -> RasterImage.Format.GRAY8;case 3 -> RasterImage.Format.RGB8;case 4 -> RasterImage.Format.CMYK8;default -> throw error("rangecheck");};
            var sources=new ArrayList<Object>();
            for(int i=0;i<(multiple?components:1);i++)sources.addFirst(pop());
            var m=matrix(pop());int bits=integer(pop()),height=size(pop()),width=size(pop());
            rasterImage(format,width,height,bits,m,sources,multiple,null,depth);
        }
        void rasterImage(RasterImage.Format format,int width,int height,int bits,GraphicsModel.Matrix m,List<?> sources,boolean multiple,double[] decode,int depth){
            int components=format.components();
            if(bits!=1&&bits!=2&&bits!=4&&bits!=8&&bits!=12)throw error("rangecheck");
            long pixels=(long)width*height;
            if(width==0||height==0||pixels>maxImageSamples/components||pixels>maxImagePixels)throw error("limitcheck");
            long count=pixels*components;
            int perSource=multiple?1:components;
            long rowBytes=((long)width*perSource*bits+7)/8;
            long encodedLength=rowBytes*height*sources.size();
            if(encodedLength>maxImageSamples)throw error("limitcheck");
            double det=m.a()*m.d()-m.b()*m.c();
            if(det==0||!Double.isFinite(det))throw error("undefinedresult");
            var inverse=new GraphicsModel.Matrix(m.d()/det,-m.b()/det,-m.c()/det,m.a()/det,
                (m.c()*m.f()-m.d()*m.e())/det,(m.b()*m.e()-m.a()*m.f())/det);
            var placement=graphics.matrix().concat(inverse);
            boolean identity=true;
            if(decode!=null)for(int c=0;c<components;c++)if(decode[c*2]!=0||decode[c*2+1]!=1){identity=false;break;}
            byte[] samples=new byte[(int)count];
            if(bits==8&&!multiple&&identity){
                new ImageInput(sources.getFirst(),depth).copy8(samples);
            }else{
                var inputs=new ArrayList<ImageInput>(sources.size());
                for(var source:sources)inputs.add(new ImageInput(source,depth));
                int max=(1<<bits)-1;
                for(int y=0;y<height;y++){
                    for(int channel=0;channel<inputs.size();channel++){
                        var encoded=inputs.get(channel);int buffer=0,available=0;
                        for(int x=0;x<width*perSource;x++){
                            tick();
                            while(available<bits){buffer=(buffer<<8)|encoded.next();available+=8;}
                            available-=bits;
                            int value=(buffer>>>available)&max;
                            int component=multiple?channel:x%components;
                            int index=multiple?(y*width+x)*components+channel:y*width*components+x;
                            if(identity)samples[index]=(byte)((value*255+max/2)/max);
                            else{
                                double fraction=(double)value/max;
                                double adjusted=(1-fraction)*decode[component*2]+fraction*decode[component*2+1];
                                samples[index]=(byte)Math.round(Math.clamp(adjusted,0,1)*255);
                            }
                        }
                    }
                }
            }
            if(format==RasterImage.Format.CMYK8&&cmykTransform!=null){
                byte[] rgb=new byte[(int)pixels*3];
                for(int at=0,to=0;at<samples.length;at+=4,to+=3){
                    tick();
                    var color=CmykColorTransform.convert(cmykTransform,Byte.toUnsignedInt(samples[at])/255.0,
                            Byte.toUnsignedInt(samples[at+1])/255.0,Byte.toUnsignedInt(samples[at+2])/255.0,Byte.toUnsignedInt(samples[at+3])/255.0);
                    rgb[to]=(byte)Math.round(color.red()*255);rgb[to+1]=(byte)Math.round(color.green()*255);rgb[to+2]=(byte)Math.round(color.blue()*255);
                }
                samples=rgb;format=RasterImage.Format.RGB8;
            }
            graphics.image(RasterImage.takeOwnership(width,height,format,samples,placement,maxImagePixels));
        }
        final class ImageInput {
            private final Object source;
            private final int depth;
            private Object chunk;
            private int offset,length;
            private boolean used;
            ImageInput(Object source,int depth){this.source=source;this.depth=depth;}
            private void ensureChunk(){
                if(offset==length){
                    Object value=source;
                    if(source instanceof Procedure p){
                        if(noAccessObjects.contains(p))throw error("invalidaccess");
                        tick();run(p.executable(),depth+1);value=pop();
                    }else if(used)throw error("rangecheck");
                    used=true;
                    readable(value);
                    if(value instanceof String s)length=s.length();
                    else if(value instanceof PsString s)length=s.length();
                    else throw error("typecheck");
                    chunk=value;offset=0;
                    if(length==0)throw error("rangecheck");
                }
            }
            int next(){
                if(isFile(source)){tick();int value=readFile(source);if(value<0)throw error("rangecheck");return value;}
                ensureChunk();tick();return chunk instanceof PsString s?s.get(offset++):((String)chunk).charAt(offset++)&255;
            }
            void copy8(byte[] target){
                if(isFile(source)){for(int i=0;i<target.length;i++)target[i]=(byte)next();return;}
                int position=0;
                while(position<target.length){
                    tick();ensureChunk();
                    int n=Math.min(length-offset,target.length-position);
                    long charge=2L*n-1;
                    if(charge>remaining)throw error("execution limit");
                    remaining-=(int)charge;
                    if(chunk instanceof PsString s)s.copyTo(offset,target,position,n);
                    else {String s=(String)chunk;for(int i=0;i<n;i++)target[position+i]=(byte)s.charAt(offset+i);}
                    offset+=n;position+=n;
                }
            }
        }
        double[] rectangleOperands() {
            Object top=pop();
            if(top instanceof List<?> a) {
                if(a.size()%4!=0) throw error("rangecheck");
                double[] values=new double[a.size()];
                for(int i=0;i<values.length;i++) {tick();values[i]=number(a.get(i));}
                return values;
            }
            double h=number(top),w=stack.popNumber(),y=stack.popNumber(),x=stack.popNumber();
            return new double[]{x,y,w,h};
        }
        String textOperand(Object value) {
            if(value instanceof String s) return s;
            if(value instanceof PsString s) return s.toString();
            throw error("typecheck");
        }
        final Map<Dictionary,Type1FontProgram> nativeFonts=new IdentityHashMap<>();
        final Set<Dictionary> fontDependencies=Collections.newSetFromMap(new IdentityHashMap<>());
        void invalidateFontDictionary(Dictionary target){if(fontDependencies.contains(target))clearNativeFonts();}
        void clearNativeFonts(){nativeFonts.clear();fontDependencies.clear();}
        byte[] fontBytes(Object value){
            String text=textOperand(value);byte[] bytes=new byte[text.length()];
            for(int i=0;i<bytes.length;i++){tick();bytes[i]=(byte)text.charAt(i);}
            return bytes;
        }
        Type1FontProgram nativeFont(){
            if(!(currentFont.get("CharStrings") instanceof Dictionary chars))return null;
            fontDependencies.add(currentFont);fontDependencies.add(chars);
            if(currentFont.get("Private") instanceof Dictionary priv)fontDependencies.add(priv);
            var cached=nativeFonts.get(chars);if(cached!=null)return cached;
            var glyphs=new HashMap<String,byte[]>();
            for(var entry:chars.entrySet()){tick();glyphs.put(entry.getKey(),fontBytes(entry.getValue()));}
            var subrs=new ArrayList<byte[]>();int lenIV=4;
            if(currentFont.get("Private") instanceof Dictionary priv){
                if(priv.get("lenIV") instanceof Double n)lenIV=integer(n);
                if(priv.get("Subrs") instanceof List<?> list)for(Object item:list){tick();subrs.add(item instanceof String||item instanceof PsString?fontBytes(item):new byte[0]);}
            }
            var program=new Type1FontProgram(glyphs,subrs,lenIV,limit);nativeFonts.put(chars,program);return program;
        }
        Type1Outline.Glyph nativeText(Type1FontProgram program,String text,boolean outlines){
            if(!(currentFont.get("Encoding") instanceof List<?> encoding))throw error("invalidfont");
            double x=0,y=0;var path=new ArrayList<GraphicsModel.Segment>();
            for(int i=0;i<text.length();i++){
                tick();int code=text.charAt(i);
                if(code>=encoding.size()||!(encoding.get(code) instanceof Name name))throw error("invalidfont");
                var glyph=program.glyph(name.text());
                if(outlines)for(var segment:glyph.path()){
                    tick();final double dx=x,dy=y;
                    path.add(switch(segment){
                        case GraphicsModel.Move(var p)->new GraphicsModel.Move(new GraphicsModel.Point(p.x()+dx,p.y()+dy));
                        case GraphicsModel.Line(var p)->new GraphicsModel.Line(new GraphicsModel.Point(p.x()+dx,p.y()+dy));
                        case GraphicsModel.Curve(var a,var b,var p)->new GraphicsModel.Curve(new GraphicsModel.Point(a.x()+dx,a.y()+dy),new GraphicsModel.Point(b.x()+dx,b.y()+dy),new GraphicsModel.Point(p.x()+dx,p.y()+dy));
                        case GraphicsModel.Close ignored->segment;
                    });
                }
                x+=glyph.advance().x();y+=glyph.advance().y();
            }
            return new Type1Outline.Glyph(new GraphicsModel.Point(x,y),path);
        }
        void pushPoint(GraphicsModel.Matrix transform,GraphicsModel.Point p){var point=transform.apply(p.x(),p.y());push(finite(point.x()));push(finite(point.y()));}
        void showText(String text,int depth) {
                    if(currentFont==null)throw error("invalidfont");
                    if(number(currentFont.get("FontType"))==3){
                        if(!(currentFont.get("Encoding") instanceof List<?> encoding))throw error("invalidfont");
                        for(int i=0;i<text.length();i++){
                            tick();int code=text.charAt(i);
                            if(code>=encoding.size()||!(encoding.get(code) instanceof Name glyph))throw error("invalidfont");
                            if(currentFont.get("BuildGlyph") instanceof Procedure builder)type3Glyph(builder,glyph,depth);
                            else type3Glyph(procedure(currentFont.get("BuildChar")),(double)code,depth);
                        }
                        return;
                    }
                    if(!(currentFont.get("FontName") instanceof Name name))throw error("invalidfont");
                    for(int i=0;i<text.length();i++) tick();
                    var program=nativeFont();
                    var glyph=program==null?null:nativeText(program,text,true);
                    var advance=glyph==null?fontMetrics.advance(name.text(),text):glyph.advance();
                    var outline=glyph==null?fontMetrics.outline(name.text(),text):glyph.path();
                    paintTextOutline(advance,outline);
                }
        GraphicsModel.Point textWidth(String text,int depth){
            if(currentFont==null)throw error("invalidfont");
            if(number(currentFont.get("FontType"))==3){
                graphics.save();graphics.beginMeasure();var previous=currentFont;
                try{graphics.move(0,0);showText(text,depth);return graphics.currentPoint();}
                finally{currentFont=previous;graphics.endMeasure();graphics.restore();}
            }
            if(!(currentFont.get("FontName") instanceof Name name))throw error("invalidfont");
            for(int i=0;i<text.length();i++)tick();
            var program=nativeFont();var advance=program==null?fontMetrics.advance(name.text(),text):nativeText(program,text,false).advance();
            var m=matrix(currentFont.get("FontMatrix"));return new GraphicsModel.Point(finite(m.a()*advance.x()+m.c()*advance.y()),finite(m.b()*advance.x()+m.d()*advance.y()));
        }
        void charPath(String text){
            if(currentFont==null||number(currentFont.get("FontType"))!=1||!(currentFont.get("FontName") instanceof Name name))throw error("invalidfont");
            var origin=graphics.currentPoint();var m=matrix(currentFont.get("FontMatrix"));var program=nativeFont();
            var glyph=program==null?null:nativeText(program,text,true);
            var advance=glyph==null?fontMetrics.advance(name.text(),text):glyph.advance();var outline=glyph==null?fontMetrics.outline(name.text(),text):glyph.path();
            graphics.appendOutline(outline,new GraphicsModel.Matrix(1,0,0,1,origin.x(),origin.y()).concat(m));
            graphics.move(origin.x()+m.a()*advance.x()+m.c()*advance.y(),origin.y()+m.b()*advance.x()+m.d()*advance.y());
        }
        void spacedText(String text,double ax,double ay,int character,double cx,double cy,int depth){
            for(int i=0;i<text.length();i++){
                tick();showText(text.substring(i,i+1),depth);
                graphics.relativeMove(ax+(text.charAt(i)==character?cx:0),ay+(text.charAt(i)==character?cy:0));
            }
        }
        void paintTextOutline(GraphicsModel.Point advance,List<GraphicsModel.Segment> outline){
                    var origin=graphics.currentPoint();
                    var m=matrix(currentFont.get("FontMatrix"));
                    graphics.save();
                    try {
                        graphics.concat(new GraphicsModel.Matrix(1,0,0,1,origin.x(),origin.y()));
                        graphics.concat(m);graphics.clear();
                        for(var segment:outline) {
                            tick();
                            switch(segment) {
                                case GraphicsModel.Move(var p) -> graphics.move(p.x(),p.y());
                                case GraphicsModel.Line(var p) -> graphics.line(p.x(),p.y());
                                case GraphicsModel.Curve(var a,var b,var p) -> graphics.curve(a.x(),a.y(),b.x(),b.y(),p.x(),p.y());
                                case GraphicsModel.Close ignored -> graphics.close();
                            }
                        }
                        graphics.paint(GraphicsModel.Paint.FILL);
                    } finally {graphics.restore();}
                    graphics.move(origin.x()+m.a()*advance.x()+m.c()*advance.y(),origin.y()+m.b()*advance.x()+m.d()*advance.y());
                }

        final long[] operatorCounts=Boolean.getBoolean("postscript.operatorCounts")?new long[Opcode.values().length]:null;
        final int opcodeCount=Opcode.values().length;
        final long[] operatorPairs=Boolean.getBoolean("postscript.operatorPairs")?new long[opcodeCount*opcodeCount]:null;
        int previousOpcode=-1;
        final long[] boundPairs=operatorPairs==null?null:new long[opcodeCount*opcodeCount];
        void operator(Opcode opcode,int depth) {
            if(operatorPairs!=null){
                int current=opcode.ordinal();
                if(previousOpcode>=0)operatorPairs[previousOpcode*opcodeCount+current]++;
                previousOpcode=current;
            }

            if(operatorCounts!=null)operatorCounts[opcode.ordinal()]++;
            switch(opcode) {
                case ADD -> binary((a,b)->a+b);
                case SUB -> binary((a,b)->a-b);
                case MUL -> binary((a,b)->a*b);
                case DIV -> binary((a,b)->a/b);
                case NEG -> push(finite(-stack.popNumber()));
                case ABS -> push(Math.abs(stack.popNumber()));
                case SQRT -> {double n=stack.popNumber();if(n<0) throw error("rangecheck");push(Math.sqrt(n));}
                case EXP -> binary(Math::pow);
                case LN -> push(finite(Math.log(stack.popNumber())));
                case LOG -> push(finite(Math.log10(stack.popNumber())));
                case SIN -> push(finite(Math.sin(Math.toRadians(stack.popNumber()%360))));
                case COS -> push(finite(Math.cos(Math.toRadians(stack.popNumber()%360))));
                case ATAN -> {
                    double x=stack.popNumber(),y=stack.popNumber();
                    if(x==0&&y==0) throw error("undefinedresult");
                    double angle=Math.toDegrees(Math.atan2(y,x));
                    push(angle<0?angle+360:angle);
                }
                case FLOOR -> push(Math.floor(stack.popNumber()));
                case CEILING -> push(Math.ceil(stack.popNumber()));
                case ROUND -> push(Math.floor(stack.popNumber()+0.5));
                case TRUNCATE -> {double n=stack.popNumber();push(n<0?Math.ceil(n):Math.floor(n));}
                case IDIV, MOD -> {
                    double b=stack.popNumber(),a=stack.popNumber();
                    if(a!=Math.rint(a)||b!=Math.rint(b)||a<Integer.MIN_VALUE||a>Integer.MAX_VALUE||b<Integer.MIN_VALUE||b>Integer.MAX_VALUE) throw error("typecheck");
                    if(b==0) throw error("undefinedresult");
                    if(opcode==Opcode.IDIV) {
                        if(a==Integer.MIN_VALUE&&b==-1) throw error("rangecheck");
                        push((double)((int)a/(int)b));
                    } else push((double)((int)a%(int)b));
                }
                case DUP -> stack.duplicate();
                case COUNT -> push((double)stack.size());
                case INDEX -> {int n=checkedSize(stack.popNumber());if(n>=stack.size()) throw error("stackunderflow");stack.index(n);}
                case COPY -> {int n=size(pop());for(int i=0;i<n;i++) tick();stack.copy(n);}
                case ROLL -> {
                    double shift=stack.popNumber();
                    if(shift!=Math.rint(shift)||shift<Integer.MIN_VALUE||shift>Integer.MAX_VALUE) throw error("rangecheck");
                    int n=size(pop());for(int i=0;i<n;i++) tick();stack.roll(n,(int)shift);
                }
                case EXCH -> stack.exchange();
                case POP -> stack.discard();
                case CLEAR -> stack.clear();
                case MARK -> push(Mark.ARRAY);
                case COUNTTOMARK -> push((double)stack.countToMark(Mark.ARRAY));
                case CLEARTOMARK -> {int n=stack.countToMark(Mark.ARRAY);for(int i=0;i<=n;i++) {tick();stack.discard();}}
                case NULL -> push(NullValue.INSTANCE);
                case TRUE -> push(true);
                case FALSE -> push(false);
                case CVN -> {
                    Object value=pop();
                    if(value instanceof PsString s) push(new Name(s.toString()));
                    else if(value instanceof String s) push(new Name(s));
                    else throw error("typecheck");
                }
                case CVRS -> {
                    Object target=pop();int radix=integer(pop());double value=stack.popNumber();
                    if(!(target instanceof PsString s))throw error("typecheck");
                    writable(s);
                    if(radix<2||radix>36||!Double.isFinite(value))throw error("rangecheck");
                    String text;
                    if(radix==10)text=value==Math.rint(value)&&value>=Integer.MIN_VALUE&&value<=Integer.MAX_VALUE?Integer.toString((int)value):Double.toString(value);
                    else {
                        if(value<Integer.MIN_VALUE||value>Integer.MAX_VALUE)throw error("rangecheck");
                        text=Integer.toUnsignedString((int)value,radix).toUpperCase(java.util.Locale.ROOT);
                    }
                    if(text.length()>s.length())throw error("rangecheck");
                    clearNativeFonts();
                    for(int i=0;i<text.length();i++){
                        tick();int index=i;
                        if(undoLog.active()&&!globalObject(s)){int old=s.get(index);undoLog.record(()->s.set(index,old));}
                        s.set(index,text.charAt(i));
                    }
                    var result=s.prefix(text.length());
                    if(result!=s){if(globalObject(s))globalObjects.add(result);else if(undoLog.active())lifetime.view(result,s);}
                    push(result);
                }
                case CVI, CVR -> {
                    Object value=pop();
                    double n;
                    if(value instanceof String s) {
                        String input=s.trim();
                        if(!input.matches("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?")) throw error("syntaxerror");
                        try {n=Double.parseDouble(input);} catch(NumberFormatException e) {throw error("syntaxerror");}
                    } else n=number(value);
                    if(!Double.isFinite(n)) throw error("rangecheck");
                    if(opcode==Opcode.CVI) {
                        n=n<0?Math.ceil(n):Math.floor(n);
                        if(n<Integer.MIN_VALUE||n>Integer.MAX_VALUE) throw error("rangecheck");
                    }
                    push(n);
                }
                case TYPE -> {
                    Object value=pop();
                    String type=switch(value) {
                        case Double n -> n==Math.rint(n)&&n>=Integer.MIN_VALUE&&n<=Integer.MAX_VALUE?"integertype":"realtype";
                        case Boolean ignored -> "booleantype";
                        case Name ignored -> "nametype";
                        case Command ignored -> "nametype";
                        case String ignored -> "stringtype";
                        case PsString ignored -> "stringtype";
                        case Dictionary ignored -> "dicttype";
                        case Procedure ignored -> "arraytype";
                        case List<?> ignored -> "arraytype";
                        case Opcode ignored -> "operatortype";
                        case Mark ignored -> "marktype";
                        case NullValue ignored -> "nulltype";
                        case VmSave ignored -> "savetype";
                        case Lexer.Cursor ignored -> "filetype";
                        case DecodeFilter ignored -> "filetype";
                        default -> throw error("typecheck");
                    };
                    push(new Name(type));
                }
                case EQ, NE -> {
                    Object b=pop(),a=pop();
                    boolean equal;
                    if(a instanceof Dictionary||a instanceof List<?>||a instanceof Procedure||
                       b instanceof Dictionary||b instanceof List<?>||b instanceof Procedure) equal=a==b;
                    else if(a instanceof Double x && b instanceof Double y) equal=x.doubleValue()==y.doubleValue();
                    else equal=a.equals(b);
                    push(opcode==Opcode.EQ?equal:!equal);
                }
                case LE, GE -> {double b=stack.popNumber(),a=stack.popNumber();push(opcode==Opcode.LE?a<=b:a>=b);}
                case AND, OR, XOR -> {
                    Object b=pop(),a=pop();
                    if(a instanceof Boolean x && b instanceof Boolean y) {
                        push(switch(opcode){case AND->x&y;case OR->x|y;default->x^y;});
                    } else {
                        int x=integer(a),y=integer(b);
                        push((double)switch(opcode){case AND->x&y;case OR->x|y;default->x^y;});
                    }
                }
                case NOT -> {Object a=pop();if(a instanceof Boolean b) push(!b);else push((double)~integer(a));}
                case BITSHIFT -> {
                    int shift=integer(pop()),value=integer(pop());
                    push((double)(shift>=32||shift<=-32?0:shift>=0?value<<shift:value>>>-shift));
                }
                case LT -> { double b=stack.popNumber(),a=stack.popNumber(); push(a<b); }
                case GT -> { double b=stack.popNumber(),a=stack.popNumber(); push(a>b); }
                case DEF -> {
                    Object operand=pop();
                    if (!(pop() instanceof Name n)) throw error("typecheck");
                    dictionaries.getLast().writable();
                    putDictionary(dictionaries.getLast(),n.text(),operand);
                }
                case DICT -> {
                    size(pop());
                    push(allocated(new Dictionary()));
                }
                case BEGIN -> {
                    if (!(pop() instanceof Dictionary d)) throw error("typecheck");
                    if (dictionaries.size() >= 128) throw error("dictstackoverflow");
                    readable(d);dictionaries.add(d);
                }
                case END -> {
                    if (dictionaries.size() == 3) throw error("dictstackunderflow");
                    dictionaries.removeLast();
                }
                case COUNTDICTSTACK -> push((double)dictionaries.size());
                case DICTSTACK -> {
                    Object target=pop();
                    if(!(target instanceof List<?> a)) throw error("typecheck");
                    if(!isWritable(a)) throw error("invalidaccess");
                    int n=dictionaries.size();
                    if(a.size()<n) throw error("rangecheck");
                    for(int i=0;i<n;i++) {tick();setArray(a,i,dictionaries.get(i));}
                    if(a.size()==n) push(a);else {
                        // A subList preserves writes to the original backing array.
                        push(arrayView(a,0,n));
                    }
                }
                case CLEARDICTSTACK -> {
                    while(dictionaries.size()>3) {tick();dictionaries.removeLast();}
                }
                case CURRENTDICT -> push(dictionaries.getLast());
                case FONTDIRECTORY -> push(fonts);
                case DEFINEFONT -> {
                    Object value=pop(),key=pop();
                    if(!(value instanceof Dictionary font)||!(key instanceof Name name)) throw error("typecheck");
                    if(!font.containsKey("FontType")||!font.containsKey("FontMatrix")) throw error("invalidfont");
                    clearNativeFonts();
                    mutations.put(fonts,name.text(),font);makeReadonly(font);push(font);
                }
                case SCALEFONT -> {
                    double scale=stack.popNumber();
                    push(transformedFont(font(pop()),new GraphicsModel.Matrix(scale,0,0,scale,0,0)));
                }
                case MAKEFONT -> {
                    var transform=matrix(pop());
                    push(transformedFont(font(pop()),transform));
                }
                case SETFONT -> currentFont=font(pop());
                case SHOW -> showText(textOperand(pop()),depth);
                case ASHOW -> {String text=textOperand(pop());double ay=stack.popNumber(),ax=stack.popNumber();spacedText(text,ax,ay,-1,0,0,depth);}
                case WIDTHSHOW, AWIDTHSHOW -> {
                    String text=textOperand(pop());double ax=0,ay=0;
                    if(opcode==Opcode.AWIDTHSHOW){ay=stack.popNumber();ax=stack.popNumber();}
                    int code=integer(pop());double cy=stack.popNumber(),cx=stack.popNumber();
                    if(code<0||code>255)throw error("rangecheck");spacedText(text,ax,ay,code,cx,cy,depth);
                }
                case XSHOW,YSHOW,XYSHOW -> {
                    Object target=pop();String text=textOperand(pop());
                    if(!(target instanceof List<?> array))throw error("typecheck");readable(array);int stride=opcode==Opcode.XYSHOW?2:1;
                    if((long)text.length()*stride>array.size())throw error("rangecheck");
                    for(int i=0;i<text.length();i++){
                        tick();double dx=opcode==Opcode.YSHOW?0:number(array.get(i*stride));double dy=opcode==Opcode.XSHOW?0:number(array.get(i*stride+stride-1));
                        var origin=graphics.currentPoint();showText(text.substring(i,i+1),depth);graphics.move(origin.x()+dx,origin.y()+dy);
                    }
                }
                case KSHOW -> {
                    String text=textOperand(pop());var proc=procedure(pop());
                    for(int i=0;i<text.length();i++){
                        tick();showText(text.substring(i,i+1),depth);
                        if(i+1<text.length()){push((double)text.charAt(i));push((double)text.charAt(i+1));run(proc.executable(),depth+1);}
                    }
                }
                case CSHOW -> {
                    String text=textOperand(pop());var proc=procedure(pop());
                    for(int i=0;i<text.length();i++){
                        tick();var width=textWidth(text.substring(i,i+1),depth);
                        push((double)text.charAt(i));push(width.x());push(width.y());run(proc.executable(),depth+1);
                    }
                }
                case CHARPATH -> {bool(pop());charPath(textOperand(pop()));}
                case STRINGWIDTH -> {var width=textWidth(textOperand(pop()),depth);push(width.x());push(width.y());}
                case GLYPHSHOW -> {if(!(pop() instanceof Name n)) throw error("typecheck");glyphShow(n,depth);}
                case SETCHARWIDTH -> {double y=stack.popNumber(),x=stack.popNumber();glyphWidth(x,y);}
                case SETCACHEDEVICE, SETCACHEDEVICE2 -> {for(int i=0;i<(opcode==Opcode.SETCACHEDEVICE2?8:4);i++) stack.popNumber();double y=stack.popNumber(),x=stack.popNumber();glyphWidth(x,y);}
                case CURRENTFONT -> {if(currentFont==null) throw error("invalidfont");push(currentFont);}
                case FINDFONT -> push(findFont(pop()));
                case SELECTFONT -> {
                    Object transform=pop();
                    Dictionary source=findFont(pop());
                    GraphicsModel.Matrix m;
                    if(transform instanceof Double scale) m=new GraphicsModel.Matrix(scale,0,0,scale,0,0);
                    else m=matrix(transform);
                    currentFont=transformedFont(source,m);
                }
                case UNDEFINEFONT -> {
                    if(!(pop() instanceof Name name)) throw error("typecheck");
                    clearNativeFonts();
                    mutations.remove(fonts,name.text());
                }
                case SETGLOBAL -> globalAllocation=bool(pop());
                case CURRENTGLOBAL -> push(globalAllocation);
                case EEXEC -> {
                    Object file=pop();
                    if(!(file instanceof Lexer.Cursor source)||source!=input) throw error("typecheck");
                    if(encryptedInput!=null||depth>=127) throw error("limitcheck");
                    var decoder=new EexecInput(source,this::tick);
                    var filtered=new Lexer.Cursor(decoder::read,limit,maxSourceChars);
                    encryptedInput=filtered;input=filtered;
                    try {executeCursor(this,filtered,depth+1);}
                    finally {input=source;encryptedInput=null;}
                }
                case FILTER -> filter();
                case CLOSEFILE -> {
                    Object file=pop();
                    if(file instanceof DecodeFilter filter){filter.close();break;}
                    if(file!=input||input==null) throw error("typecheck");
                    if(input!=encryptedInput) throw error("unsupported: closefile on main input");
                    input=null;
                }
                case CURRENTFILE -> {if(input==null) throw error("unsupported: currentfile requires streaming execution");push(input);}
                case READ -> {
                    Object file=pop();if(!isFile(file)) throw error("typecheck");
                    tick();int value=readFile(file);if(value<0) push(false);else {push((double)value);push(true);}
                }
                case READSTRING, READHEXSTRING -> {
                    Object target=pop(),file=pop();
                    if(!(target instanceof PsString s)||!isFile(file)) throw error("typecheck");
                    writable(s);
                    clearNativeFonts();
                    boolean journal=undoLog.active()&&!globalObject(s);
                    boolean hex=opcode==Opcode.READHEXSTRING;
                    int n=0,high=-1;
                    if(hex&&!journal&&file instanceof Lexer.Cursor cursor)n=cursor.readHexInto(s,this::tick);
                    else {
                    while(n<s.length()){
                        tick();int value=readFile(file);
                        if(value<0) break;
                        if(hex){
                            int digit=value>='0'&&value<='9'?value-'0':value>='a'&&value<='f'?value-'a'+10:value>='A'&&value<='F'?value-'A'+10:-1;
                            if(digit<0) continue;
                            if(high<0){high=digit;continue;}
                            value=(high<<4)|digit;high=-1;
                        }
                        int index=n++;
                        if(journal){int old=s.get(index);undoLog.record(()->s.set(index,old));}
                        s.set(index,value);
                    }
                    if(n<s.length()&&high>=0){
                        int index=n++;
                        if(journal){int old=s.get(index);undoLog.record(()->s.set(index,old));}
                        s.set(index,high<<4);
                    }
                    }
                    PsString result=s.prefix(n);
                    if(result!=s){
                        if(globalObject(s)) globalObjects.add(result);
                        else if(undoLog.active()) lifetime.view(result,s);
                    }
                    push(result);push(n==s.length());
                }
                case SYSTEMDICT -> push(system);
                case STATUSDICT -> push(status);
                case ISOLATIN1ENCODING -> push(system.get("ISOLatin1Encoding"));
                case GLOBALDICT -> push(global);
                case USERDICT -> push(user);
                case KNOWN -> {
                    Object key=pop(),target=pop();
                    if(!(target instanceof Dictionary d)) throw error("typecheck");
                    readable(d);push(d.containsKey(dictionaryKey(key)));
                }
                case WHERE -> {
                    if(!(pop() instanceof Name n)) throw error("typecheck");
                    var d=containing(n.text());
                    if(d!=null) {push(d);push(true);} else push(false);
                }
                case UNDEF -> {
                    Object key=pop(),target=pop();
                    if(!(target instanceof Dictionary d)) throw error("typecheck");
                    d.writable();removeDictionary(d,dictionaryKey(key));
                }
                case STORE -> {
                    Object value=pop();
                    if(!(pop() instanceof Name n)) throw error("typecheck");
                    var d=containing(n.text());
                    var target=d==null?dictionaries.getLast():d;
                    target.writable();putDictionary(target,n.text(),value);
                }
                case LOAD -> {
                    if (!(pop() instanceof Name n)) throw error("typecheck");
                    Object found=lookup(n.text());
                    if (found==null) throw error("undefined: "+n.text());
                    push(found);
                }
                case DICT_OPEN -> push(Mark.DICTIONARY);
                case DICT_CLOSE -> {
                    var items=new ArrayList<Object>();
                    while(!stack.isEmpty() && stack.peek()!=Mark.DICTIONARY) {
                        tick(); items.add(pop());
                    }
                    if(stack.isEmpty()) throw error("unmatchedmark");
                    pop();
                    if(items.size()%2!=0) throw error("rangecheck");
                    var dictionary=allocated(new Dictionary());
                    for(int i=items.size()-1;i>=1;i-=2) {
                        if(!(items.get(i) instanceof Name key)) throw error("typecheck");
                        checkGlobalReference(dictionary,items.get(i-1));dictionary.put(key.text(),items.get(i-1));
                    }
                    push(dictionary);
                }
                case ARRAY_OPEN -> push(Mark.ARRAY);
                case ARRAY_CLOSE -> {
                    var items=new ArrayList<Object>();
                    while (!stack.isEmpty() && stack.peek()!=Mark.ARRAY) { tick(); items.add(pop()); }
                    if (stack.isEmpty()) throw error("unmatchedmark");
                    pop();
                    Collections.reverse(items);
                    var array=allocated(new PsArray(items.toArray()));
                    for(Object item:items) checkGlobalReference(array,item);
                    push(array);
                }
                case STRING -> {int n=size(pop());for(int j=0;j<n;j++) tick();push(allocated(new PsString(n)));}
                case ARRAY -> {
                    int n=size(pop());
                    for (int i=0;i<n;i++) tick();
                    var data=new Object[n];Arrays.fill(data,NullValue.INSTANCE);push(allocated(new PsArray(data)));
                }
                case ALOAD -> {
                    Object target=pop();
                    if(!(target instanceof List<?> a)) throw error("typecheck");
                    readable(a);for(Object item:a) {tick();push(item);}
                    push(a);
                }
                case ASTORE -> {
                    Object target=pop();
                    if(!(target instanceof List<?> a)) throw error("typecheck");
                    if(!isWritable(a)) throw error("invalidaccess");
                    if(stack.size()<a.size()) throw error("stackunderflow");
                    for(int i=a.size()-1;i>=0;i--) {tick();setArray(a,i,pop());}
                    push(a);
                }
                case LENGTH -> {
                    Object o=pop();readable(o);
                    if (o instanceof Procedure p) push((double)p.body.size());
                    else if (o instanceof List<?> a) push((double)a.size());
                    else if (o instanceof Dictionary d) push((double)d.size());
                    else if (o instanceof String s) push((double)s.length());
                    else if(o instanceof PsString s) push((double)s.length());
                    else throw error("typecheck");
                }
                case GETINTERVAL -> {
                    int count=size(pop()),index=size(pop());Object target=pop();readable(target);
                    if(target instanceof List<?> a) {
                        if(index>a.size()||count>a.size()-index) throw error("rangecheck");
                        push(arrayView(a,index,index+count));
                    } else if(target instanceof String s) {
                        if(index>s.length()||count>s.length()-index) throw error("rangecheck");
                        push(s.substring(index,index+count));
                    } else throw error("typecheck");
                }
                case PUTINTERVAL -> {
                    Object source=pop();int index=size(pop());Object target=pop();
                    if(!(source instanceof List<?> from)||!(target instanceof List<?> to)) throw error("typecheck");
                    readable(from);writable(to);
                    if(index>to.size()||from.size()>to.size()-index) throw error("rangecheck");
                    for(int i=0;i<from.size();i++) tick();
                    clearNativeFonts();
                    if(!undoLog.active() && !globalObject(to) && from instanceof PsArray src && to instanceof PsArray dst) dst.copyFrom(index,src);
                    else {
                        var values=new ArrayList<>(from);
                        for(int i=0;i<values.size();i++) setArray(to,index+i,values.get(i));
                    }
                }
                case GET -> {
                    Object key=pop(), target=pop();
                    try {readable(target);
                    if(target instanceof Procedure p) {int i=size(key);if(i>=p.body.size())throw error("rangecheck");push(p.body.get(i));}
                    else if(target instanceof PsString s) {int i=size(key);if(i>=s.length()) throw error("rangecheck");push((double)s.get(i));}
                    else if(target instanceof String s) {int i=size(key);if(i>=s.length()) throw error("rangecheck");push((double)s.charAt(i));}
                    else if (target instanceof List<?> a) {
                        int i=size(key);
                        if (i>=a.size()) throw error("rangecheck");
                        push(a.get(i));
                    } else if (target instanceof Dictionary d) {
                        String name=dictionaryKey(key);
                        if (!d.containsKey(name)) throw error("undefined: "+name);
                        push(d.get(name));
                    } else throw error("typecheck");
                    } catch(IllegalArgumentException e){
                        if(input==null)throw e;
                        throw new IllegalArgumentException(e.getMessage()+" [get target="+target.getClass().getSimpleName()+", key="+key.getClass().getSimpleName()+"]",e);
                    }
                }
                case PUT -> {
                    Object item=pop(),key=pop(),target=pop();
                    if(target instanceof Procedure p){
                        writable(p);int index=size(key);if(index>=p.body.size())throw error("rangecheck");checkGlobalReference(p,item);
                        var old=p.body;var oldInstructions=p.instructions;
                        if(undoLog.active()&&!globalObject(p))undoLog.record(()->{p.body=old;p.instructions=oldInstructions;});
                        var replacement=new ArrayList<>(old);replacement.set(index,item);p.replaceBody(replacement);
                    }
                    else if (target instanceof Dictionary d) {d.writable();putDictionary(d,dictionaryKey(key),item);}
                    else if(target instanceof PsString s) {int i=size(key),b=integer(item);if(i>=s.length()||b<0||b>255) throw error("rangecheck");writable(s);clearNativeFonts();if(undoLog.active()&&!globalObject(s)){int old=s.get(i);undoLog.record(()->s.set(i,old));}s.set(i,b);}
                    else if (target instanceof List<?> a) {
                        int i=size(key);
                        if (i>=a.size()) throw error("rangecheck");
                        setArray(a,i,item);
                    } else throw error("typecheck");
                }
                case SAVE -> saveVm();
                case RESTORE -> restoreVm(pop());
                case GSAVE -> {graphics.save();savedFonts.add(currentFont);}
                case GRESTORE -> {graphics.restore();currentFont=savedFonts.removeLast();}
                case GRESTOREALL -> {
                    if(!vmSaves.isEmpty()){
                        var save=vmSaves.getLast();graphics.restoreCheckpoint(save.graphics());currentFont=save.font();savedFonts.clear();savedFonts.addAll(save.fontStack());
                    }else while(!savedFonts.isEmpty()){tick();graphics.restore();currentFont=savedFonts.removeLast();}
                }
                case NEWPATH -> graphics.clear();
                case PATHFORALL -> {
                    var close=procedure(pop());var curve=procedure(pop());var line=procedure(pop());var move=procedure(pop());
                    var path=graphics.normalizedPath();var inverse=graphics.inverseMatrix();
                    looping(()->{for(var segment:path){
                        tick();
                        switch(segment){
                            case GraphicsModel.Move m->{pushPoint(inverse,m.point());run(move.executable(),depth+1);}
                            case GraphicsModel.Line l->{pushPoint(inverse,l.point());run(line.executable(),depth+1);}
                            case GraphicsModel.Curve c->{pushPoint(inverse,c.first());pushPoint(inverse,c.second());pushPoint(inverse,c.end());run(curve.executable(),depth+1);}
                            case GraphicsModel.Close ignored->run(close.executable(),depth+1);
                        }
                    }});
                }
                case FLATTENPATH -> graphics.flattenPath();
                case REVERSEPATH -> graphics.reversePath();
                case SETFLAT -> graphics.flatness(stack.popNumber());
                case CURRENTFLAT -> push(graphics.flatness());
                case PATHBBOX -> {for(double coordinate:graphics.pathBounds()) push(coordinate);}
                case CURRENTPOINT -> {var p=graphics.currentPoint();push(p.x());push(p.y());}
                case RMOVETO -> {double y=stack.popNumber(),x=stack.popNumber();graphics.relativeMove(x,y);}
                case RLINETO -> {double y=stack.popNumber(),x=stack.popNumber();graphics.relativeLine(x,y);}
                case RCURVETO -> {
                    double y3=stack.popNumber(),x3=stack.popNumber(),y2=stack.popNumber(),x2=stack.popNumber(),y1=stack.popNumber(),x1=stack.popNumber();
                    graphics.relativeCurve(x1,y1,x2,y2,x3,y3);
                }
                case MOVETO -> { double y=stack.popNumber(),x=stack.popNumber(); graphics.move(x,y); }
                case LINETO -> { double y=stack.popNumber(),x=stack.popNumber(); graphics.line(x,y); }
                case CURVETO -> {
                    double y3=stack.popNumber(),x3=stack.popNumber(),y2=stack.popNumber(),x2=stack.popNumber(),y1=stack.popNumber(),x1=stack.popNumber();
                    graphics.curve(x1,y1,x2,y2,x3,y3);
                }
                case ARC,ARCN -> {
                    double to=stack.popNumber(),from=stack.popNumber(),radius=stack.popNumber(),y=stack.popNumber(),x=stack.popNumber();
                    graphics.arc(x,y,radius,from,to,opcode==Opcode.ARCN);
                }
                case ARCT, ARCTO -> {
                    double radius=stack.popNumber(),y2=stack.popNumber(),x2=stack.popNumber(),y1=stack.popNumber(),x1=stack.popNumber();
                    var tangents=graphics.tangentArc(x1,y1,x2,y2,radius);if(opcode==Opcode.ARCTO)for(double value:tangents)push(value);
                }
                case CLOSEPATH -> graphics.close();
                case SHOWPAGE -> {if(glyphMetrics!=null)throw error("invalidaccess");graphics.showPage();}
                case COPYPAGE -> {if(glyphMetrics!=null)throw error("invalidaccess");graphics.copyPage();}
                case ERASEPAGE -> {if(glyphMetrics!=null)throw error("invalidaccess");graphics.erasePage();}
                case INITCLIP -> graphics.initClip();
                case INITGRAPHICS -> graphics.initGraphics();
                case STROKE -> graphics.paint(GraphicsModel.Paint.STROKE);
                case FILL -> graphics.paint(GraphicsModel.Paint.FILL);
                case RECTCLIP -> graphics.rectClip(rectangleOperands());
                case IMAGE -> rasterImage(RasterImage.Format.GRAY8,depth);
                case COLORIMAGE -> colorImage(depth);
                case IMAGEMASK -> rasterImage(RasterImage.Format.MASK8,depth);
                case RECTFILL -> graphics.rectPaint(rectangleOperands(),GraphicsModel.Paint.FILL);
                case RECTSTROKE -> graphics.rectPaint(rectangleOperands(),GraphicsModel.Paint.STROKE);
                case CLIP -> graphics.clip(false);
                case EOCLIP -> graphics.clip(true);
                case EOFILL -> graphics.paint(GraphicsModel.Paint.EVEN_ODD_FILL);
                case CURRENTLINEWIDTH -> push(graphics.width());
                case CURRENTMITERLIMIT -> push(graphics.miterLimit());
                case CURRENTLINECAP -> push((double)graphics.lineCap());
                case CURRENTLINEJOIN -> push((double)graphics.lineJoin());
                case CURRENTGRAY -> push(graphics.gray());
                case CURRENTCMYKCOLOR -> {for(double component:graphics.cmyk())push(component);}
                case CURRENTCOLORSPACE -> push(allocated(new ArrayList<>(List.of(new Name(graphics.space().name())))));
                case SETCOLORSPACE -> {
                    Object value=pop();if(value instanceof List<?> array){if(array.size()!=1)throw error("rangecheck");value=array.getFirst();}
                    if(!(value instanceof Name name))throw error("typecheck");
                    try{graphics.space(GraphicsState.Space.valueOf(name.text()));}catch(IllegalArgumentException ex){throw error("rangecheck: unsupported color space");}
                }
                case CURRENTCOLOR -> {
                    switch(graphics.space()){
                        case DeviceGray -> push(graphics.gray());
                        case DeviceRGB -> {var c=graphics.color();push(c.red());push(c.green());push(c.blue());}
                        case DeviceCMYK -> {for(double component:graphics.cmyk())push(component);}
                    }
                }
                case SETCOLOR -> {
                    switch(graphics.space()){
                        case DeviceGray -> graphics.gray(stack.popNumber());
                        case DeviceRGB -> {double b=stack.popNumber(),g=stack.popNumber(),r=stack.popNumber();graphics.rgb(r,g,b);}
                        case DeviceCMYK -> {double k=stack.popNumber(),y=stack.popNumber(),m=stack.popNumber(),c=stack.popNumber();graphics.cmyk(c,m,y,k);}
                    }
                }
                case SETCMYKCOLOR -> {double k=stack.popNumber(),y=stack.popNumber(),m=stack.popNumber(),c=stack.popNumber();graphics.cmyk(c,m,y,k);}
                case CURRENTRGBCOLOR -> {var color=graphics.color();push(color.red());push(color.green());push(color.blue());}
                case SETLINECAP -> graphics.lineCap(stack.popNumber());
                case SETDASH -> {
                    double offset=stack.popNumber();
                    if(!(pop() instanceof List<?> values)) throw error("typecheck");
                    var pattern=new ArrayList<Double>(values.size());
                    for(Object value:values) {tick();pattern.add(number(value));}
                    graphics.dash(pattern,offset);
                }
                case CURRENTDASH -> {push(allocated(new ArrayList<>(graphics.dash())));push(graphics.dashOffset());}
                case SETLINEJOIN -> graphics.lineJoin(stack.popNumber());
                case SETMITERLIMIT -> graphics.miterLimit(stack.popNumber());
                case SETLINEWIDTH -> graphics.width(stack.popNumber());
                case SETGRAY -> graphics.gray(stack.popNumber());
                case SETHSBCOLOR -> {
                    double v=Math.clamp(stack.popNumber(),0,1),s=Math.clamp(stack.popNumber(),0,1),h=Math.clamp(stack.popNumber(),0,1);
                    double sector=(h==1?0:h)*6;
                    int i=(int)sector;double f=sector-i,p=v*(1-s),q=v*(1-s*f),t=v*(1-s*(1-f));
                    switch(i) {
                        case 0 -> graphics.rgb(v,t,p);
                        case 1 -> graphics.rgb(q,v,p);
                        case 2 -> graphics.rgb(p,v,t);
                        case 3 -> graphics.rgb(p,q,v);
                        case 4 -> graphics.rgb(t,p,v);
                        default -> graphics.rgb(v,p,q);
                    }
                }
                case CURRENTHSBCOLOR -> {
                    var color=graphics.color();double r=color.red(),g=color.green(),b=color.blue();
                    double max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b)),delta=max-min,h=0;
                    if(delta!=0) {
                        h=(max==r?(g-b)/delta:max==g?2+(b-r)/delta:4+(r-g)/delta)/6;
                        if(h<0) h+=1;
                    }
                    push(h);push(max==0?0:delta/max);push(max);
                }
                case SETRGBCOLOR -> { double b=stack.popNumber(),g=stack.popNumber(),r=stack.popNumber();graphics.rgb(r,g,b); }
                case MAKEPATTERN -> {
                    var transform=matrix(pop());
                    if(!(pop() instanceof Dictionary source)) throw error("typecheck");
                    if(number(source.get("PatternType"))!=1) throw error("rangecheck");
                    double paintType=number(source.get("PaintType")),tilingType=number(source.get("TilingType"));
                    if((paintType!=1&&paintType!=2)||(tilingType!=1&&tilingType!=2&&tilingType!=3)) throw error("rangecheck");
                    if(!(source.get("BBox") instanceof List<?> box)||box.size()!=4) throw error("typecheck");
                    for(Object value:box) number(value);
                    if(number(source.get("XStep"))==0||number(source.get("YStep"))==0) throw error("rangecheck");
                    procedure(source.get("PaintProc"));
                    var result=allocated(new Dictionary());
                    for(var entry:source.entrySet()) {tick();result.put(entry.getKey(),entry.getValue());}
                    var m=graphics.matrix().concat(transform);
                    var patternMatrix=allocated(new ArrayList<>(List.of(m.a(),m.b(),m.c(),m.d(),m.e(),m.f())));
                    readOnlyObjects.add(patternMatrix);
                    result.put("PatternMatrix",patternMatrix);
                    result.readOnly=true;
                    push(result);
                }
                case MATRIX -> push(allocated(new ArrayList<>(List.of(1.0,0.0,0.0,1.0,0.0,0.0))));
                case CURRENTMATRIX -> writeMatrix(pop(),graphics.matrix());
                case DEFAULTMATRIX -> writeMatrix(pop(),GraphicsModel.Matrix.identity());
                case SETMATRIX -> graphics.setMatrix(matrix(pop()));
                case TRANSFORM,DTRANSFORM,ITRANSFORM,IDTRANSFORM -> {
                    Object last=pop();
                    GraphicsModel.Matrix m;
                    double y;
                    if(last instanceof List<?>) {m=matrix(last);y=stack.popNumber();}
                    else {m=graphics.matrix();y=number(last);}
                    double x=stack.popNumber();
                    boolean delta=opcode==Opcode.DTRANSFORM||opcode==Opcode.IDTRANSFORM;
                    boolean inverse=opcode==Opcode.ITRANSFORM||opcode==Opcode.IDTRANSFORM;
                    double u,v;
                    if(inverse) {
                        if(!delta) {x-=m.e();y-=m.f();}
                        double det=m.a()*m.d()-m.b()*m.c();
                        if(det==0||!Double.isFinite(det)) throw error("undefinedresult");
                        u=(m.d()*x-m.c()*y)/det;v=(m.a()*y-m.b()*x)/det;
                    } else {
                        u=m.a()*x+m.c()*y+(delta?0:m.e());
                        v=m.b()*x+m.d()*y+(delta?0:m.f());
                    }
                    u=finite(u);v=finite(v);push(u);push(v);
                }
                case CONCATMATRIX -> {
                    Object target=pop();
                    var second=matrix(pop());var first=matrix(pop());
                    writeMatrix(target,second.concat(first));
                }
                case INVERTMATRIX -> {
                    Object target=pop();var m=matrix(pop());
                    double det=m.a()*m.d()-m.b()*m.c();
                    if(det==0||!Double.isFinite(det)) throw error("undefinedresult");
                    writeMatrix(target,new GraphicsModel.Matrix(m.d()/det,-m.b()/det,-m.c()/det,m.a()/det,
                        (m.c()*m.f()-m.d()*m.e())/det,(m.b()*m.e()-m.a()*m.f())/det));
                }
                case CONCAT -> graphics.concat(matrix(pop()));
                case TRANSLATE -> {Object top=pop();boolean array=top instanceof List<?>;double y=array?stack.popNumber():number(top),x=stack.popNumber();var m=new GraphicsModel.Matrix(1,0,0,1,x,y);if(array) writeMatrix(top,m);else graphics.concat(m); }
                case SCALE -> {Object top=pop();boolean array=top instanceof List<?>;double y=array?stack.popNumber():number(top),x=stack.popNumber();var m=new GraphicsModel.Matrix(x,0,0,y,0,0);if(array) writeMatrix(top,m);else graphics.concat(m); }
                case ROTATE -> {Object top=pop();boolean array=top instanceof List<?>;double a=Math.toRadians(array?stack.popNumber():number(top)),s=Math.sin(a),c=Math.cos(a);var m=new GraphicsModel.Matrix(c,s,-s,c,0,0);if(array) writeMatrix(top,m);else graphics.concat(m); }
                case READONLY -> {
                    Object value=pop();if(!composite(value)) throw error("typecheck");
                    makeReadonly(value);
                    push(value);
                }
                case NOACCESS -> {
                    Object value=pop();if(!composite(value))throw error("typecheck");
                    if(!noAccessObjects.contains(value)&&undoLog.active()&&!globalObject(value))undoLog.record(()->noAccessObjects.remove(value));
                    noAccessObjects.add(value);push(value);
                }
                case EXECUTEONLY -> {
                    Object value=pop();if(!(value instanceof Procedure)) throw error("typecheck");
                    if(!executeOnlyObjects.contains(value)&&undoLog.active()&&!globalObject(value)) undoLog.record(()->executeOnlyObjects.remove(value));
                    executeOnlyObjects.add(value);push(value);
                }
                case RCHECK -> {Object value=pop();if(!composite(value)) throw error("typecheck");push(!noAccessObjects.contains(value)&&!executeOnlyObjects.contains(value));}
                case WCHECK -> {Object value=pop();if(!composite(value)) throw error("typecheck");push(isWritable(value));}
                case BIND -> push(bind(procedure(pop()),depth+1));
                case CVX -> {
                    Object value=pop();
                    if(value instanceof Name n)push(new Command(n.text()));
                    else if(value instanceof List<?> a){readable(a);push(allocated(new Procedure(new ArrayList<>(a))));}
                    else push(value);
                }
                case CVLIT -> {
                    Object value=pop();
                    if(value instanceof Command cmd)push(new Name(cmd.text()));
                    else if(value instanceof Procedure p){readable(p);push(allocated(new PsArray(p.body.toArray())));}
                    else push(value);
                }
                case XCHECK -> {Object value=pop();push(value instanceof Command||value instanceof Procedure||value instanceof Opcode);}
                case EXEC -> {Object value=pop();if(noAccessObjects.contains(value))throw error("invalidaccess");if(value instanceof Opcode op) operator(op,depth);else if(value instanceof Command cmd)command(cmd,depth);else if(value instanceof Procedure p)run(p.executable(),depth+1);else push(value);}
                case IF -> {
                    Procedure p=procedure(pop());
                    if (bool(pop())) run(p.executable(),depth+1);
                }
                case IFELSE -> {
                    Procedure no=procedure(pop()),yes=procedure(pop());
                    run((bool(pop())?yes:no).executable(),depth+1);
                }
                case REPEAT -> {
                    Procedure p=procedure(pop());
                    double count=stack.popNumber();
                    if (count<0 || count!=Math.rint(count) || count>Integer.MAX_VALUE) throw error("rangecheck");
                    looping(()->{for (int i=0;i<(int)count;i++) { tick(); run(p.executable(),depth+1); }});
                }
                case EXIT -> {if(loopDepth==0) throw error("invalidexit");throw new LoopExit();}
                case LOOP -> {
                    Procedure p=procedure(pop());
                    looping(()->{while(true) {tick();run(p.executable(),depth+1);}});
                }
                case FOR -> {
                    Procedure p=procedure(pop());
                    double end=stack.popNumber(),step=stack.popNumber(),start=stack.popNumber();
                    looping(()->{
                        for(double n=start;step>=0?n<=end:n>=end;n=finite(n+step)) {
                            tick();push(n);run(p.executable(),depth+1);
                        }
                    });
                }
                case FORALL -> {
                    Procedure p=procedure(pop());Object target=pop();readable(target);
                    looping(()->{
                        if(target instanceof List<?> a) {
                            for(int i=0;i<a.size();i++) {tick();push(a.get(i));run(p.executable(),depth+1);}
                        } else if(target instanceof String s) {
                            for(int i=0;i<s.length();i++) {tick();push((double)s.charAt(i));run(p.executable(),depth+1);}
                        } else if(target instanceof Dictionary d) {
                            var keys=new ArrayList<String>();
                            for(String key:d.keySet()) {tick();keys.add(key);}
                            for(String key:keys) {
                                tick();Object value=d.get(key);
                                if(value!=null) {push(new Name(key));push(value);run(p.executable(),depth+1);}
                            }
                        } else throw error("typecheck");
                    });
                }
                default -> throw error("undefined: "+opcode.text);
            }
        }
    }
}
