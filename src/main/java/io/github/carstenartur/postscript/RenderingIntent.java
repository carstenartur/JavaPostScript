package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.Dictionary;
import io.github.carstenartur.postscript.Interpreter.Name;
import io.github.carstenartur.postscript.Interpreter.Opcode;
import io.github.carstenartur.postscript.Interpreter.Procedure;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.error;
import static io.github.carstenartur.postscript.Interpreter.procedure;

/** PLRM §7.1.3. Select a rendering dictionary independently of CIE conversion. */
final class RenderingIntent {
    private static final String CATEGORY="ColorRendering";
    private final State state;
    private Dictionary defaults;

    RenderingIntent(State state){this.state=state;}

    // Table 6.6 and §7.4 permit strings. The procedures return literal names.
    private Procedure nameQuery(Opcode query,String key){
        var name=new Name(key);
        var normalize=state.builtInProcedure(name,Opcode.GET,Opcode.DUP,Opcode.TYPE,new Name("stringtype"),
                Opcode.EQ,state.builtInProcedure(Opcode.CVN,Opcode.CVLIT),Opcode.IF);
        var absent=state.builtInProcedure(Opcode.POP,new Name("none"));
        return state.builtInProcedure(query,Opcode.DUP,name,Opcode.KNOWN,normalize,absent,Opcode.IFELSE);
    }

    Dictionary procedures(){
        if(defaults==null){
            var d=new Dictionary();
            d.put("GetPageDeviceName",nameQuery(Opcode.CURRENTPAGEDEVICE,"PageDeviceName"));
            d.put("GetHalftoneName",nameQuery(Opcode.CURRENTHALFTONE,"HalftoneName"));
            d.put("GetSubstituteCRD",state.builtInProcedure(Opcode.DUP,Opcode.TYPE,new Name("nametype"),Opcode.EQ,
                    state.builtInProcedure(Opcode.POP),state.builtInProcedure(Opcode.CVN,Opcode.POP),Opcode.IFELSE,
                    new Name("DefaultColorRendering")));
            d.readOnly=true;
            state.globalObjects.add(d);
            defaults=d;
        }
        return defaults;
    }

    private Name call(Dictionary set,String key,int depth,Object argument){
        if(!set.containsKey(key))throw error("undefined");
        int before=state.stack.size();
        if(argument!=null)state.push(argument);
        state.executeValue(procedure(set.get(key)),depth);
        // Missing output must not turn an unrelated caller operand into a CRD name.
        if(state.stack.size()<=before)throw error("stackunderflow");
        if(state.stack.size()!=before+1||!(state.pop() instanceof Name name))throw error("typecheck");
        return name;
    }

    void select(int depth){
        Object intent=state.pop();
        String prefix=state.resourceManager.resourceName(intent);
        var category=state.resourceManager.resourceCategory("ProcSet",CATEGORY);
        Object value=category==null?procedures():category.get(CATEGORY);
        if(!(value instanceof Dictionary set))throw error("typecheck");
        state.readable(set);
        Name device=call(set,"GetPageDeviceName",depth,null);
        Name screen=call(set,"GetHalftoneName",depth,null);
        String key=prefix+"."+device.text()+"."+screen.text();
        boolean exact=state.resourceManager.resourceCategory(CATEGORY,key)!=null;
        state.push(exact?new Name(key):call(set,"GetSubstituteCRD",depth,intent));
        state.push(exact);
    }
}
