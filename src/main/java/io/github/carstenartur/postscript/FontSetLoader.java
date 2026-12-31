package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.Dictionary;
import io.github.carstenartur.postscript.Interpreter.Name;
import io.github.carstenartur.postscript.Interpreter.Opcode;
import io.github.carstenartur.postscript.Interpreter.State;
import java.util.LinkedHashMap;
import java.util.List;
import static io.github.carstenartur.postscript.Interpreter.error;

/** Job-local FontSetInit procedure set and atomic preparation of its CFF faces. */
final class FontSetLoader {
    private final State state;
    private final int dataLimit;

    FontSetLoader(State state,int dataLimit){
        this.state=state;
        this.dataLimit=dataLimit;
    }

    private Dictionary fontSetInit;
    Dictionary procedureSet(){
        if(fontSetInit==null){
            fontSetInit=new Dictionary();
            fontSetInit.put("StartData",Opcode.FONTSET_STARTDATA);
            fontSetInit.readOnly=true;
            state.globalObjects.add(fontSetInit);
        }
        return fontSetInit;
    }

    // PLRM §§5.8.1 and 8.2. The resource key and the individual font names
    // are independent. Publish nothing until every face has been decoded.
    void startData(){
        Object count=state.pop();
        if(count instanceof Name){
            state.parameterInt(state.pop(),0,dataLimit);
            state.lookupKey(state.popReference());
            throw error("invalidfont: Chameleon font set");
        }
        int length=state.parameterInt(count,0,dataLimit);
        Object key=state.lookupKey(state.popReference());
        if(state.input==null||state.currentDictionary()!=fontSetInit)
            throw error("invalidaccess: StartData needs streaming FontSetInit");
        var payload=state.allocated(new PsString(length));
        CidData.read(state.input,payload,"Binary",state::tick);
        byte[] data=new byte[length];
        payload.copyTo(0,data,0,length);
        var set=state.allocated(new Dictionary());
        state.makeReadonly(payload);
        set.put("GlyphData",payload);
        var members=new LinkedHashMap<String,Dictionary>();
        for(var program:CffOutline.fontSet(data,state::tick)){
            members.put(program.face().name(),prepareFace(program));
        }
        set.readOnly=true;
        state.resourceManager.install("FontSet",key,set);
        for(var entry:members.entrySet()){
            state.fontManager.registerFont(entry.getKey(),entry.getValue(),state.globalAllocation);
        }
        state.clearNativeFonts();
        state.leave();
    }

    private Dictionary prepareFace(CffOutline program){
        var face=program.face();
        var chars=state.allocated(new Dictionary(face.glyphs().size()));
        chars.cffProgram=program;
        for(int gid=0;gid<face.glyphs().size();gid++){
            state.tick();
            program.type2Glyph(gid,false,state::tick);
            chars.put(face.glyphs().get(gid),(double)gid);
        }
        chars.readOnly=true;
        var font=state.allocated(new Dictionary());
        font.put("FontType",2d);
        font.put("PaintType",0d);
        font.put("FontName",new Name(face.name()));
        font.put("CharStrings",chars);
        font.put("FontMatrix",state.allocated(new PsArray(face.matrix().toArray())));
        font.put("FontBBox",state.allocated(new PsArray(face.bbox().toArray())));
        font.put("Encoding",state.allocated(face.encoding()));
        for(String field:List.of("FontMatrix","FontBBox","Encoding"))state.makeReadonly(font.get(field));
        state.fontManager.finishBuiltInFont(font);
        return font;
    }
}
