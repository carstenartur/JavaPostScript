package io.github.carstenartur.postscript;

/**
 * Incremental output filters derived from Adobe PLRM, 3rd ed., §3.13.
 * Each stage charges the job for every emitted byte, including markers and line breaks.
 */
final class EncodeFilter implements OutputFile {
    private OutputFile target;
    private final Runnable charge;
    private final boolean closeTarget;
    private Encoder encoder;
    private boolean open=true,active;

    static final java.util.Set<String> NAMES=java.util.Set.of(
            "NullEncode","ASCIIHexEncode","ASCII85Encode","RunLengthEncode","LZWEncode","FlateEncode","CCITTFaxEncode","DCTEncode");
    static boolean supports(String name){return NAMES.contains(name);}

    final String filterKind;
    EncodeFilter(String name,int recordSize,OutputFile target,boolean closeTarget,Runnable charge,Factory factory){
        this.target=target;
        this.closeTarget=closeTarget;
        this.charge=charge;
        this.filterKind=name;
        encoder=switch(name){
            case "NullEncode" -> this::emit;
            case "ASCIIHexEncode" -> new Hex();
            case "ASCII85Encode" -> new Base85();
            case "RunLengthEncode" -> new RunLength(recordSize);
            default -> factory.create(this::emit);
        };
    }

    @Override public boolean isOpen(){return open;}
    boolean isActive(){return active;}

    void abort(){if(open)release();}
    private void release(){
        open=false;
        encoder.dispose();
        encoder=null;
        target=null;
    }
    private void enter(){
        if(!open||active)throw new IllegalArgumentException("invalidaccess");
        if(!target.isOpen()){
            release();
            throw new IllegalArgumentException("ioerror: closed filter target");
        }
        active=true;
    }
    private void emit(int value){
        charge.run();
        target.write(value);
    }
    private void leave(boolean complete){
        // A partial packet cannot safely be retried after target failure.
        if(!complete)release();
        active=false;
    }
    @Override public void write(int value){
        enter();
        boolean complete=false;
        try{
            target.prepareWrite();
            encoder.write(value);
            complete=true;
        }finally{leave(complete);}
    }
    @Override public void flush(){
        enter();
        boolean complete=false;
        try{
            encoder.flush();
            target.flush();
            complete=true;
        }finally{leave(complete);}
    }
    @Override public void close(){
        if(!open)return;
        enter();
        try{
            encoder.finish();
            if(closeTarget)target.close();
        }finally{release();active=false;}
    }

    interface Factory { Encoder create(java.util.function.IntConsumer output); }
    interface Encoder {
        void write(int value);
        default void flush() {}
        default void finish() {}
        default void dispose() {}
    }

    private abstract class Ascii implements Encoder {
        private int columns;
        final void reserve(int length){
            if(columns+length>80){
                emit('\n');
                columns=0;
            }
            columns+=length;
        }
    }

    private final class Hex extends Ascii {
        private static final String DIGITS="0123456789ABCDEF";
        @Override public void write(int value){
            reserve(2);
            emit(DIGITS.charAt(value>>>4));
            emit(DIGITS.charAt(value&15));
        }
        @Override public void finish(){reserve(1);emit('>');}
    }

    private final class Base85 extends Ascii {
        private final byte[] digits=new byte[5];
        private long group;
        private int count;
        @Override public void write(int value){
            group=group<<8|value;
            if(++count==4)writeGroup();
        }
        private void writeGroup(){
            if(group==0&&count==4){
                reserve(1);
                emit('z');
            }else{
                group<<=8*(4-count);
                for(int i=4;i>=0;i--){
                    digits[i]=(byte)('!'+group%85);
                    group/=85;
                }
                reserve(count+1);
                for(int i=0;i<=count;i++)emit(digits[i]);
            }
            count=0;
            group=0;
        }
        @Override public void finish(){
            if(count>0)writeGroup();
            reserve(2);
            emit('~');
            emit('>');
        }
    }

    /** At most one packet's worth of source data, even with a large record size. */
    private final class RunLength implements Encoder {
        private final byte[] packet=new byte[128];
        private final int recordSize;
        private int size,inRecord;
        RunLength(int recordSize){this.recordSize=recordSize;}
        @Override public void write(int value){
            packet[size++]=(byte)value;
            if(recordSize>0&&++inRecord==recordSize){
                flush();
                inRecord=0;
            }else if(size==packet.length)flush();
        }
        @Override public void flush(){
            int start=0;
            while(start<size){
                int end=start+1;
                while(end<size&&packet[end]==packet[start])end++;
                if(end>start+1){
                    emit(257-(end-start));
                    emit(packet[start]&255);
                }else{
                    while(end<size&&(end+1==size||packet[end]!=packet[end+1]))end++;
                    emit(end-start-1);
                    for(int i=start;i<end;i++)emit(packet[i]&255);
                }
                start=end;
            }
            size=0;
        }
        @Override public void finish(){flush();emit(128);}
    }
}
