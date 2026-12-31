package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.State;
import java.util.*;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.Interpreter.*;
import io.github.carstenartur.postscript.Interpreter.Dictionary;

/** Job-local files, filters and stream operators (PLRM §§3.8, 3.13 and 8.2). */
final class StreamOperators {
    private final State state;
    private final Interpreter outer;

    StreamOperators(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
    }

    private final List<DecodeFilter> filters=new ArrayList<>();
    private final List<EncodeFilter> encoders=new ArrayList<>();
    private final Map<DecodeFilter,Lexer.Cursor> filterCursors=new IdentityHashMap<>();
    private final List<VirtualFile> virtualFiles=new ArrayList<>();
    private VirtualFile standardOutput;
    private final Set<Lexer.Cursor> runInputs=Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean reclaimingFilter;
    void discard(Object value){
        if(value instanceof VirtualFile reusable)reusable.close();
        if(value instanceof DecodeFilter decoder){
            filterCursors.remove(decoder);
            decoder.close();
        }
        if(value instanceof EncodeFilter encoder){
            reclaimingFilter=true;
            try{encoder.close();}
            catch(IllegalArgumentException ex){
                // PLRM §3.13.2 ignores target errors during implicit reclamation.
                String message=ex.getMessage();
                if(message==null||!message.startsWith("ioerror")&&!message.startsWith("invalidaccess"))throw ex;
            }finally{reclaimingFilter=false;}
        }
    }
    void validateRestore(long epoch){
        state.lifetime.validate(epoch,fileOwners.values(),state::tick);
        for(var decoder:filters)
            if(decoder.isActive()&&state.lifetime.newerThan(epoch,decoder))throw error("invalidrestore");
        for(var encoder:encoders)
            if(encoder.isActive()&&state.lifetime.newerThan(epoch,encoder))throw error("invalidrestore");
    }
    boolean buffered(DecodeFilter filter){return filterCursors.containsKey(filter);}
    void closeFilters(){
        for(var encoder:encoders)encoder.abort();
        for(var filter:filters)filter.close();
        for(var file:virtualFiles)file.abort();
    }
    private void chargeSnapshot(int bytes){
        if(bytes>state.remaining)throw error("limitcheck: virtual file snapshot");
        state.remaining-=bytes;
    }
    private void fileSlot(){
        if(virtualFiles.size()>=128)virtualFiles.removeIf(f->!f.isOpen());
        if(virtualFiles.size()>=128)throw error("limitcheck: open files");
    }
    private static boolean unnamedDevice(String name){
        if(!name.startsWith("%"))return false;
        int separator=name.indexOf('%',1);
        return separator<0||separator==name.length()-1;
    }
    private VirtualFile jobFile(String name,String mode){
        if(unnamedDevice(name)&&name.length()>1&&name.endsWith("%"))name=name.substring(0,name.length()-1);
        switch(name){
            case "%stdin","%lineedit","%statementedit" -> {
                if(!mode.equals("r"))throw error("invalidfileaccess");
            }
            case "%stdout","%stderr" -> {
                if(!mode.equals("w"))throw error("invalidfileaccess");
                if(name.equals("%stdout"))return stdout();
            }
            default -> { /* named files use the host policy */ }
        }
        return openFile(name,mode);
    }
    VirtualFile openFile(String name,String mode){
        if(outer.fileSystem==null||!state.ramMounted&&!name.startsWith("%"))throw error("invalidfileaccess");
        fileSlot();
        var file=new VirtualFile(outer.fileSystem,name,mode,outer.limit,outer.maxSourceChars,
                outer.languageLevel!=LanguageLevel.COMPATIBILITY,this::chargeSnapshot);
        virtualFiles.add(file);
        if(state.globalAllocation)state.globalObjects.add(file);else if(state.undoLog.active())state.lifetime.allocated(file);
        return file;
    }
    boolean echo,executiveActive;
    void executive(int depth){
        if(executiveActive)throw error("invalidaccess: recursive executive");
        var file=openFile("%stdin","r");
        var previous=state.input;
        executiveActive=true;
        try{
            var cursor=new Lexer.Cursor(()->{
                int b=file.read();
                if(b>=0&&echo){state.tick();stdout().write(b);}
                return b;
            },outer.limit,outer.maxSourceChars);
            state.input=cursor;
            state.executeValue(state.lookup("prompt"),depth+1);
            outer.executeCursor(state,cursor,depth+1);
        }finally{resumeInput(previous);executiveActive=false;file.close();}
    }
    void finishIo(){if(standardOutput!=null)standardOutput.close();}
    VirtualFile stdout(){
        if(standardOutput==null||!standardOutput.isOpen())standardOutput=openFile("%stdout","a");
        return standardOutput;
    }
    int peekFile(Object value){
        Object file=FileView.forReading(value);
        if(file instanceof EncodeFilter)throw error("invalidaccess");
        if(file instanceof VirtualFile v)return v.peek();
        if(file instanceof DecodeFilter f){var cursor=filterCursors.get(f);return cursor==null?f.peekByte():cursor.peekByte();}
        if(file instanceof Lexer.Cursor c)return closedInputs.contains(c)?-1:c.peekByte();
        throw error("typecheck");
    }
    int availableFile(Object value){
        Object file=FileView.forReading(value);
        if(file instanceof EncodeFilter)throw error("invalidaccess");
        if(file instanceof VirtualFile v)return v.available();
        if(file instanceof DecodeFilter)return -1;
        if(file instanceof Lexer.Cursor c)return closedInputs.contains(c)?-1:c.bytesAvailable();
        throw error("typecheck");
    }
    final Map<Lexer.Cursor,Object> fileOwners=new IdentityHashMap<>();
    private final Set<Lexer.Cursor> closedInputs=Collections.newSetFromMap(new IdentityHashMap<>());
    private Lexer.Cursor invalidInput;
    boolean isFile(Object file){
        return file instanceof FileView||file instanceof OutputFile||file instanceof DecodeFilter||file instanceof Lexer.Cursor;
    }
    Object currentFile(){
        if(state.input!=null)return fileOwners.getOrDefault(state.input,state.input);
        if(invalidInput==null){
            invalidInput=new Lexer.Cursor("",outer.limit,outer.maxSourceChars);
            closedInputs.add(invalidInput);
        }
        return invalidInput;
    }
    void resumeInput(Lexer.Cursor previous){
        state.input=previous!=null&&closedInputs.contains(previous)?null:previous;
    }
    Object fileView(Object value,FileView.Access access,boolean executable){
        if(access.ordinal()<FileView.accessOf(value).ordinal())throw error("invalidaccess");
        Object source=FileView.stream(value);
        // PLRM §3.8.2. An output-only stream cannot supply program bytes either.
        if((access==FileView.Access.READ_ONLY||access==FileView.Access.EXECUTE_ONLY)
                &&!FileView.readable(source))throw error("invalidaccess");
        if(access==FileView.Access.NORMAL&&!executable)return source;
        return state.lifetime.view(new FileView(source,access,executable),source);
    }
    void executeFile(FileView reference,int depth){
        if(depth>=state.maxExecStack)throw error("execution nesting limit");
        Object source=reference.source();
        if(reference.access()==FileView.Access.NONE)throw error("invalidaccess");
        Lexer.Cursor cursor;
        if(source instanceof VirtualFile v){
            if(!v.isOpen())return;
            cursor=v.cursor();
        }else if(source instanceof DecodeFilter f){
            cursor=filterCursors.computeIfAbsent(f,k->new Lexer.Cursor(k::readByte,outer.limit,outer.maxSourceChars));
        }else if(source instanceof Lexer.Cursor c&&closedInputs.contains(c))return;
        else throw error("invalidaccess");
        var previous=state.input;
        if(previous==cursor||runInputs.contains(cursor))throw error("invalidaccess");
        runInputs.add(cursor);
        fileOwners.put(cursor,fileView(reference,reference.access(),false));
        state.input=cursor;
        try{
            state.runSource(cursor,depth+1);
            if(source instanceof VirtualFile v&&cursor.peekByte()<0)v.endOfInput();
        }finally{
            fileOwners.remove(cursor);
            runInputs.remove(cursor);
            closedInputs.remove(cursor);
            resumeInput(previous);
            if(source instanceof DecodeFilter f&&!f.isOpen())filterCursors.remove(f);
        }
    }
    int readFile(Object value){
        Object file=FileView.forReading(value);
        if(file instanceof VirtualFile virtual)return virtual.read();
        if(file instanceof DecodeFilter filter){
            var cursor=filterCursors.isEmpty()?null:filterCursors.get(filter);
            return cursor==null?filter.readByte():cursor.readByte();
        }
        if(file instanceof Lexer.Cursor cursor)return closedInputs.contains(cursor)?-1:cursor.readByte();
        throw error("typecheck");
    }
    private Object filterCallback(Procedure callback){
        if(state.noAccessObjects.contains(callback))throw error("invalidaccess");
        state.runProcedure(callback,state.executionFrames.size()+1);
        Object result=state.pop();
        if(!(result instanceof PsString||result instanceof String))throw error("typecheck");
        return result;
    }
    // Pull a new readable buffer only when the previous one is exhausted.
    // An empty buffer is permanent EOF, even if another read is attempted.
    private final class ProcedureSource implements java.util.function.IntSupplier {
        private final Procedure callback;
        private java.util.function.IntSupplier bytes;
        private boolean active,ended;
        ProcedureSource(Procedure callback){
            if(state.noAccessObjects.contains(callback))throw error("invalidaccess");
            this.callback=callback;
        }
        @Override public int getAsInt(){
            if(active)throw error("invalidaccess");
            if(ended)return -1;
            if(bytes!=null){
                int value=bytes.getAsInt();
                if(value>=0)return value;
            }
            active=true;
            try{
                bytes=filterSource(filterCallback(callback));
                int value=bytes.getAsInt();
                ended=value<0;
                return value;
            }finally{active=false;}
        }
    }
    java.util.function.IntSupplier filterSource(Object source){
        if(source instanceof Procedure proc)return new ProcedureSource(proc);
        state.readable(source);
        if(isFile(source))FileView.forReading(source);
        if(source instanceof DecodeFilter upstream)return ()->{
            var cursor=filterCursors.isEmpty()?null:filterCursors.get(upstream);
            return cursor==null?upstream.readByte():cursor.readByte();
        };
        if(isFile(source))return ()->readFile(source);
        if(source instanceof String||source instanceof PsString){
            int[] offset={0};
            if(source instanceof String str)return ()->offset[0]<str.length()?str.charAt(offset[0]++)&255:-1;
            PsString str=(PsString)source;return ()->offset[0]<str.length()?str.get(offset[0]++):-1;
        }
        throw error("typecheck");
    }
    // PLRM §8.2, filter. Use the VM of the retained operands even if the
    // caller changed allocation mode between creating them and the filter.
    private void trackFilter(Object file,Object endpoint,Object retained){
        if(state.globalObject(endpoint)&&(retained==null||state.globalObject(retained)))state.globalObjects.add(file);
        else if(state.undoLog.active())state.lifetime.allocated(file);
    }
    private void registerFilter(DecodeFilter filter,Object source,boolean closeSource,Object retained){
        filters.add(filter);
        trackFilter(filter,source,retained);
        if(closeSource){
            source=FileView.stream(source);
            if(source instanceof VirtualFile file){
                if(!file.isInput())throw error("invalidaccess");
                filter.closeSourceWithFilter(file::close);
            }else if(source instanceof DecodeFilter upstream){
                filter.closeSourceWithFilter(()->{filterCursors.remove(upstream);upstream.close();});
            }else if(source instanceof Lexer.Cursor)throw error("invalidaccess: currentfile");
        }
        state.push(filter);
    }
    private int openFilters(int requested){
        // Image producers often open a fresh filter chain for each scanline.
        // Keep the simultaneous limit while reclaiming exhausted decoders.
        if(filters.size()+encoders.size()+requested>128){
            filters.removeIf(filter->!filter.isOpen());
            encoders.removeIf(filter->!filter.isOpen());
        }
        return filters.size()+encoders.size();
    }
    private FaxCodec.Options faxOptions(Dictionary params,boolean decode){
        if(params==null)params=new Dictionary();
        int width=state.parameterInt(params.getOrDefault("Columns",1728d),1,65535);
        int maxPixels=Math.min(outer.maxImagePixels,outer.maxImageSamples);
        if(width>maxPixels)throw error("limitcheck: fax width");
        // Uncompressed grants permission to use an optional coding mode.
        bool(params.getOrDefault("Uncompressed",false));
        return new FaxCodec.Options(width,integer(params.getOrDefault("K",0d)),
                bool(params.getOrDefault("BlackIs1",false)),bool(params.getOrDefault("EndOfLine",false)),
                bool(params.getOrDefault("EncodedByteAlign",false)),bool(params.getOrDefault("EndOfBlock",true)),
                decode?state.parameterInt(params.getOrDefault("Rows",0d),0,Integer.MAX_VALUE):0,
                decode?state.parameterInt(params.getOrDefault("DamagedRowsBeforeError",0d),0,Integer.MAX_VALUE):0,
                maxPixels/width);
    }
    private void chargeFaxRow(int width){
        if(state.remaining<width)throw error("limitcheck: fax");
        state.remaining-=width;
    }
    private EncodeFilter.Factory faxEncoder(Dictionary params){
        var options=faxOptions(params,false);
        return output->new FaxCodec.Writer(options,output,this::chargeFaxRow);
    }
    private void faxFilter(Dictionary params,Object source,boolean closeSource){
        if(!(outer.dctDecoder instanceof FaxDecoder fax))throw error("unsupported: fax decoder required");
        if(openFilters(1)>=128)throw error("limitcheck: open filters");
        var options=faxOptions(params,true);
        int width=options.width(),rows=options.rows();
        var input=filterSource(source);
        // Preserve the host strip provider for the established, bounded Group 4 form.
        if(options.k()>=0||rows==0||rows>65535||
                !(source instanceof DecodeFilter||source instanceof PsString||source instanceof String)||
                !Set.of("Columns","Rows","K","BlackIs1","CloseSource").containsAll(params.keySet())){
            var bytes=new FaxCodec.Reader(options,()->{state.tick();return input.getAsInt();},this::chargeFaxRow,outer.maxSourceChars);
            registerFilter(new DecodeFilter(bytes,state::tick,0,""),source,closeSource,null);
            return;
        }
        long pixels=(long)width*rows;
        if(pixels>outer.maxImagePixels||pixels>outer.maxImageSamples||pixels>state.remaining)throw error("limitcheck: fax");
        state.remaining-=(int)pixels;
        boolean black=options.blackIsOne();
        // Input starts after the image operator, potentially several tokens later.
        int expected=((width+7)/8)*rows;
        var bytes=new java.util.function.IntSupplier(){
            private java.io.ByteArrayInputStream buffer;
            @Override public int getAsInt(){
                if(buffer==null){
                    var compressed=new java.io.ByteArrayOutputStream();
                    for(int b;(b=input.getAsInt())>=0;){
                        state.tick();
                        if(compressed.size()>=outer.maxSourceChars)throw error("limitcheck: fax input");
                        compressed.write(b);
                    }
                    var packed=fax.group4(compressed.toByteArray(),width,rows,black);
                    if(packed.length!=expected)throw error("ioerror: fax length");
                    buffer=new java.io.ByteArrayInputStream(packed);
                }
                return buffer.read();
            }
        };
        registerFilter(new DecodeFilter(bytes,state::tick,expected,""),source,closeSource,null);
    }
    private OutputFile outputFile(Object item){
        if(!isFile(item))throw error("typecheck");
        if(!FileView.writable(item)||!(FileView.stream(item) instanceof OutputFile out)||!out.isOpen())
            throw error("invalidaccess");
        return out;
    }
    // PLRM §3.13.1. A procedure supplies the first and all subsequent output
    // buffers. Its final return value must be a string but need not be writable.
    private final class BufferTarget implements OutputFile {
        private final Procedure callback;
        private PsString buffer;
        private int used;
        BufferTarget(Object target){
            if(target instanceof PsString str){
                state.writable(str);
                buffer=str;
                callback=null;
            }else if(target instanceof Procedure proc){
                if(state.noAccessObjects.contains(proc))throw error("invalidaccess");
                callback=proc;
            }else throw error("typecheck");
        }
        @Override public boolean isOpen(){return true;}
        private void deliver(boolean more){
            state.push(buffer==null?state.allocated(new PsString(0)):state.prefix(buffer,used));
            state.push(more);
            Object result=filterCallback(callback);
            if(more){
                if(!(result instanceof PsString next))throw error("invalidaccess");
                state.writable(next);
                if(next.length()==0)throw error("ioerror: empty filter buffer");
                buffer=next;
                used=0;
            }
        }
        @Override public void prepareWrite(){if(buffer==null&&!reclaimingFilter)deliver(true);}
        @Override public void write(int value){
            if(callback!=null&&reclaimingFilter)return;
            prepareWrite();
            if(used==buffer.length()){
                if(callback==null)throw error("ioerror: full filter target");
                deliver(true);
            }
            state.writable(buffer);
            state.clearNativeFonts();
            buffer.set(used++,value);
        }
        @Override public void flush(){if(callback!=null&&used>0)deliver(true);}
        @Override public void close(){if(callback!=null&&!reclaimingFilter)deliver(false);}
    }
    private double[] dctValues(Object sequence,int min,int max,boolean integers){
        state.readable(sequence);
        int length;
        if(sequence instanceof List<?> list)length=list.size();
        else if(sequence instanceof PsString bytes)length=bytes.length();
        else if(sequence instanceof String text)length=text.length();
        else throw error("typecheck");
        if(length<min||length>max)throw error("rangecheck: DCT table length");
        double[] values=new double[length];
        for(int i=0;i<length;i++){
            state.tick();
            if(sequence instanceof List<?> list)
                values[i]=integers?integer(list.get(i)):number(list.get(i));
            else if(sequence instanceof PsString bytes)values[i]=bytes.get(i);
            else values[i]=((String)sequence).charAt(i);
        }
        return values;
    }
    private int[] dctSampling(Dictionary params,String key,int colors){
        int[] factors=new int[colors];
        if(!params.containsKey(key)){
            Arrays.fill(factors,1);
            return factors;
        }
        double[] values=dctValues(params.get(key),colors,colors,true);
        for(int i=0;i<colors;i++){
            if(values[i]<1||values[i]>4)throw error("rangecheck: "+key);
            factors[i]=(int)values[i];
        }
        return factors;
    }
    private int[][] dctQuantization(Dictionary params,int colors){
        double factor=number(params.getOrDefault("QFactor",1d));
        if(factor<0||factor>1_000_000)throw error("rangecheck: QFactor");
        if(!params.containsKey("QuantTables")){
            var table=new int[64];
            Arrays.fill(table,Math.clamp(Math.round(8*factor),1,255));
            return new int[][]{table};
        }
        if(!(params.get("QuantTables") instanceof List<?> tables))throw error("typecheck");
        state.readable(tables);
        if(tables.size()!=colors)throw error("rangecheck: QuantTables");
        int[][] result=new int[colors][64];
        for(int c=0;c<colors;c++){
            double[] values=dctValues(tables.get(c),64,64,false);
            for(int i=0;i<64;i++)result[c][i]=Math.clamp(Math.round(values[i]*factor),1,255);
        }
        return result;
    }
    private int[][] dctHuffman(Dictionary params,int colors){
        if(!params.containsKey("HuffTables"))return new int[0][];
        if(!(params.get("HuffTables") instanceof List<?> tables))throw error("typecheck");
        state.readable(tables);
        if(tables.size()<colors*2)throw error("rangecheck: HuffTables");
        int[][] result=new int[2*colors][];
        for(int c=0;c<result.length;c++){
            double[] values=dctValues(tables.get(c),17,272,false);
            result[c]=new int[values.length];
            for(int i=0;i<values.length;i++){
                if(!PsNumbers.integral(values[i])||values[i]<0||values[i]>255)
                    throw error("rangecheck: HuffTables");
                result[c][i]=(int)values[i];
            }
        }
        return result;
    }
    private EncodeFilter.Factory dctEncoder(Dictionary params){
        if(params==null)throw error("typecheck: DCTEncode dictionary");
        int width=state.parameterInt(params.get("Columns"),1,65535);
        int height=state.parameterInt(params.get("Rows"),1,65535);
        int colors=state.parameterInt(params.get("Colors"),1,4);
        int transform=state.parameterInt(params.getOrDefault("ColorTransform",colors==3?1d:0d),0,1);
        long pixels=(long)width*height;
        if(pixels>outer.maxImagePixels||pixels*colors>outer.maxImageSamples)throw error("limitcheck: DCT image");
        int[] h=dctSampling(params,"HSamples",colors),v=dctSampling(params,"VSamples",colors);
        int units=0;
        for(int c=0;c<colors;c++)units+=h[c]*v[c];
        if(units>10)throw error("rangecheck: DCT sampling");
        if(colors==1)h[0]=v[0]=1;
        var quant=dctQuantization(params,colors);
        var codes=dctHuffman(params,colors);
        int band=DctEncoder.bandSize(width,height,v);
        if(band>state.remaining)throw error("limitcheck: DCT band");
        state.remaining-=band;
        return output->new DctEncoder(output,state::tick,width,height,transform,h,v,quant,codes);
    }
    private void checkPredictor(int predictor,int bits){
        if(outer.languageLevel==LanguageLevel.LEVEL_2&&predictor>=10)
            throw error("rangecheck: PNG prediction requires Level 3");
        if(outer.languageLevel!=LanguageLevel.COMPATIBILITY&&predictor>1&&bits>8)
            throw error("rangecheck: predictor component size");
    }
    private EncodeFilter.Factory compressionEncoder(String name,Dictionary parameters){
        Dictionary params=parameters==null?new Dictionary():parameters;
        boolean lzw=name.equals("LZWEncode");
        if(lzw&&(integer(params.getOrDefault("UnitLength",8d))!=8||bool(params.getOrDefault("LowBitFirst",false))))
            throw error("rangecheck: LZWEncode requires eight-bit units and high bits first");
        int early=lzw?state.parameterInt(params.getOrDefault("EarlyChange",1d),0,1):1;
        int effort=lzw?-1:state.parameterInt(params.getOrDefault("Effort",-1d),-1,9);
        int predictor=integer(params.getOrDefault("Predictor",1d));
        int colors=integer(params.getOrDefault("Colors",1d));
        int bits=state.parameterInt(params.getOrDefault("BitsPerComponent",8d),1,8);
        int columns=integer(params.getOrDefault("Columns",1d));
        checkPredictor(predictor,bits);
        var options=new DecodeFilter.Options(early,predictor,colors,bits,columns,-1);
        if(predictor!=1){
            long samples=(long)colors*columns;
            if(samples>outer.maxImageSamples||samples*bits>Integer.MAX_VALUE)throw error("limitcheck: predictor row");
            long storage=((samples*bits+7)/8)*(predictor==2?1:2);
            if(storage>state.remaining)throw error("limitcheck: predictor buffers");
            state.remaining-=(int)storage;
        }
        return output->CompressionEncoder.create(output,state::tick,lzw,effort,options);
    }
    private void encodingFilter(String name,Object operand){
        if(openFilters(1)>=128)throw error("limitcheck: open filters");
        int recordSize=0;
        if(name.equals("RunLengthEncode")){
            recordSize=state.parameterInt(operand,0,Integer.MAX_VALUE);
            operand=state.pop();
        }
        boolean closeTarget=false;
        Dictionary parameters=null;
        if(operand instanceof Dictionary params){
            parameters=params;
            state.readable(params);
            closeTarget=bool(params.getOrDefault("CloseTarget",false));
            operand=state.pop();
        }
        OutputFile target;
        if(isFile(operand))target=outputFile(operand);
        else{
            target=new BufferTarget(operand);
            closeTarget=true;
        }
        EncodeFilter.Factory factory=switch(name){
            case "LZWEncode","FlateEncode" -> compressionEncoder(name,parameters);
            case "CCITTFaxEncode" -> faxEncoder(parameters);
            case "DCTEncode" -> dctEncoder(parameters);
            default -> null;
        };
        var filter=new EncodeFilter(name,recordSize,target,closeTarget,state::tick,factory);
        encoders.add(filter);
        trackFilter(filter,operand,name.equals("DCTEncode")?parameters:null);
        state.push(filter);
    }
    private void closeFile(Object reference){
        Object file=FileView.stream(reference);
        if(file instanceof OutputFile out)out.close();
        else if(file instanceof DecodeFilter filter){filter.close();filterCursors.remove(filter);}
        else if(file instanceof Lexer.Cursor c)closedInputs.add(c);
        else throw error("typecheck");
        // A nested string or another file may close an enclosing input.
        // Let the string finish but never resume the closed file.
        for(var cursor:runInputs)
            if(file==FileView.stream(fileOwners.get(cursor)))closedInputs.add(cursor);
        if(state.input!=null&&closedInputs.contains(state.input))state.input=null;
    }

    // PLRM §3.13, Table 3.24. AsyncRead permits eager buffering in either
    // mode. Intent is a storage hint and does not change the decoded bytes.
    private void reusableStream(Object operand,boolean closeSource){
        Dictionary params=operand instanceof Dictionary d?d:null;
        Object original=params==null?operand:state.pop();
        Object source=original;
        var stages=new ArrayList<DecodeFilter>();
        try{
            if(params!=null){
                bool(params.getOrDefault("AsyncRead",false));
                integer(params.getOrDefault("Intent",0d));
                Object spec=params.get("Filter"),options=params.get("DecodeParms");
                List<?> chain=spec==null?List.of():spec instanceof List<?> list?list:List.of(spec);
                state.readable(chain);
                if(options!=null&&(spec instanceof List<?>)!=(options instanceof List<?>))throw error("typecheck");
                List<?> args=options instanceof List<?> list?list:options==null?null:List.of(options);
                if(args!=null){
                    state.readable(args);
                    if(args.size()!=chain.size())throw error("rangecheck");
                }
                if(chain.size()>128-openFilters(chain.size()))throw error("limitcheck");
                for(int j=0;j<chain.size();j++){
                    state.tick();
                    if(!(chain.get(j) instanceof Name stage))throw error("typecheck");
                    if(stage.text().equals("ReusableStreamDecode")||EncodeFilter.supports(stage.text()))
                        throw error("rangecheck: invalid reusable filter");
                    Object arg=args==null?null:args.get(j);
                    if(arg instanceof NullValue&&options instanceof List<?>)arg=null;
                    boolean subfile=stage.text().equals("SubFileDecode");
                    if(arg instanceof Dictionary dict){
                        state.readable(dict);
                        if(subfile&&(!dict.containsKey("EODCount")||!dict.containsKey("EODString")))
                            throw error("rangecheck");
                    }else if(arg!=null)throw error("typecheck");
                    else if(subfile)throw error("rangecheck");
                    if(source instanceof Dictionary)throw error("typecheck");
                    state.push(source);
                    if(arg!=null)state.push(arg);
                    state.push(stage);
                    filter(true);
                    var decoder=(DecodeFilter)state.pop();
                    stages.add(decoder);
                    source=decoder;
                }
            }
            fileSlot();
            var stream=filterSource(source);
            var buffer=new java.io.ByteArrayOutputStream();
            for(int b;(b=stream.getAsInt())>=0;){
                state.tick();
                if(buffer.size()>=outer.maxSourceChars)throw error("limitcheck: reusable stream");
                buffer.write(b);
            }
            var policy=new VirtualFileSystem(Map.of("buffer",buffer.toByteArray()),Set.of(),outer.maxSourceChars);
            var file=new VirtualFile(policy.store(),"buffer","r",outer.limit,outer.maxSourceChars,false,this::chargeSnapshot);
            if(closeSource&&isFile(original))file.closeSourceWithFile(()->closeFile(original));
            virtualFiles.add(file);
            trackFilter(file,original,null);
            state.push(file);
        }finally{
            // The snapshot is independent of every intermediate decoder.
            for(int i=stages.size()-1;i>=0;i--)stages.get(i).close();
        }
    }

    private void filter(boolean intermediate){
        if(!(state.pop() instanceof Name name))throw error("typecheck");
        Object source=state.pop();
        if(!outer.languageLevel.resource("Filter",name.text()))throw error("undefined");
        if(EncodeFilter.supports(name.text())){encodingFilter(name.text(),source);return;}
        boolean closeSource=false;
        if(source instanceof Dictionary parameters){
            state.readable(parameters);
            closeSource=!intermediate&&bool(parameters.getOrDefault("CloseSource",false));
        }
        if(name.text().equals("CCITTFaxDecode")){
            if(source instanceof Dictionary params)faxFilter(params,state.pop(),closeSource);
            else faxFilter(new Dictionary(),source,false);
            return;
        }
        if(name.text().equals("SubFileDecode")){
            int count;Object markerObject;
            if(source instanceof Dictionary params){
                state.readable(params);count=state.parameterInt(params.getOrDefault("EODCount",0d),0,outer.limit);
                markerObject=params.get("EODString");source=state.pop();
            }else{markerObject=source;count=state.parameterInt(state.pop(),0,outer.limit);source=state.pop();}
            String marker=markerObject==null?"":state.textOperand(markerObject);
            if(marker.length()>Math.min(65535,outer.limit)||openFilters(1)>=128)throw error("limitcheck: SubFileDecode");
            var f=new DecodeFilter(filterSource(source),state::tick,count,marker);registerFilter(f,source,closeSource,markerObject);return;
        }
        if(name.text().equals("ReusableStreamDecode")){
            reusableStream(source,closeSource);
            return;
        }
        int earlyChange=1,predictor=1,colors=1,bits=8,columns=1,transform=-1,unitLength=8;
        boolean lowBitFirst=false;
        Object retained=null;
        if(source instanceof Dictionary params){
            if(name.text().equals("DCTDecode"))retained=params;
            state.readable(params);boolean compression=name.text().equals("LZWDecode")||name.text().equals("FlateDecode");
            for(var entry:params.entrySet()){
                state.tick();String key=encodedName(entry.getKey());
                if(key.equals("CloseSource"))continue;
                if(name.text().equals("LZWDecode")){
                    if(key.equals("UnitLength")){unitLength=integer(entry.getValue());continue;}
                    if(key.equals("LowBitFirst")){lowBitFirst=bool(entry.getValue());continue;}
                }
                int value=integer(entry.getValue());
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
            source=state.pop();
        }
        if(openFilters(1)>=128)throw error("limitcheck");
        checkPredictor(predictor,bits);
        if(outer.languageLevel==LanguageLevel.LEVEL_2&&(unitLength!=8||lowBitFirst))
            throw error("rangecheck: Level 2 LZW packing");
        var options=new DecodeFilter.Options(earlyChange,predictor,colors,bits,columns,transform,unitLength,lowBitFirst);
        var filter=new DecodeFilter(name.text(),filterSource(source),state::tick,options,outer.dctDecoder,outer.maxSourceChars,outer.maxImageSamples,outer.maxImagePixels);
        registerFilter(filter,source,closeSource,retained);
    }
    int readDecoded(DecodeFilter filter,byte[] target,int start,int length){
        int i=0;
        while(i<length){
            // Each additional buffered byte costs a consumer and a decoder step.
            int n=filter.copyBuffered(target,start+i,Math.min(length-i,state.remaining/2));
            if(n>0){state.remaining-=2*n;i+=n;continue;}
            state.tick();
            int value=filter.readByte();
            if(value<0)break;
            target[start+i++]=(byte)value;
        }
        return i;
    }
    private void executeFontStream(Object file,int depth){
        if(state.encryptedInput!=null||depth>=state.maxExecStack-1)throw error("limitcheck");
        if(state.dictionaries.size()>=state.maxDictStack)throw error("dictstackoverflow");
        Lexer.Cursor source;
        if(file instanceof Lexer.Cursor cursor&&cursor==state.input)source=cursor;
        else if(file instanceof DecodeFilter||file instanceof VirtualFile)
            source=new Lexer.Cursor(()->readFile(file),outer.limit,outer.maxSourceChars);
        else if(file instanceof PsString bytes){
            state.readable(bytes);
            if(bytes.length()>outer.maxSourceChars)throw error("lexical limit");
            source=new Lexer.Cursor(bytes.reader(),outer.limit,outer.maxSourceChars);
        }else source=new Lexer.Cursor(state.textOperand(file),outer.limit,outer.maxSourceChars);
        var decoder=new EexecInput(source,state::tick);
        var filtered=new Lexer.Cursor(decoder::read,outer.limit,outer.maxSourceChars);
        var previous=state.input;
        var saved=new ArrayList<>(state.dictionaries);
        state.enter(state.system);
        state.encryptedInput=filtered;
        state.input=filtered;
        try{outer.executeCursor(state,filtered,depth+1);}
        finally{
            resumeInput(previous);
            state.encryptedInput=null;
            state.restoreDictionaries(saved);
        }
    }
    private Object accessibleFile(Object file){
        if(!isFile(file))throw error("typecheck");
        if(!FileView.readable(file)&&!FileView.writable(file))throw error("invalidaccess");
        return FileView.stream(file);
    }
    void execute(Opcode opcode,int depth){
        switch(opcode){
            case EEXEC -> executeFontStream(FileView.forReading(state.pop()),depth);
            case FILTER -> filter(false);
            case CLOSEFILE -> closeFile(state.pop());
            case CURRENTFILE -> state.push(currentFile());
            case READ -> {
                Object file=state.pop();if(!isFile(file)) throw error("typecheck");
                state.tick();int value=readFile(file);if(value<0) state.push(false);else {state.push((double)value);state.push(true);}
            }
            case READSTRING, READHEXSTRING -> {
                Object target=state.pop(),file=state.pop();
                if(!(target instanceof PsString s)||!isFile(file)) throw error("typecheck");
                file=FileView.forReading(file);
                state.writable(s);
                state.clearNativeFonts();
                boolean hex=opcode==Opcode.READHEXSTRING;
                if(!hex&&s.length()==0)throw error("rangecheck");
                int n=0;
                if(!hex&&file instanceof DecodeFilter filter&&!filterCursors.containsKey(filter))
                    n=readDecoded(filter,(byte[])s.storageIdentity(),s.storageOffset(),s.length());
                else if(hex&&file instanceof Lexer.Cursor cursor)n=closedInputs.contains(cursor)?0:cursor.readHexInto(s,state::tick);
                else{
                    int high=-1;
                    while(n<s.length()){
                        state.tick();
                        int value=readFile(file);
                        if(value<0)break;
                        if(hex){
                            int digit=Lexer.hexDigit(value);
                            if(digit<0)continue;
                            if(high<0){high=digit;continue;}
                            value=(high<<4)|digit;high=-1;
                        }
                        s.set(n++,value);
                    }
                }
                state.push(state.prefix(s,n));state.push(n==s.length());
            }
            case FILE -> {String mode=state.textOperand(state.pop()),name=state.textOperand(state.pop());state.push(jobFile(name,mode));}
            case RUN -> {
                var file=jobFile(state.textOperand(state.pop()),"r");
                try{state.exitBoundary(()->executeFile(new FileView(file,FileView.Access.NORMAL,true),depth));}
                finally{file.close();}
            }
            case BYTESAVAILABLE -> state.push((double)availableFile(state.pop()));
            case STATUS -> {
                Object file=FileView.stream(state.pop());
                if(file instanceof OutputFile out)state.push(out.isOpen());
                else if(file instanceof DecodeFilter f)state.push(f.isOpen());
                else if(file instanceof Lexer.Cursor c)state.push(!closedInputs.contains(c));
                else {
                    String name=state.textOperand(file);
                    if(outer.fileSystem==null||!outer.fileSystem.exists(name))state.push(false);
                    else {int size=outer.fileSystem.read(name).length;state.push((double)Math.ceilDiv(size,1024));state.push((double)size);state.push(0.0);state.push(0.0);state.push(true);}
                }
            }
            case FILEPOSITION -> {Object file=accessibleFile(state.pop());if(!(file instanceof VirtualFile v))throw error("ioerror");state.push((double)v.position());}
            case SETFILEPOSITION -> {int position=integer(state.pop());Object file=accessibleFile(state.pop());if(!(file instanceof VirtualFile v))throw error("ioerror");v.seek(position);}
            case RESETFILE -> {Object file=accessibleFile(state.pop());if(file instanceof VirtualFile v)v.reset();}
            case TOKEN -> {
                Object source=FileView.forReading(state.pop());Lexer.Cursor cursor;String string=null;
                if(source instanceof VirtualFile file&&!file.isOpen()||source instanceof Lexer.Cursor c&&closedInputs.contains(c)){
                    state.push(false);break;
                }
                if(source instanceof EncodeFilter)throw error("invalidaccess");
                if(source instanceof VirtualFile v)cursor=v.cursor();
                else if(source instanceof DecodeFilter f)cursor=filterCursors.computeIfAbsent(f,k->new Lexer.Cursor(k::readByte,outer.limit,outer.maxSourceChars));
                else if(source instanceof Lexer.Cursor c)cursor=c;
                else {
                    string=state.textOperand(source);cursor=new Lexer.Cursor(string,outer.limit,outer.maxSourceChars);
                    if(outer.languageLevel==LanguageLevel.LEVEL_1&&source instanceof PsString bytes)cursor.literalsFrom(bytes);
                }
                Object item=state.tokenObject(cursor,depth);
                if(item==null){if(source instanceof VirtualFile file)file.endOfInput();state.push(false);}
                else {if(string!=null)state.push(state.stringPart(source,cursor.position(),string.length()-cursor.position()));state.push(item);state.push(true);}
            }
            case READLINE -> {
                Object target=state.pop(),file=state.pop();if(!(target instanceof PsString s)||!isFile(file))throw error("typecheck");
                state.writable(s);state.clearNativeFonts();int n=0;boolean newline=false;
                while(true){
                    state.tick();int value=peekFile(file);if(value<0)break;
                    if(value==10||value==13){readFile(file);if(value==13&&peekFile(file)==10)readFile(file);newline=true;break;}
                    if(n==s.length())throw error("rangecheck");
                    s.set(n++,readFile(file));
                }
                state.push(state.prefix(s,n));state.push(newline);
            }
            case WRITE -> {
                int value=integer(state.pop());var v=outputFile(state.pop());
                if(value<0||value>255)throw error("rangecheck");state.tick();v.write(value);
            }
            case WRITESTRING, PRINT -> {
                String value=state.textOperand(state.pop());Object file=opcode==Opcode.PRINT?stdout():state.pop();
                var v=outputFile(file);
                for(int i=0;i<value.length();i++){state.tick();v.write(value.charAt(i)&255);}
            }
            case CURRENTOBJECTFORMAT -> state.push((double)state.objectFormat);
            case SETOBJECTFORMAT -> {int format=integer(state.pop());if(format<0||format>4)throw error("rangecheck");state.objectFormat=format;}
            case PRINTOBJECT,WRITEOBJECT -> {
                int tag=integer(state.pop());Object value=state.popReference();Object file=opcode==Opcode.PRINTOBJECT?stdout():state.pop();
                state.outputObject(outputFile(file),value,tag);
            }
            case WRITEHEXSTRING -> {
                String value=state.textOperand(state.pop());var v=outputFile(state.pop());
                String hex="0123456789abcdef";for(int i=0;i<value.length();i++){state.tick();int b=value.charAt(i)&255;v.write(hex.charAt(b>>>4));v.write(hex.charAt(b&15));}
            }
            case STACK,PSTACK -> {
                var items=state.stack.snapshot();
                for(int j=items.size()-1;j>=0;j--){state.printValue(items.get(j),opcode==Opcode.PSTACK,0);state.printText("\n");}
            }
            case PRINT_VALUE,PRINT_LITERAL -> {state.printValue(state.pop(),opcode==Opcode.PRINT_LITERAL,0);state.printText("\n");}
            case DELETEFILE -> {String name=state.textOperand(state.pop());if(outer.fileSystem==null||!state.ramMounted||unnamedDevice(name))throw error("invalidfileaccess");outer.fileSystem.delete(name);}
            case RENAMEFILE -> {String to=state.textOperand(state.pop()),from=state.textOperand(state.pop());if(outer.fileSystem==null||!state.ramMounted||unnamedDevice(from)||unnamedDevice(to))throw error("invalidfileaccess");outer.fileSystem.rename(from,to);}
            case FILENAMEFORALL -> {
                Object scratch=state.pop();var proc=state.controlProcedure();String pattern=state.textOperand(state.pop());
                if(!(scratch instanceof PsString str))throw error("typecheck");state.writable(str);
                if(outer.fileSystem==null)throw error("invalidfileaccess");
                state.looping(()->{
                    for(String name:outer.fileSystem.names()){
                        state.tick();
                        if(unnamedDevice(name)||(!state.ramMounted&&!name.startsWith("%"))||!state.resourceManager.matchResource(pattern,name))continue;
                        if(name.length()>str.length())throw error("rangecheck");
                        state.writeText(str,0,name);
                        state.push(state.prefix(str,name.length()));state.runProcedure(proc,depth+1);
                    }
                });
            }
            case FLUSHFILE -> {
                Object file=accessibleFile(state.pop());
                if(file instanceof EncodeFilter filter)filter.flush();
                else if(file instanceof VirtualFile v&&!v.isOpen())throw error("invalidaccess");
                else if(file instanceof VirtualFile v){if(v.isOutput())v.flush();else v.discardInput();}
                else if(isFile(file)){while(readFile(file)>=0)state.tick();}
                else throw error("typecheck");
            }
            case FLUSH -> {if(standardOutput!=null)standardOutput.flush();}
            default -> throw new AssertionError(opcode);
        }
    }

}
