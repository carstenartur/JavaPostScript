package io.github.carstenartur.postscript;

import java.util.Arrays;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * MSB-first fax streams. Adobe PLRM 3rd ed. §3.13, table 3.21,
 * ITU-T T.4 (04/99) §4 and T.6 (11/88) §2.
 */
abstract class FaxCodec {
    record Options(int width,int k,boolean blackIsOne,boolean eol,boolean align,boolean eob,
                   int rows,int damaged,int maxRows) {}

    // T.4 tables 2, 3a, 3b. Bit patterns have a leading 1 to retain their
    // length. Entries 0..63 terminate runs, 64..103 are multiples of 64.
    // These are also used by the project's document-core TIFF strip decoder.
    private static final int[] WHITE={
        0x0135,0x0047,0x0017,0x0018,0x001b,0x001c,0x001e,0x001f,
        0x0033,0x0034,0x0027,0x0028,0x0048,0x0043,0x0074,0x0075,
        0x006a,0x006b,0x00a7,0x008c,0x0088,0x0097,0x0083,0x0084,
        0x00a8,0x00ab,0x0093,0x00a4,0x0098,0x0102,0x0103,0x011a,
        0x011b,0x0112,0x0113,0x0114,0x0115,0x0116,0x0117,0x0128,
        0x0129,0x012a,0x012b,0x012c,0x012d,0x0104,0x0105,0x010a,
        0x010b,0x0152,0x0153,0x0154,0x0155,0x0124,0x0125,0x0158,
        0x0159,0x015a,0x015b,0x014a,0x014b,0x0132,0x0133,0x0134,
        0x003b,0x0032,0x0057,0x00b7,0x0136,0x0137,0x0164,0x0165,
        0x0168,0x0167,0x02cc,0x02cd,0x02d2,0x02d3,0x02d4,0x02d5,
        0x02d6,0x02d7,0x02d8,0x02d9,0x02da,0x02db,0x0298,0x0299,
        0x029a,0x0058,0x029b,0x0808,0x080c,0x080d,0x1012,0x1013,
        0x1014,0x1015,0x1016,0x1017,0x101c,0x101d,0x101e,0x101f,
    };
    private static final int[] BLACK={
        0x0437,0x000a,0x0007,0x0006,0x000b,0x0013,0x0012,0x0023,
        0x0045,0x0044,0x0084,0x0085,0x0087,0x0104,0x0107,0x0218,
        0x0417,0x0418,0x0408,0x0867,0x0868,0x086c,0x0837,0x0828,
        0x0817,0x0818,0x10ca,0x10cb,0x10cc,0x10cd,0x1068,0x1069,
        0x106a,0x106b,0x10d2,0x10d3,0x10d4,0x10d5,0x10d6,0x10d7,
        0x106c,0x106d,0x10da,0x10db,0x1054,0x1055,0x1056,0x1057,
        0x1064,0x1065,0x1052,0x1053,0x1024,0x1037,0x1038,0x1027,
        0x1028,0x1058,0x1059,0x102b,0x102c,0x105a,0x1066,0x1067,
        0x040f,0x10c8,0x10c9,0x105b,0x1033,0x1034,0x1035,0x206c,
        0x206d,0x204a,0x204b,0x204c,0x204d,0x2072,0x2073,0x2074,
        0x2075,0x2076,0x2077,0x2052,0x2053,0x2054,0x2055,0x205a,
        0x205b,0x2064,0x2065,0x0808,0x080c,0x080d,0x1012,0x1013,
        0x1014,0x1015,0x1016,0x1017,0x101c,0x101d,0x101e,0x101f,
    };
    final Options options;
    final IntConsumer charge;
    final int width;
    final byte[] row;
    final char[] reference;
    int rows,cursor;

    FaxCodec(Options options,IntConsumer charge){
        this.options=options;
        this.charge=charge;
        width=options.width;
        row=new byte[(width+7)/8];
        reference=options.k==0?null:new char[width+3];
        if(reference!=null)Arrays.fill(reference,(char)width);
    }
    final void chargeRow(){
        if(rows>=options.maxRows)throw new IllegalArgumentException("limitcheck: fax rows");
        charge.accept(width);
    }
    final boolean black(int x){
        return ((row[x>>>3]&(128>>>(x&7)))!=0)==options.blackIsOne;
    }
    final void completedRow(){
        rows++;
        if(reference==null)return;
        // The even indices enter black runs. Keep sentinels for the last
        // changes b1 and b2 beyond the actual end of the reference line.
        int n=0;
        for(int x=0;x<width;x++)if(black(x)==((n&1)==0))reference[n++]=(char)x;
        reference[n]=reference[n+1]=reference[n+2]=(char)width;
        cursor=0;
    }
    final int b1(int x,boolean first,boolean black){
        if(!first)while(reference[cursor]<=x)cursor++;
        return cursor+((cursor&1)^(black?1:0));
    }

    static final class Writer extends FaxCodec implements EncodeFilter.Encoder {
        private final IntConsumer output;
        private int size,bits,count;
        Writer(Options options,IntConsumer output,IntConsumer charge){
            super(options,charge);
            this.output=output;
        }
        private void put(int code,int length){
            bits=(bits<<length)|code;
            count+=length;
            while(count>=8){
                count-=8;
                output.accept((bits>>>count)&255);
            }
        }
        private void align(int following){put(0,(-count-following)&7);}
        private void run(boolean black,int length){
            int[] codes=black?BLACK:WHITE;
            while(length>=64){
                int blocks=Math.min(length/64,40);
                word(codes[63+blocks]);
                length-=64*blocks;
            }
            word(codes[length]);
        }
        private void word(int code){
            int length=31-Integer.numberOfLeadingZeros(code);
            put(code^(1<<length),length);
        }
        private int change(int x,boolean black){
            while(x<width&&black(x)==black)x++;
            return x;
        }
        private void encode(boolean one){
            int x=0,a1=change(0,false);
            boolean black=false,first=true;
            while(x<width){
                if(one){
                    run(black,a1-x);
                    x=a1;
                    black=!black;
                }else{
                    int b=b1(x,first,black);
                    first=false;
                    int delta=a1-reference[b];
                    if(reference[b+1]<a1){
                        put(1,4); // pass
                        x=reference[b+1];
                        continue; // a1 stays fixed across consecutive passes
                    }else if(Math.abs(delta)<=3){
                        if(delta==0)put(1,1);
                        else put(delta<0?2:3,switch(Math.abs(delta)){case 1->3;case 2->6;default->7;});
                        x=a1;
                        black=!black;
                    }else{
                        put(1,3); // horizontal
                        int a2=change(a1,!black);
                        run(black,a1-x);
                        run(!black,a2-a1);
                        x=a2;
                    }
                }
                a1=change(x,black);
            }
        }
        @Override public void write(int value){
            row[size++]=(byte)value;
            if(size<row.length)return;
            chargeRow();
            boolean one=options.k==0||options.k>0&&rows%options.k==0;
            if(options.align)align(options.eol?12:0);
            if(options.eol){
                put(1,12);
                if(options.k>0)put(one?1:0,1);
            }
            encode(one);
            completedRow();
            size=0;
        }
        @Override public void finish(){
            if(size!=0)throw new IllegalArgumentException("ioerror: incomplete fax row");
            if(options.eob){
                if(options.align)align(0);
                for(int n=options.k<0?2:6;n>0;n--){
                    put(1,12);
                    if(options.k>0)put(1,1);
                }
            }
            align(0);
        }
    }

    static final class Reader extends FaxCodec implements IntSupplier {
        private static final short[] WHITE_RUN=runs(WHITE),BLACK_RUN=runs(BLACK);
        private final IntSupplier source;
        private int remaining,bits,count,index,damaged;
        private boolean ended,one,previousDamaged;
        private final byte[] backup;

        Reader(Options options,IntSupplier source,IntConsumer charge,int maxInput){
            super(options,charge);
            this.source=source;
            remaining=maxInput;
            index=row.length;
            backup=options.damaged>0&&options.eol&&options.k>=0?new byte[row.length]:null;
        }
        private static short[] runs(int[] codes){
            short[] values=new short[1<<14];
            Arrays.fill(values,(short)-1);
            for(int i=0;i<codes.length;i++)values[codes[i]]=(short)(i<64?i:64*(i-63));
            return values;
        }
        private static final class Malformed extends IllegalArgumentException {
            private static final long serialVersionUID=1L;
            Malformed(){super("ioerror: malformed fax data");}
        }
        private boolean fill(){
            int b=source.getAsInt();
            if(b<0)return false;
            if(remaining--<=0)throw new IllegalArgumentException("limitcheck: fax input");
            bits=bits<<8|b;
            count+=8;
            return true;
        }
        private int bit(){
            if(count==0&&!fill())throw new Malformed();
            return bits>>>--count&1;
        }
        // An EOL is the only supported code with eleven leading zeroes.
        // Look only as far as the first 1 to avoid reading past a Rows boundary.
        private boolean marker(){
            while((bits&((1<<count)-1))==0&&count<11)if(!fill())return false;
            if(count<11||(bits>>>(count-11)&2047)!=0)return false;
            count-=11;
            while(bit()==0){ /* fill bits before an EOL */ }
            return true;
        }
        private boolean header(){
            if(!options.eob&&options.rows>0&&rows==options.rows)return false;
            if(raw)return true;
            if(options.align&&!options.eol)count-=count&7;
            boolean eol=marker();
            if(!eol){
                if(!options.eob&&count<8&&(bits&((1<<count)-1))==0)return false;
                if(options.eol)throw new Malformed();
                one=options.k==0||options.k>0&&rows%options.k==0;
                return true;
            }
            one=options.k==0||options.k>0&&bit()==1;
            if(marker()){
                // T.6 EOFB is two EOLs, T.4 RTC is six, tagged in mixed mode.
                if(options.k>0&&(!one||bit()!=1))throw new Malformed();
                if(options.k>=0)for(int n=2;n<6;n++)
                    if(!marker()||options.k>0&&bit()!=1)throw new Malformed();
                return false;
            }
            if(options.k>0&&rows==0&&!one)throw new Malformed();
            return true;
        }
        private int run(boolean black,int max){
            short[] lengths=black?BLACK_RUN:WHITE_RUN;
            int total=0;
            while(true){
                int code=1;
                do{
                    if(code>=8192)throw new Malformed();
                    code=(code<<1)|bit();
                    if(one&&total==0&&code==0x100f)return -1; // T.4 1D uncompressed escape
                }while(lengths[code]<0);
                total+=lengths[code];
                if(total>max)throw new Malformed();
                if(lengths[code]<64)return total;
            }
        }
        private int mode(){
            int zeros=0;
            while(bit()==0)if(++zeros>6)throw new Malformed();
            if(zeros==6){
                if(bit()!=1||bit()!=1||bit()!=1)throw new Malformed();
                return 6;
            }
            return switch(zeros){
                case 0->0;
                case 2->4; // horizontal
                case 3->5; // pass
                default->(bit()==1?1:-1)*(zeros==1?1:zeros-2);
            };
        }
        private void paint(int from,int to,boolean black){
            if(black==options.blackIsOne)for(int i=from;i<to;i++)row[i>>>3]|=(byte)(128>>>(i&7));
        }
        // T.4 table 5 / T.6 table 4. Each literal represents up to five
        // pixels. T.6 permits a literal to straddle the scan line boundary.
        private boolean raw,literalBlack,exitLiteral,nextBlack;
        private int whites;
        private void literal(){
            int zeros=0;
            while(bit()==0)if(++zeros>10)throw new Malformed();
            exitLiteral=zeros>=6;
            whites=exitLiteral?zeros-6:zeros;
            literalBlack=zeros<5;
            if(exitLiteral)nextBlack=bit()==1;
        }
        private void decode(){
            int x=0;
            boolean black=false,first=true;
            while(x<width||raw){
                if(raw){
                    if(whites==0&&!literalBlack&&!exitLiteral)literal();
                    if(whites==0&&!literalBlack){
                        raw=exitLiteral=false;
                        black=nextBlack;
                    }else if(x==width){
                        if(options.k>=0||options.eol||options.align)throw new Malformed();
                        return;
                    }else{
                        paint(x,x+1,whites==0);
                        if(whites>0)whites--;
                        else literalBlack=false;
                        first=false;
                        x++;
                    }
                    continue;
                }
                if(one){
                    int length=run(black,width-x);
                    if(length<0){raw=true;continue;}
                    if(length==0&&!first)throw new Malformed();
                    paint(x,x+length,black);
                    x+=length;
                    first=false;
                    black=!black;
                    continue;
                }
                int op=mode();
                if(op==6){raw=true;continue;}
                if(op==4){
                    int a1=x+run(black,width-x);
                    int a2=a1+run(!black,width-a1);
                    if(a2==x)throw new Malformed();
                    paint(x,a1,black);
                    paint(a1,a2,!black);
                    x=a2;
                }else{
                    int b=b1(x,first,black);
                    int next=op==5?reference[b+1]:reference[b]+op;
                    if(next<x||next>width||next==x&&!first)throw new Malformed();
                    paint(x,next,black);
                    if(op!=5)black=!black;
                    x=next;
                }
                first=false;
            }
        }
        @Override public int getAsInt(){
            if(index<row.length)return row[index++]&255;
            if(ended)return -1;
            if(!header()){ended=true;return -1;}
            chargeRow();
            if(backup!=null)System.arraycopy(row,0,backup,0,row.length);
            Arrays.fill(row,(byte)0);
            try{
                decode();
                previousDamaged=false;
            }catch(Malformed ex){
                if(backup==null||++damaged>options.damaged)throw ex;
                raw=literalBlack=exitLiteral=false;
                whites=0;
                // Find the next EOL without consuming it.
                while(count<11||(bits>>>(count-11)&2047)!=0){
                    if(count<11){if(!fill())throw ex;}
                    else bit();
                }
                if(rows==0||previousDamaged){
                    Arrays.fill(row,(byte)0);
                    paint(0,width,false);
                }else System.arraycopy(backup,0,row,0,row.length);
                previousDamaged=true;
            }
            completedRow();
            index=1;
            return row[0]&255;
        }
    }
}
