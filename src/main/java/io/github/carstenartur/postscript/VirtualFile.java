package io.github.carstenartur.postscript;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.IntConsumer;

/** Host-authorized byte stream. An update file has one position for all aliases and directions. */
final class VirtualFile implements OutputFile {
    private final VirtualFileSystem.Store policy;
    private final String name;
    private final int outputLimit;
    private final Output output;
    private final boolean append,input,autoClose;
    private final IntConsumer charge;
    private int committedPosition;
    private byte[] committed;
    private boolean dirty,eof;
    private final Lexer.Cursor cursor;
    private boolean open=true;
    private Runnable closeSource;
    void closeSourceWithFile(Runnable action){closeSource=action;}

    VirtualFile(VirtualFileSystem.Store policy,String name,String mode,int tokenLimit,int inputLimit,
                boolean autoClose,IntConsumer charge){
        this.policy=policy;
        this.name=name;
        this.charge=charge;
        this.autoClose=autoClose;
        outputLimit=Math.min(inputLimit,policy.maximumBytes());
        append=mode.equals("a")||mode.equals("a+");
        input=mode.equals("r")||mode.equals("r+")||mode.equals("w+")||mode.equals("a+");
        if(mode.equals("r")){
            byte[] data=policy.read(name);
            if(data.length>inputLimit)throw new IllegalArgumentException("limitcheck: virtual file input");
            cursor=new Lexer.Cursor(new String(data,StandardCharsets.ISO_8859_1),tokenLimit,inputLimit);
            output=null;
        }else{
            // PLRM §3.8, Table 3.5. Every update mode requires explicit write authority.
            if(!(append||mode.equals("w")||mode.equals("w+")||mode.equals("r+"))||!policy.writable(name))
                throw new IllegalArgumentException("invalidfileaccess");
            output=new Output();
            if(mode.equals("r+")||append&&policy.exists(name)){
                byte[] existing=policy.read(name);
                if(existing.length>outputLimit)throw new IllegalArgumentException("limitcheck: virtual file output");
                output.write(existing,0,existing.length);
                committed=existing;
                if(append)committedPosition=existing.length;
            }
            cursor=new Lexer.Cursor(output,tokenLimit,outputLimit);
            cursor.seek(committedPosition);
        }
    }

    // Keep the scanner on the same live bytes even if an executing file
    // writes to itself. Tokens are copied when the scanner takes a slice.
    private static final class Output extends ByteArrayOutputStream implements CharSequence {
        void overwrite(int index,int value){buf[index]=(byte)value;}
        @Override public int length(){return count;}
        @Override public char charAt(int index){
            return (char)(buf[java.util.Objects.checkIndex(index,count)]&255);
        }
        @Override public String subSequence(int start,int end){
            java.util.Objects.checkFromToIndex(start,end,count);
            return new String(buf,start,end-start,StandardCharsets.ISO_8859_1);
        }
    }
    @Override public boolean isOpen(){return open;}
    boolean isInput(){return input;}
    boolean isOutput(){return output!=null;}
    Lexer.Cursor cursor(){
        if(!open||!input)throw new IllegalArgumentException("invalidaccess");
        return cursor;
    }
    void endOfInput(){eof=true;if(autoClose)close();}
    int read(){
        if(!input)throw new IllegalArgumentException("invalidaccess");
        if(!open)return -1;
        int value=cursor.readByte();
        if(value<0)endOfInput();
        return value;
    }
    int peek(){
        if(!input)throw new IllegalArgumentException("invalidaccess");
        if(!open)return -1;
        int value=cursor.peekByte();
        if(value<0)endOfInput();
        return value;
    }
    int available(){
        if(!input)throw new IllegalArgumentException("invalidaccess");
        if(!open||eof&&autoClose)return -1;
        return cursor.bytesAvailable();
    }
    @Override public void write(int value){
        if(!open||output==null)throw new IllegalArgumentException("invalidaccess");
        int offset=append?output.size():cursor.position();
        if(offset==output.size()){
            if(output.size()>=outputLimit)throw new IllegalArgumentException("limitcheck: virtual file output");
            output.write(value);
        }else output.overwrite(offset,value);
        cursor.seek(offset+1);
        eof=false;
        dirty=true;
    }
    int position(){
        if(!open)throw new IllegalArgumentException("ioerror");
        return cursor.position();
    }
    void seek(int position){
        if(!open)throw new IllegalArgumentException("ioerror");
        if(position<0)throw new IllegalArgumentException("rangecheck");
        if(output!=null)flush();
        int length=output!=null?output.size():cursor.position()+cursor.bytesAvailable();
        if(position>length)throw new IllegalArgumentException("ioerror: virtual file extent");
        cursor.seek(position);
        eof=false;
    }
    void discardInput(){
        if(!input)throw new IllegalArgumentException("invalidaccess");
        if(!open)return;
        cursor.seek(cursor.position()+cursor.bytesAvailable());
        eof=true;
    }
    void reset(){
        if(!open)return;
        // Reusable streams (and the original compatibility mode) rewind.
        // Ordinary named inputs have no pending channel buffer to discard.
        if(output==null){
            if(!autoClose)seek(0);
        }else if(dirty){
            output.reset();
            if(committed!=null)output.write(committed,0,committed.length);
            cursor.seek(committedPosition);
            dirty=false;
            eof=false;
        }
    }
    @Override public void flush(){
        if(!open||output==null)throw new IllegalArgumentException("invalidaccess");
        if(!dirty&&committed!=null)return;
        charge.accept(output.size());
        var bytes=output.toByteArray();
        policy.commit(name,bytes);
        committed=bytes;
        committedPosition=position();
        dirty=false;
    }
    @Override public void close(){
        if(!open)return;
        if(output!=null)flush();
        // A filter can close its source or target while this scanner is active.
        cursor.seek(cursor.position()+cursor.bytesAvailable());
        open=false;
        var action=closeSource;
        closeSource=null;
        if(action!=null)action.run();
    }
    void abort(){open=false;}
}
