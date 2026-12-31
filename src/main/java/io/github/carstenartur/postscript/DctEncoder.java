package io.github.carstenartur.postscript;

import java.util.Arrays;
import java.util.function.IntConsumer;

/**
 * Baseline sequential JPEG, one interleaved scan and one MCU row of storage.
 * Adobe PLRM 3rd ed., Table 3.22 and ITU-T T.81, Annexes A, B, C and F.
 */
final class DctEncoder implements EncodeFilter.Encoder {
    private static final double[][] BASIS=basis();
    private static final int[] ZIGZAG=zigzag();
    private final IntConsumer sink;
    private final Runnable tick;
    private final int width,height,colors,transform,maxH,maxV;
    private final int[] horizontal,vertical,previous;
    private final int[][] quant;
    private final Table[] dc,ac;
    private final byte[] band;
    private final double[] block=new double[64],temp=new double[64];
    private int used,remaining,pending,bits;
    private boolean started;

    DctEncoder(IntConsumer sink,Runnable tick,int width,int height,int transform,
               int[] horizontal,int[] vertical,int[][] quant,int[][] codes){
        this.sink=sink;
        this.tick=tick;
        this.width=width;
        this.height=height;
        this.horizontal=horizontal;
        this.vertical=vertical;
        this.quant=quant;
        colors=horizontal.length;
        this.transform=transform==0||colors<3?0:colors-2;
        previous=new int[colors];
        dc=tables(codes,colors,false);
        ac=tables(codes,colors,true);
        maxH=largest(horizontal);
        maxV=largest(vertical);
        band=new byte[bandSize(width,height,vertical)];
        remaining=width*colors*height;
    }

    static int bandSize(int width,int height,int[] vertical){
        return width*vertical.length*Math.min(8*largest(vertical),height);
    }
    private static int largest(int[] factors){
        int max=1;
        for(int value:factors)max=Math.max(max,value);
        return max;
    }
    private static double[][] basis(){
        double[][] matrix=new double[8][8];
        for(int k=0;k<8;k++)for(int x=0;x<8;x++)
            matrix[k][x]=(k==0?Math.sqrt(.125):.5)*Math.cos(Math.PI*k*(2*x+1)/16);
        return matrix;
    }
    private static int[] zigzag(){
        int[] order=new int[64];
        int i=0;
        for(int sum=0;sum<=14;sum++){
            int low=Math.max(0,sum-7),high=Math.min(7,sum);
            for(int j=low;j<=high;j++){
                int y=(sum&1)==0?high+low-j:j;
                order[i++]=8*y+sum-y;
            }
        }
        return order;
    }

    // Fixed-length canonical codes leave the all-ones prefix free for scan padding.
    private static int[] defaults(boolean ac){
        int[] data=new int[16+(ac?162:12)];
        if(ac){
            data[7]=162;
            data[16]=0;
            data[17]=240;
            int pos=18;
            for(int run=0;run<16;run++)for(int size=1;size<=10;size++)
                data[pos++]=16*run+size;
        }else{
            data[3]=12;
            for(int i=0;i<12;i++)data[16+i]=i;
        }
        return data;
    }
    private static IllegalArgumentException badTable(){
        return new IllegalArgumentException("rangecheck: DCT HuffTables");
    }
    private static final class Table {
        final int[] data,code=new int[256],length=new int[256];
        final int id;
        Table(int[] data,int id,boolean ac){
            this.data=data;
            this.id=id;
            int pos=16,next=0;
            for(int n=1;n<=16;n++){
                int count=data[n-1];
                if(pos+count>data.length||next+count>=(1<<n))throw badTable();
                for(int i=0;i<count;i++){
                    int symbol=data[pos++];
                    if(length[symbol]!=0)throw badTable();
                    if(ac){
                        int size=symbol&15;
                        if(size>10||size==0&&symbol!=0&&symbol!=240)throw badTable();
                    }else if(symbol>11)throw badTable();
                    length[symbol]=n;
                    code[symbol]=next++;
                }
                next*=2;
            }
            if(pos!=data.length||pos==16)throw badTable();
        }
    }
    static void validateCodes(int[][] codes,int colors){
        if(codes.length!=0){
            tables(codes,colors,false);
            tables(codes,colors,true);
        }
    }
    private static Table[] tables(int[][] codes,int colors,boolean ac){
        var result=new Table[colors];
        int[] fallback=codes.length==0?defaults(ac):null;
        int count=0;
        for(int i=0;i<colors;i++){
            int[] data=codes.length==0?fallback:codes[2*i+(ac?1:0)];
            for(int j=0;j<i;j++)if(Arrays.equals(data,result[j].data)){
                result[i]=result[j];
                break;
            }
            if(result[i]==null){
                if(count>=2)throw badTable();
                result[i]=new Table(data,count++,ac);
            }
        }
        return result;
    }

    private void word(int value){sink.accept(value>>>8);sink.accept(value&255);}
    private void marker(int value){sink.accept(255);sink.accept(value);}
    private void definitions(Table[] tables,int kind){
        int next=0;
        for(var table:tables)if(table.id==next){
            marker(196);
            word(3+table.data.length);
            sink.accept(kind+next++);
            for(int b:table.data)sink.accept(b);
        }
    }
    private int id(int component){
        if(transform==0&&colors==3)return "RGB".charAt(component);
        if(transform==0&&colors==4)return "CMYK".charAt(component);
        return component+1;
    }
    private void header(){
        marker(216); // SOI
        marker(238);word(14);
        for(int i=0;i<5;i++)sink.accept("Adobe".charAt(i));
        word(100);word(0);word(0);sink.accept(transform);
        marker(219);word(2+65*quant.length);
        for(int i=0;i<quant.length;i++){
            sink.accept(i);
            for(int q:quant[i])sink.accept(q);
        }
        marker(192);word(8+3*colors);sink.accept(8);word(height);word(width);sink.accept(colors);
        for(int c=0;c<colors;c++){
            sink.accept(id(c));
            sink.accept(16*horizontal[c]+vertical[c]);
            sink.accept(quant.length==1?0:c);
        }
        definitions(dc,0);
        definitions(ac,16);
        marker(218);word(6+2*colors);sink.accept(colors);
        for(int c=0;c<colors;c++){
            sink.accept(id(c));
            sink.accept(16*dc[c].id+ac[c].id);
        }
        sink.accept(0);sink.accept(63);sink.accept(0);
    }

    private void append(int value,int length){
        pending=pending<<length|value&((1<<length)-1);
        bits+=length;
        while(bits>=8){
            bits-=8;
            int b=pending>>>bits&255;
            sink.accept(b);
            if(b==255)sink.accept(0);
        }
    }
    private void coefficient(Table table,int run,int value){
        int size=32-Integer.numberOfLeadingZeros(Math.abs(value));
        int symbol=16*run+size;
        if(table.length[symbol]==0)throw new IllegalArgumentException("ioerror: missing DCT Huffman code");
        append(table.code[symbol],table.length[symbol]);
        if(size!=0)append(value<0?value-1:value,size);
    }
    private void encodeBlock(int c){
        // The separable forward transform uses a level shift of 128 at input.
        for(int y=0;y<8;y++){
            tick.run();
            for(int u=0;u<8;u++){
                double sum=0;
                for(int x=0;x<8;x++)sum+=block[8*y+x]*BASIS[u][x];
                temp[8*y+u]=sum;
            }
        }
        int[] q=quant[quant.length==1?0:c];
        int zeros=0;
        for(int k=0;k<64;k++){
            tick.run();
            int u=ZIGZAG[k]%8,v=ZIGZAG[k]/8;
            double sum=0;
            for(int y=0;y<8;y++)sum+=temp[8*y+u]*BASIS[v][y];
            int value=(int)Math.round(sum/q[k]);
            if(k==0){
                coefficient(dc[c],0,value-previous[c]);
                previous[c]=value;
            }else if(value==0)zeros++;
            else{
                while(zeros>=16){coefficient(ac[c],15,0);zeros-=16;}
                coefficient(ac[c],zeros,value);
                zeros=0;
            }
        }
        if(zeros!=0)coefficient(ac[c],0,0);
    }
    private void encodeBand(){
        int rows=used/(width*colors);
        for(int start=0;start<width;start+=8*maxH){
            for(int c=0;c<colors;c++){
                int h=horizontal[c],v=vertical[c];
                for(int by=0;by<v;by++)for(int bx=0;bx<h;bx++){
                    // Area averaging on an integer grid also covers ratios such as 3:2.
                    // Extend the last input sample at the right and bottom edges.
                    for(int y=0;y<8;y++)for(int x=0;x<8;x++){
                        int sum=0;
                        for(int dy=0;dy<maxV;dy++){
                            int sy=Math.min(rows-1,((by*8+y)*maxV+dy)/v);
                            for(int dx=0;dx<maxH;dx++){
                                int sx=Math.min(width-1,start+((bx*8+x)*maxH+dx)/h);
                                sum+=band[(sy*width+sx)*colors+c]&255;
                            }
                        }
                        block[8*y+x]=Math.round((double)sum/(maxH*maxV))-128;
                    }
                    encodeBlock(c);
                }
            }
        }
        used=0;
    }

    private static byte sample(double value){return (byte)Math.clamp(Math.round(value),0,255);}
    private void convert(int at){
        int r=band[at]&255,g=band[at+1]&255,b=band[at+2]&255;
        if(colors==4){r=255-r;g=255-g;b=255-b;}
        double luma=.299*r+.587*g+.114*b;
        band[at]=sample(luma);
        band[at+1]=sample(128+(b-luma)/1.772);
        band[at+2]=sample(128+(r-luma)/1.402);
    }
    @Override public void write(int value){
        if(remaining==0)throw new IllegalArgumentException("ioerror: excess DCT image data");
        if(!started){header();started=true;}
        remaining--;
        band[used++]=(byte)value;
        if(transform!=0&&used%colors==0)convert(used-colors);
        if(used==band.length)encodeBand();
    }
    @Override public void finish(){
        if(remaining!=0)throw new IllegalArgumentException("ioerror: incomplete DCT image data");
        if(used!=0)encodeBand();
        if(bits>0)append(-1,8-bits);
        marker(217);
    }
}
