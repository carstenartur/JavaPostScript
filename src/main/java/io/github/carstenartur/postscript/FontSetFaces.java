package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.Dictionary;
import io.github.carstenartur.postscript.Interpreter.Name;
import io.github.carstenartur.postscript.Interpreter.State;
import java.util.Arrays;
import java.util.List;

/**
 * Build VM dictionaries from decoded data. Only named fonts have indexed CharStrings.
 *
 * PLRM §5.8.1 describes integer glyph selectors in CharStrings. CID-keyed faces instead expose
 * CIDFontType and CIDSystemInfo entries (§§5.11.2–5.11.3).
 */
final class FontSetFaces {
    private final State state;

    FontSetFaces(State state){this.state=state;}

    Dictionary chameleon(ChameleonFont program){
        var descriptor=program.descriptor();
        Object[] codes=new Object[256];
        Arrays.fill(codes,new Name(".notdef"));
        descriptor.encoding().forEach((code,name)->codes[code]=new Name(name));
        var font=named(program,descriptor.fontName(),program.glyphNames(),new PsArray(codes));
        return finish(font,List.of(.001d,0d,0d,.001d,0d,0d),program.bbox());
    }

    Dictionary cff(CffOutline program){
        var face=program.face();
        var cid=program.cidFace();
        int count=cid==null?face.glyphs().size():cid.glyphs().size();
        for(int gid=0;gid<count;gid++){
            state.tick();
            program.glyph(gid,false,state::tick);
        }
        var font=cid==null?named(program,face.name(),face.glyphs(),face.encoding()):cidFont(program,cid);
        return finish(font,face.matrix(),face.bbox());
    }

    private Dictionary named(FontSetProgram program,String name,List<String> names,PsArray encoding){
        var font=state.allocated(new Dictionary());
        var chars=state.allocated(new Dictionary(names.size()));
        chars.indexedProgram=program;
        for(int gid=0;gid<names.size();gid++)chars.put(names.get(gid),(double)gid);
        chars.readOnly=true;
        font.put("FontType",(double)program.fontType());
        font.put("FontName",new Name(name));
        font.put("CharStrings",chars);
        font.put("Encoding",state.allocated(encoding));
        state.makeReadonly(encoding);
        return font;
    }

    private Dictionary cidFont(CffOutline program,CffOutline.CidFace cid){
        var font=state.allocated(new Dictionary());
        var system=state.allocated(new Dictionary());
        system.put("Registry",literal(cid.registry()));
        system.put("Ordering",literal(cid.ordering()));
        system.put("Supplement",(double)cid.supplement());
        system.readOnly=true;
        font.cffProgram=program;
        font.put("FontType",9d);
        font.put("CIDFontType",0d);
        font.put("CIDFontName",new Name(program.face().name()));
        font.put("CIDSystemInfo",system);
        font.put("CIDCount",(double)cid.count());
        return font;
    }

    private PsString literal(String value){
        var result=state.allocated(new PsString(value.length()));
        for(int i=0;i<value.length();i++)result.set(i,value.charAt(i));
        state.makeReadonly(result);
        return result;
    }

    private Dictionary finish(Dictionary font,List<Double> matrix,List<Double> bounds){
        font.put("PaintType",0d);
        font.put("FontMatrix",state.fontManager.fontArray(matrix.toArray()));
        font.put("FontBBox",state.fontManager.fontArray(bounds.toArray()));
        state.fontManager.finishBuiltInFont(font);
        return font;
    }
}
