package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.*;

/** PostScript byte, token and named file operations (PLRM §§3.8 and 8.2). */
final class FileOperators {
    private final State state;
    private final StreamOperators streams;
    private final Interpreter outer;

    FileOperators(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
        streams=state.streams;
    }

    private Object accessibleFile(Object file){
        if(!streams.isFile(file))throw error("typecheck");
        if(!FileView.readable(file)&&!FileView.writable(file))throw error("invalidaccess");
        return FileView.stream(file);
    }
    void execute(Opcode opcode,int depth){
        switch(opcode){
            case CLOSEFILE -> streams.closeFile(state.pop());
            case CURRENTFILE -> state.push(streams.currentFile());
            case READ -> {
                Object file=state.pop();if(!streams.isFile(file)) throw error("typecheck");
                state.tick();int value=streams.readFile(file);if(value<0) state.push(false);else {state.push((double)value);state.push(true);}
            }
            case READSTRING, READHEXSTRING -> {
                Object target=state.pop(),file=state.pop();
                if(!(target instanceof PsString s)||!streams.isFile(file)) throw error("typecheck");
                file=FileView.forReading(file);
                state.writable(s);
                state.clearNativeFonts();
                boolean hex=opcode==Opcode.READHEXSTRING;
                if(!hex&&s.length()==0)throw error("rangecheck");
                int n=0;
                if(!hex&&file instanceof DecodeFilter filter&&!streams.hasCursor(filter))
                    n=streams.readDecoded(filter,(byte[])s.storageIdentity(),s.storageOffset(),s.length());
                else if(hex&&file instanceof Lexer.Cursor cursor)n=streams.isClosed(cursor)?0:cursor.readHexInto(s,state::tick);
                else{
                    int high=-1;
                    while(n<s.length()){
                        state.tick();
                        int value=streams.readFile(file);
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
            case FILE -> {String mode=state.textOperand(state.pop()),name=state.textOperand(state.pop());state.push(streams.jobFile(name,mode));}
            case RUN -> {
                var file=streams.jobFile(state.textOperand(state.pop()),"r");
                try{state.exitBoundary(()->streams.executeFile(new FileView(file,FileView.Access.NORMAL,true),depth));}
                finally{file.close();}
            }
            case BYTESAVAILABLE -> state.push((double)streams.availableFile(state.pop()));
            case STATUS -> {
                Object file=FileView.stream(state.pop());
                if(file instanceof OutputFile out)state.push(out.isOpen());
                else if(file instanceof DecodeFilter f)state.push(f.isOpen());
                else if(file instanceof Lexer.Cursor c)state.push(!streams.isClosed(c));
                else {
                    String name=state.textOperand(file);
                    int size=outer.fileSystem==null||!streams.mounted(name)?-1:outer.fileSystem.length(name);
                    if(size<0)state.push(false);
                    else {state.push((double)Math.ceilDiv(size,1024));state.push((double)size);state.push(0.0);state.push(0.0);state.push(true);}
                }
            }
            case FILEPOSITION -> {Object file=accessibleFile(state.pop());if(!(file instanceof VirtualFile v))throw error("ioerror");state.push((double)v.position());}
            case SETFILEPOSITION -> {
                int position=integer(state.pop());
                Object file=accessibleFile(state.pop());
                if(position<0)throw error("rangecheck");
                if(!(file instanceof VirtualFile v))throw error("ioerror");
                v.seek(position);
            }
            case RESETFILE -> {Object file=accessibleFile(state.pop());if(file instanceof VirtualFile v)v.reset();}
            case TOKEN -> {
                Object source=FileView.forReading(state.pop());Lexer.Cursor cursor;String string=null;
                if(source instanceof VirtualFile file&&!file.isOpen()||source instanceof Lexer.Cursor c&&streams.isClosed(c)){
                    state.push(false);break;
                }
                if(source instanceof EncodeFilter)throw error("invalidaccess");
                if(source instanceof VirtualFile v)cursor=v.cursor();
                else if(source instanceof DecodeFilter f)cursor=streams.tokenCursor(f);
                else if(source instanceof Lexer.Cursor c)cursor=c;
                else {
                    string=state.textOperand(source);cursor=new Lexer.Cursor(string,outer.limit,outer.maxSourceChars);
                    if(outer.languageLevel==LanguageLevel.LEVEL_1&&source instanceof PsString bytes)cursor.literalsFrom(bytes);
                }
                Object item=state.tokenObject(cursor,depth);
                if(item==null){
                    if(source instanceof VirtualFile file)file.endOfInput();
                    state.push(false);
                }
                else {if(string!=null)state.push(state.stringPart(source,cursor.position(),string.length()-cursor.position()));state.push(item);state.push(true);}
            }
            case READLINE -> {
                Object target=state.pop(),file=state.pop();if(!(target instanceof PsString s)||!streams.isFile(file))throw error("typecheck");
                state.writable(s);state.clearNativeFonts();int n=0;boolean newline=false;
                while(true){
                    state.tick();int value=streams.peekFile(file);if(value<0)break;
                    if(value==10||value==13){streams.readFile(file);if(value==13&&streams.peekFile(file)==10)streams.readFile(file);newline=true;break;}
                    if(n==s.length())throw error("rangecheck");
                    s.set(n++,streams.readFile(file));
                }
                state.push(state.prefix(s,n));state.push(newline);
            }
            case WRITE -> {
                int value=integer(state.pop());var v=streams.outputFile(state.pop());
                state.tick();v.write(value&255);
            }
            case WRITESTRING, PRINT -> {
                String value=state.textOperand(state.pop());Object file=opcode==Opcode.PRINT?streams.stdout():state.pop();
                var v=streams.outputFile(file);
                for(int i=0;i<value.length();i++){state.tick();v.write(value.charAt(i)&255);}
            }
            case WRITEHEXSTRING -> {
                String value=state.textOperand(state.pop());var v=streams.outputFile(state.pop());
                String hex="0123456789abcdef";for(int i=0;i<value.length();i++){state.tick();int b=value.charAt(i)&255;v.write(hex.charAt(b>>>4));v.write(hex.charAt(b&15));}
            }
            case STACK,PSTACK -> {
                var items=state.stack.snapshot();
                for(int j=items.size()-1;j>=0;j--){state.printValue(items.get(j),opcode==Opcode.PSTACK,0);state.printText("\n");}
            }
            case PRINT_VALUE,PRINT_LITERAL -> {state.printValue(state.pop(),opcode==Opcode.PRINT_LITERAL,0);state.printText("\n");}
            case DELETEFILE -> {String name=state.textOperand(state.pop());if(outer.fileSystem==null||!state.ramMounted||StreamOperators.unnamedDevice(name))throw error("invalidfileaccess");outer.fileSystem.delete(name);}
            case RENAMEFILE -> {String to=state.textOperand(state.pop()),from=state.textOperand(state.pop());if(outer.fileSystem==null||!state.ramMounted||StreamOperators.unnamedDevice(from)||StreamOperators.unnamedDevice(to))throw error("invalidfileaccess");outer.fileSystem.rename(from,to);}
            case FILENAMEFORALL -> {
                Object scratch=state.pop();var proc=state.controlProcedure();String pattern=state.textOperand(state.pop());
                if(!(scratch instanceof PsString str))throw error("typecheck");state.writable(str);
                if(outer.fileSystem==null)throw error("invalidfileaccess");
                state.looping(()->{
                    for(String name:outer.fileSystem.names()){
                        state.tick();
                        if(StreamOperators.unnamedDevice(name)||!streams.mounted(name)||!state.resourceManager.matchResource(pattern,name))continue;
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
                else if(streams.isFile(file)){while(streams.readFile(file)>=0)state.tick();}
                else throw error("typecheck");
            }
            case FLUSH -> streams.flushOutput();
            default -> throw new AssertionError(opcode);
        }
    }

}
