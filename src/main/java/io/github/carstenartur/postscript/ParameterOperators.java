package io.github.carstenartur.postscript;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.Interpreter.*;
import io.github.carstenartur.postscript.Interpreter.Dictionary;

/** Per-job user, system and virtual device parameters (PLRM Appendix C). */
final class ParameterOperators {
    private static final long CLOCK_ORIGIN=System.nanoTime();
    private static final String[] VERSION_PARTS=BuildIdentity.VERSION.split("[-+]")[0].split("[.]");
    private static final String VERSION=VERSION_PARTS[0]+"."+VERSION_PARTS[1];
    private static final double REVISION=VERSION_PARTS.length>2?Double.parseDouble(VERSION_PARTS[2]):0d;
    private int profileSize=-1;
    private final long started=System.nanoTime();
    private final Dictionary status=new Dictionary();
    private final State state;
    private final Interpreter outer;

    ParameterOperators(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
    }

    void installIdentity(Dictionary system){
        system.put("languagelevel",(double)outer.languageLevel().number());
        system.put("product",state.systemString("JavaPostScript"));
        system.put("revision",REVISION);
        system.put("version",state.systemString(VERSION));
        system.put("productversion",state.systemString(BuildIdentity.VERSION));
        status.put("product",system.get("product"));
        status.put("version",system.get("version"));
        // Legacy image prologs query this procedure before selecting RGB planes.
        var processColors=new Procedure(List.of(3d));
        state.readOnlyObjects.add(processColors);
        status.put("processcolors",processColors);
        system.put("statusdict",status);
    }

    // PLRM §8.2. Narrow after conversion to get signed integer wraparound.
    static int milliseconds(long nanos){
        return (int)(nanos/1_000_000L);
    }

    // Appendix C.2. Read at most 100 bytes even for a much longer source.
    private String readJobName(Object value){
        int length=Math.min(100,state.readableStringSize(value));
        var name=new StringBuilder(length);
        for(int i=0;i<length;i++){
            state.tick();
            int b=byteAt(value,i);
            if(b==0)break;
            name.append((char)b);
        }
        return name.toString();
    }

    private Object jobName(){
        if(outer.languageLevel()==LanguageLevel.COMPATIBILITY)return state.jobName;
        var copy=state.allocated(new PsString(state.jobName.length()));
        for(int i=0;i<copy.length();i++){
            state.tick();
            copy.set(i,state.jobName.charAt(i));
        }
        return copy;
    }

    private static int bounded(Object value,int min,int max){
        int n=integer(value);
        if(n<0)throw error("rangecheck");
        return Math.max(min,Math.min(max,n));
    }

    private long memoryLimit(Object value,long used){
        return Math.max(used,bounded(value,0,(int)Math.min(state.hardVm,Integer.MAX_VALUE)));
    }

    private Dictionary userParams(boolean includeName){
        var d=new Dictionary();
        d.put("MaxFontItem",(double)state.fontCache.upper());
        d.put("MinFontCompress",(double)state.fontCache.lower());
        if(outer.languageLevel!=LanguageLevel.COMPATIBILITY)d.put("AccurateScreens",state.halftones.accurateScreens);
        if(outer.languageLevel==LanguageLevel.LEVEL_3)d.put("IdiomRecognition",state.idiomRecognition);
        d.put("MaxOpStack",(double)state.stack.limit());
        d.put("MaxDictStack",(double)state.maxDictStack);
        d.put("MaxExecStack",(double)state.maxExecStack);
        d.put("MaxLocalVM",(double)state.maxLocalVm);
        d.put("MaxGlobalVM",(double)state.maxGlobalVm);
        d.put("VMThreshold",(double)state.vmThreshold);
        d.put("VMReclaim",(double)state.vmReclaim);
        if(includeName)d.put("JobName",jobName());
        d.put("MaxUPathItem",(double)state.userPaths.userPathItem);
        d.put("MaxPatternItem",0d);
        return d;
    }
    private Dictionary systemParams(){
        var d=new Dictionary();
        d.put("MaxPatternCache",0d);
        d.put("MaxFontCache",(double)state.fontCache.size());
        d.put("CurFontCache",(double)state.glyphBudget.bytes);
        d.put("MaxLocalVM",(double)state.maxLocalVm);
        d.put("MaxGlobalVM",(double)state.maxGlobalVm);
        d.put("LanguageLevel",(double)outer.languageLevel().number());
        d.put("PrinterName",text(outer.printer.name));
        d.put("PageCount",(double)(state.job.priorPages+state.graphics.emittedPages()));
        d.put("MaxUPathCache",(double)state.userPaths.userPathMax);
        d.put("CurUPathCache",(double)state.userPaths.userPathBytes);
        return d;
    }
    private void setUserParameters(Dictionary d){
        int low=state.fontCache.lower(),high=state.fontCache.upper();
        boolean idioms=state.idiomRecognition;
        boolean accurate=state.halftones.accurateScreens;
        int op=state.stack.limit(),dict=state.maxDictStack,exec=state.maxExecStack,threshold=state.vmThreshold,reclaim=state.vmReclaim;
        long local=state.maxLocalVm,shared=state.maxGlobalVm;String name=state.jobName;int pathItem=state.userPaths.userPathItem;
        for(var entry:d.entrySet()){
            state.tick();var value=entry.getValue();
            String key=encodedName(entry.getKey());
            try{switch(key){
                case "MaxFontItem"->high=bounded(value,0,outer.limit);
                case "MinFontCompress"->low=bounded(value,0,outer.limit);
                case "AccurateScreens"->{if(outer.languageLevel!=LanguageLevel.COMPATIBILITY)accurate=bool(value);}
                case "IdiomRecognition"->{if(outer.languageLevel==LanguageLevel.LEVEL_3)idioms=bool(value);}
                case "MaxOpStack"->op=bounded(value,Math.max(1,state.stack.size()),outer.limit);
                case "MaxDictStack"->dict=bounded(value,state.dictionaries.size(),128);
                case "MaxExecStack"->exec=bounded(value,Math.max(1,state.executionFrames.size()+1),ExecutionStack.HARD_DEPTH);
                case "MaxLocalVM"->local=memoryLimit(value,state.allocatedUnits);
                case "MaxGlobalVM"->shared=memoryLimit(value,state.globalUnits);
                case "VMThreshold"->threshold=state.vmOperators.threshold(value);
                case "VMReclaim"->reclaim=state.parameterInt(value,-2,0);
                case "JobName"->name=readJobName(value);
                case "MaxPatternItem"->bounded(value,0,0);
                case "MaxUPathItem"->pathItem=state.userPaths.itemLimit(value);
                default->{ /* Unsupported user parameters are ignored (PLRM §8.2). */ }
            }}catch(IllegalArgumentException ex){throw new ParameterError(key,ex);}
        }
        state.fontCache.thresholds(state,low,high);
        state.idiomRecognition=idioms;
        state.halftones.accurateScreens=accurate;
        state.stack.limit(op);
        state.maxDictStack=dict;
        state.maxExecStack=exec;
        state.maxLocalVm=local;
        state.maxGlobalVm=shared;
        state.vmThreshold=threshold;
        state.vmReclaim=reclaim;
        state.jobName=name;
        state.userPaths.userPathItem=pathItem;
    }
    private String deviceName(){
        String name=state.textOperand(state.pop());
        return switch(name){
            case "%stdin%","%stdout%","%stderr%" -> name.substring(0,name.length()-1);
            default -> name;
        };
    }

    // Replays use the same job instant and configured UTC offset.
    private Dictionary calendar(){
        var time=LocalDateTime.ofEpochSecond(Math.floorDiv(state.job.millis,1000L)+60L*outer.printer.offset,0,ZoneOffset.UTC);
        var d=new Dictionary();
        d.put("Type",new Name("Special"));
        d.put("Running",true);
        // Calendar numbers Sunday as zero, in the printer's local date.
        d.put("Weekday",(double)(time.getDayOfWeek().getValue()%7));
        d.put("UTCOffsetMinutes",(double)outer.printer.offset);
        d.put("Year",(double)time.getYear());
        d.put("Month",(double)time.getMonthValue());
        d.put("Day",(double)time.getDayOfMonth());
        d.put("Hour",(double)time.getHour());
        d.put("Minute",(double)time.getMinute());
        d.put("Second",(double)time.getSecond());
        return d;
    }

    private PsString text(String value){
        var result=state.allocated(new PsString(value.length()));
        for(int i=0;i<value.length();i++)result.set(i,value.charAt(i));
        return result;
    }

    private Dictionary diagnostics(){
        var d=new Dictionary();
        d.put("BuildVersion",text(BuildIdentity.VERSION));
        d.put("GitCommit",text(BuildIdentity.COMMIT));
        d.put("Runtime",text(outer.printer.runtime.name()));
        d.put("Profile",text(outer.languageLevel.name()));
        d.put("JobCount",(double)state.job.number);
        d.put("JobPages",(double)state.graphics.emittedPages());
        d.put("PrinterName",text(outer.printer.name));
        d.put("SerialNumber",(double)outer.printer.serial);
        d.put("MaxSteps",(double)outer.limit);
        d.put("RemainingSteps",(double)state.remaining);
        d.put("MaxSourceChars",(double)outer.maxSourceChars);
        d.put("MaxImageSamples",(double)outer.maxImageSamples);
        d.put("MaxImagePixels",(double)outer.maxImagePixels);
        d.put("FontSubstitutions",text(state.fontManager.aliases()));
        if(profileSize<0){
            byte[] profile=outer.cmykTransform==null?null:outer.cmykTransform.profile();
            profileSize=profile==null?0:profile.length;
        }
        d.put("CMYKProfile",profileSize>0);
        d.put("CMYKProfileBytes",(double)profileSize);
        d.put("OutputCapabilities",state.pages.outputDevice());
        return d;
    }

    private Dictionary deviceParams(String device){
        if(device.equals("%JavaPostScript%"))return diagnostics();
        if(device.equals("%Calendar%"))return calendar();
        boolean ram=device.equals("%ram%");
        boolean input=device.equals("%stdin");
        if(!ram&&!input&&!device.equals("%stdout")&&!device.equals("%stderr"))throw error("undefined");
        var d=new Dictionary();
        d.put("Type",new Name(ram?"FileSystem":"Special"));
        d.put("Mounted",!ram||state.ramMounted);
        d.put("HasNames",ram);
        d.put("Searchable",ram);
        var files=outer.fileSystem;
        d.put("Writeable",files!=null&&!input&&(ram
                ?state.ramMounted&&files.writableRam():files.writable(device)));
        d.put("FileSystem",ram);
        return d;
    }

    private Dictionary operand(){
        if(!(state.pop() instanceof Dictionary d))throw error("typecheck");
        state.readable(d);
        return d;
    }

    private void setSystemParameters(Dictionary d){
        int font=state.fontCache.size(),path=state.userPaths.userPathMax;
        for(var entry:d.entrySet()){
            state.tick();
            String key=encodedName(entry.getKey());
            try{
                switch(key){
                    case "MaxFontCache"->font=bounded(entry.getValue(),0,outer.limit);
                    case "MaxUPathCache"->path=bounded(entry.getValue(),0,outer.limit);
                    case "PrinterName","PageCount","Password","SystemParamsPassword","StartJobPassword","LanguageLevel",
                         "MaxLocalVM","MaxGlobalVM","CurFontCache","CurUPathCache","MaxPatternCache"->
                        throw error("invalidaccess: privileged system parameter");
                    default->{ /* Unsupported system parameters are ignored. */ }
                }
            }catch(IllegalArgumentException ex){throw new ParameterError(key,ex);}
        }
        state.resizeFontCache(font);
        state.userPaths.userPathMax=path;
        state.userPaths.trimPathCache(0);
    }

    private void setDeviceParameters(String device,Dictionary d){
        var current=deviceParams(device);
        boolean mounted=state.ramMounted;
        for(var entry:d.entrySet()){
            state.tick();
            String key=encodedName(entry.getKey());
            try{
                if(device.equals("%ram%")&&key.equals("Mounted"))mounted=bool(entry.getValue());
                else if(current.containsKey(key)||key.equals("Password"))throw error("invalidaccess: device parameter");
                else throw error("undefined");
            }catch(IllegalArgumentException ex){throw new ParameterError(key,ex);}
        }
        state.ramMounted=mounted;
    }

    void execute(Opcode opcode){
        switch(opcode){
            case PRODUCT,VERSION,REVISION,LANGUAGELEVEL -> state.push(state.system.get(opcode.text));
            case STATUSDICT -> state.push(status);
            case SERIALNUMBER -> state.push((double)outer.printer.serial);
            case REALTIME,USERTIME -> {
                long origin=opcode==Opcode.REALTIME?CLOCK_ORIGIN:started;
                state.push((double)milliseconds(System.nanoTime()-origin));
            }
            case CURRENTUSERPARAMS -> state.push(state.allocated(userParams(true)));
            case CURRENTSYSTEMPARAMS -> state.push(state.allocated(systemParams()));
            case CURRENTDEVPARAMS -> state.push(state.allocated(deviceParams(deviceName())));
            case GETUSERPARAM,GETSYSTEMPARAM -> {
                String key=state.dictionaryKey(state.pop());
                var d=opcode==Opcode.GETUSERPARAM?userParams(key.equals("JobName")):systemParams();
                if(!d.containsKey(key))throw error("undefined");
                state.push(d.get(key));
            }
            case SETUSERPARAMS -> setUserParameters(operand());
            case SETSYSTEMPARAMS -> setSystemParameters(operand());
            case SETDEVPARAMS -> {
                var d=operand();
                setDeviceParameters(deviceName(),d);
            }
            default -> throw new AssertionError(opcode);
        }
    }
}
