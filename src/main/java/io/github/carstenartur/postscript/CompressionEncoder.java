package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.EncodeFilter.Encoder;
import java.util.HashMap;
import java.util.function.IntConsumer;
import java.util.zip.Deflater;

/** PLRM 3rd ed., §3.13, Tables 3.17–3.20. No input or output stream is retained in full. */
final class CompressionEncoder {
    private CompressionEncoder() {}

    static Encoder create(IntConsumer output,Runnable charge,boolean lzw,int effort,DecodeFilter.Options options){
        Encoder raw=lzw?new Lzw(output,options.earlyChange()):new Flate(output,effort);
        return options.predictor()==1?raw:new Predictor(raw,charge,options);
    }

    private static final class Lzw implements Encoder {
        private static final int CLEAR=256,EOD=257;
        private final HashMap<Integer,Integer> pairs=new HashMap<>();
        private final IntConsumer output;
        private final int early;
        private int prefix=-1,width=9,nextCode=258,bits,pending;
        private boolean started;

        Lzw(IntConsumer output,int early){this.output=output;this.early=early;}
        private void send(int code){
            pending=(pending<<width)|code;
            bits+=width;
            while(bits>=8){
                bits-=8;
                output.accept((pending>>>bits)&255);
            }
        }
        private void emitPrefix(){
            send(prefix);
            // The decoder learns the previous pair on receiving this code.
            // Increase the width here even if the following code is EOD.
            if(width<12&&nextCode+early==(1<<width))width++;
        }
        private void clear(){
            send(CLEAR);
            pairs.clear();
            nextCode=258;
            width=9;
        }
        @Override public void write(int value){
            if(!started){send(CLEAR);started=true;}
            if(prefix>=0){
                int pair=(prefix<<8)|value;
                Integer match=pairs.get(pair);
                if(match!=null){prefix=match;return;}
                emitPrefix();
                pairs.put(pair,nextCode++);
                if(nextCode==4096)clear();
            }
            prefix=value;
        }
        @Override public void flush(){
            if(prefix>=0){
                emitPrefix();
                clear();
                prefix=-1;
            }
        }
        @Override public void finish(){
            if(!started)send(CLEAR);
            if(prefix>=0)emitPrefix();
            send(EOD);
            if(bits>0)output.accept((pending<<(8-bits))&255);
        }
    }

    /** RFC 1950 wrapper around RFC 1951 DEFLATE, including the Adler-32 trailer. */
    private static final class Flate implements Encoder {
        private final IntConsumer output;
        private final Deflater compressor;
        private final byte[] input=new byte[4096],encoded=new byte[4096];
        private int count;
        private boolean dirty;

        Flate(IntConsumer output,int effort){
            this.output=output;
            compressor=new Deflater(effort);
        }
        @Override public void write(int value){
            dirty=true;
            input[count++]=(byte)value;
            if(count==input.length)drain(false,false);
        }
        private void drain(boolean flush,boolean finish){
            compressor.setInput(input,0,count);
            count=0;
            if(finish)compressor.finish();
            int size;
            do{
                size=flush?compressor.deflate(encoded,0,encoded.length,Deflater.SYNC_FLUSH):compressor.deflate(encoded);
                for(int i=0;i<size;i++)output.accept(encoded[i]&255);
            }while(finish?!compressor.finished():!compressor.needsInput()||flush&&size==encoded.length);
        }
        @Override public void flush(){
            // A second sync with no new input can cause a zlib buffer error.
            if(dirty){drain(true,false);dirty=false;}
        }
        @Override public void finish(){drain(false,true);}
        @Override public void dispose(){compressor.end();}
    }

    private static final class Predictor implements Encoder {
        private final Encoder raw;
        private final Runnable charge;
        private final DecodeFilter.Options options;
        private final int stride;
        private byte[] row,previous;
        private int used;

        Predictor(Encoder raw,Runnable charge,DecodeFilter.Options options){
            this.raw=raw;
            this.charge=charge;
            this.options=options;
            long pixelBits=(long)options.colors()*options.bits();
            stride=(int)((pixelBits+7)/8);
            row=new byte[(int)((pixelBits*options.columns()+7)/8)];
            if(options.predictor()!=2)previous=new byte[row.length];
        }
        @Override public void write(int value){
            row[used++]=(byte)value;
            if(used<row.length)return;
            if(options.predictor()==2)tiff();
            else png(options.predictor()==15?choose():options.predictor()-10);
            used=0;
        }
        @Override public void flush(){raw.flush();}
        @Override public void finish(){
            if(used!=0)throw new IllegalArgumentException("ioerror: incomplete predictor row");
            raw.finish();
        }
        @Override public void dispose(){raw.dispose();}

        private int sample(int offset,int bits,int mask){
            return (row[offset>>>3]>>>(8-bits-(offset&7)))&mask;
        }
        private void tiff(){
            int bits=options.bits(),mask=(1<<bits)-1,pixel=bits*options.colors();
            // Work backwards to keep every left neighbour intact, including packed samples.
            for(int offset=options.columns()*pixel-bits;offset>=pixel;offset-=bits){
                charge.run();
                int diff=(sample(offset,bits,mask)-sample(offset-pixel,bits,mask))&mask;
                int shift=8-bits-(offset&7);
                row[offset>>>3]=(byte)((row[offset>>>3]&~(mask<<shift))|(diff<<shift));
            }
            for(byte b:row)raw.write(b&255);
        }
        private void png(int type){
            raw.write(type);
            for(int i=0;i<row.length;i++){
                charge.run();
                raw.write(residual(type,i)&255);
            }
            byte[] swap=previous;previous=row;row=swap;
        }
        // RFC 2083 §9.6 suggests minimizing the sum of absolute signed differences.
        private int choose(){
            int best=0;
            long lowest=Long.MAX_VALUE;
            for(int type=0;type<=4;type++){
                long score=0;
                for(int i=0;i<row.length&&score<lowest;i++){
                    charge.run();
                    score+=Math.abs(residual(type,i));
                }
                if(score<lowest){lowest=score;best=type;}
            }
            return best;
        }
        private byte residual(int type,int i){
            int left=i<stride?0:row[i-stride]&255,up=previous[i]&255;
            int estimate=switch(type){
                case 0->0;
                case 1->left;
                case 2->up;
                case 3->(left+up)/2;
                case 4->paeth(left,up,i<stride?0:previous[i-stride]&255);
                default->throw new IllegalArgumentException("rangecheck: PNG predictor");
            };
            return (byte)(row[i]-estimate);
        }
        private static int paeth(int left,int up,int corner){
            int p=left+up-corner,a=Math.abs(p-left),b=Math.abs(p-up),c=Math.abs(p-corner);
            if(a<=b&&a<=c)return left;
            return b<=c?up:corner;
        }
    }
}
