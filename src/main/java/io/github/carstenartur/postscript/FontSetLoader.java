package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.Dictionary;
import io.github.carstenartur.postscript.Interpreter.Name;
import io.github.carstenartur.postscript.Interpreter.Opcode;
import io.github.carstenartur.postscript.Interpreter.State;
import java.util.LinkedHashMap;
import java.util.Map;
import static io.github.carstenartur.postscript.Interpreter.error;

/** Job-local FontSetInit framing, master resolution and publication (PLRM §§5.8.1, 8.2). */
final class FontSetLoader {
    private final State state;
    private final int dataLimit;
    private final ChameleonDecoder reader;

    FontSetLoader(State state,int dataLimit,ChameleonDecoder reader){
        this.state=state;
        this.dataLimit=dataLimit;
        this.reader=reader;
    }

    boolean hasChameleonReader(){return reader!=null;}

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

    // Keep the program when a job copies CharStrings to replace individual glyphs.
    void copyProgram(Dictionary from,Dictionary to){
        var old=to.indexedProgram;
        boolean copied=to.copiedIndices;
        if(state.undoLog.active()&&!state.globalObject(to))state.undoLog.record(()->{
            to.indexedProgram=old;
            to.copiedIndices=copied;
        });
        to.indexedProgram=from.indexedProgram;
        to.copiedIndices=true;
    }

    void startData(){
        Object operand=state.pop();
        String masterKey=operand instanceof Name name?name.text():null;
        int length=state.parameterInt(masterKey==null?operand:state.pop(),0,dataLimit);
        Object key=state.lookupKey(state.popReference());
        // An unavailable named master is invalid even outside a source stream.
        // Fail before allocating the payload or consuming the next token.
        var master=masterKey==null?null:resolveMaster(masterKey);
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
        var faces=new FontSetFaces(state);
        if(master!=null){
            descriptors(master,data,faces,members);
        }else if(reader==null||length==0||data[0]==1){
            // A malformed CFF1 block must never fall back to a different decoder.
            for(var program:CffOutline.fontSet(data,state::tick))
                members.put(program.face().name(),faces.cff(program));
        }else{
            set.chameleonMaster=reader.readMaster(data,state::tick);
            if(set.chameleonMaster==null)throw error("invalidfont: unknown FontSet");
        }
        set.readOnly=true;
        publish(key,set,members);
        state.leave();
    }

    private ChameleonFont.Master resolveMaster(String key){
        var directory=state.resourceManager.resourceCategory("FontSet",key);
        if(reader==null||directory==null||!(directory.get(key) instanceof Dictionary set)
                ||set.chameleonMaster==null)throw error("invalidfont: missing Chameleon master");
        return set.chameleonMaster;
    }

    private void descriptors(ChameleonFont.Master master,byte[] data,FontSetFaces faces,Map<String,Dictionary> members){
        var descriptors=reader.readDescriptors(master,data,state::tick);
        if(descriptors==null||descriptors.isEmpty())throw error("invalidfont: missing descriptors");
        if(descriptors.size()>256)throw error("limitcheck: Chameleon font count");
        int count=0;
        for(var descriptor:descriptors){
            if(descriptor==null||members.containsKey(descriptor.fontName()))
                throw error("invalidfont: invalid Chameleon descriptor");
            count+=descriptor.glyphs().size();
            if(count>65535)throw error("limitcheck: Chameleon glyph count");
            var program=new ChameleonFont(master,descriptor,state::tick);
            members.put(descriptor.fontName(),faces.chameleon(program));
        }
    }

    // No registration until all faces have been decoded and validated.
    private void publish(Object key,Dictionary set,Map<String,Dictionary> members){
        state.resourceManager.install("FontSet",key,set);
        for(var entry:members.entrySet()){
            var font=entry.getValue();
            if(font.containsKey("CIDFontType"))state.resourceManager.install("CIDFont",entry.getKey(),font);
            else state.fontManager.registerFont(entry.getKey(),font,state.globalAllocation);
        }
        state.clearNativeFonts();
    }
}
