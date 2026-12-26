package io.github.carstenartur.postscript;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

final class VirtualFile {
    private final VirtualFileSystem policy;
    private final String name,source;
    private final int tokenLimit,inputLimit,outputLimit;
    private final Output output;
    private final boolean append;
    private int outputPosition;
    private Lexer.Cursor cursor;
    private boolean open=true;
    VirtualFile(VirtualFileSystem policy,String name,String mode,int tokenLimit,int inputLimit){
        this.policy=policy;this.name=name;this.tokenLimit=tokenLimit;this.inputLimit=inputLimit;
        outputLimit=Math.min(inputLimit,policy.maximumBytes());append=mode.equals("a");
        if(mode.equals("r")){
            byte[] bytes=policy.read(name);
            if(bytes.length>inputLimit)throw new IllegalArgumentException("limitcheck: virtual file input");
            source=new String(bytes,StandardCharsets.ISO_8859_1);cursor=new Lexer.Cursor(source,tokenLimit,inputLimit);output=null;
        }else if(mode.equals("w")||mode.equals("a")){
            if(!policy.writable(name))throw new IllegalArgumentException("invalidfileaccess");
            source=null;output=new Output();
            if(mode.equals("a")&&policy.exists(name)){
                byte[] existing=policy.read(name);
                if(existing.length>outputLimit)throw new IllegalArgumentException("limitcheck: virtual file output");
                output.write(existing,0,existing.length);outputPosition=existing.length;
            }
        }else throw new IllegalArgumentException("invalidfileaccess");
    }
    private static final class Output extends ByteArrayOutputStream {void overwrite(int index,int value){buf[index]=(byte)value;}}
    boolean isOpen(){return open;}
    Lexer.Cursor cursor(){if(!open||cursor==null)throw new IllegalArgumentException("invalidaccess");return cursor;}
    int read(){return cursor().readByte();}
    int peek(){return cursor().peekByte();}
    int available(){return open&&cursor!=null?source.length()-cursor.position():0;}
    void write(int value){
        if(!open||output==null)throw new IllegalArgumentException("invalidaccess");
        if(append)outputPosition=output.size();
        if(outputPosition==output.size()){if(output.size()>=outputLimit)throw new IllegalArgumentException("limitcheck: virtual file output");output.write(value);}
        else output.overwrite(outputPosition,value);
        outputPosition++;
    }
    int position(){if(!open)throw new IllegalArgumentException("invalidaccess");return output==null?cursor().position():outputPosition;}
    void seek(int position){if(!open)throw new IllegalArgumentException("invalidaccess");if(output==null)cursor().seek(position);else{if(position<0||position>output.size())throw new IllegalArgumentException("rangecheck");outputPosition=position;}}
    void reset(){if(output!=null)throw new IllegalArgumentException("invalidaccess");seek(0); }
    boolean isOutput(){return output!=null;}
    void flush(){if(!open||output==null)throw new IllegalArgumentException("invalidaccess");policy.commit(name,output.toByteArray());}
    void close(){
        if(!open)return;
        if(output!=null)flush();
        open=false;
    }
    void abort(){open=false;}
}
