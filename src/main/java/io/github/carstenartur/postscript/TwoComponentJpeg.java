package io.github.carstenartur.postscript;

import io.github.carstenartur.document.MemoryBudget;
import java.util.Arrays;

/**
 * Two raw components have no RGB or CMYK interpretation. Decode baseline
 * sequential scans directly into interleaved samples (ITU-T T.81, A, B, C, F).
 * Only one coefficient block and its row transform are needed at a time.
 */
final class TwoComponentJpeg {
    private static final int[] ORDER=order();
    private static final double[] BASIS=basis();
    private final byte[] input,output;
    private final int width,height;
    private final double[] coefficients=new double[64],rows=new double[64];
    private final int[][] quantizers=new int[4][];
    private final Codes[] dc=new Codes[2],ac=new Codes[2];
    private final Plane[] planes=new Plane[2];
    private int pos,end,bits,pending,maxH,maxV,interval;

    static byte[] decode(byte[] jpeg,int width,int height,int transform,MemoryBudget memory){
        if(transform< -1||transform>1)throw new IllegalArgumentException("rangecheck: ColorTransform");
        require(width>0&&height>0&&width<=65535&&height<=65535);
        long size=2L*width*height;
        try(var lease=memory.lease()){
            if(size>Integer.MAX_VALUE||!lease.resize(size+16384))throw new IllegalArgumentException("limitcheck: JPEG memory");
            return new TwoComponentJpeg(jpeg,width,height).decode();
        }
    }

    private TwoComponentJpeg(byte[] jpeg,int width,int height){
        input=jpeg;
        end=jpeg.length;
        this.width=width;
        this.height=height;
        output=new byte[2*width*height];
    }

    private static void require(boolean valid){
        if(!valid)throw new IllegalArgumentException("ioerror: malformed two-component JPEG");
    }
    private int next(){
        require(pos<end);
        return input[pos++]&255;
    }
    private int word(){return next()*256+next();}
    private int marker(){
        require(next()==255);
        int value;
        do{value=next();}while(value==255);
        return value;
    }
    private byte[] decode(){
        require(marker()==0xd8);
        for(;;){
            int code=marker();
            if(code==0xd9){
                require(planes[0]!=null&&planes[0].done&&planes[1].done&&pos==end);
                return output;
            }
            int size=word()-2;
            require(size>=0&&size<=input.length-pos);
            end=pos+size;
            switch(code){
                case 0xc0 -> frame();
                case 0xc4 -> huffman();
                case 0xdb -> quantization();
                case 0xdd -> interval=word();
                case 0xda -> {
                    scan();
                    continue;
                }
                default -> {
                    require(code==0xfe||code>=0xe0&&code<=0xef);
                    pos=end;
                }
            }
            require(pos==end);
            end=input.length;
        }
    }
    private static final class Plane {
        final int index,id,h,v,table;
        int prediction;
        boolean done;
        Codes dc,ac;
        Plane(int index,int id,int factors,int table){
            this.index=index;
            this.id=id;
            h=factors>>4;
            v=factors&15;
            this.table=table;
            require(h>0&&h<=4&&v>0&&v<=4&&table<4);
        }
    }
    private void frame(){
        require(planes[0]==null&&next()==8&&word()==height&&word()==width&&next()==2);
        for(int i=0;i<2;i++){
            Plane plane=new Plane(i,next(),next(),next());
            planes[i]=plane;
            maxH=Math.max(maxH,plane.h);
            maxV=Math.max(maxV,plane.v);
        }
        require(planes[0].id!=planes[1].id);
    }

    private void quantization(){
        require(pos<end);
        while(pos<end){
            int index=next();
            require(index<4);
            var q=new int[64];
            for(int i=0;i<64;i++){
                q[i]=next();
                require(q[i]!=0);
            }
            quantizers[index]=q;
        }
    }

    // At each depth, remove the assigned prefixes before extending the
    // remaining binary tree. The all-ones prefix is reserved for padding.
    private record Codes(int[] counts,int[] symbols){}
    private void huffman(){
        require(pos<end);
        while(pos<end){
            int tag=next();
            require((tag&~0x11)==0);
            int[] counts=new int[16];
            int total=0,free=1;
            for(int i=0;i<16;i++){
                counts[i]=next();
                total+=counts[i];
                free=2*free-counts[i];
                require(free>0);
            }
            require(total>0&&total<=256);
            int[] symbols=new int[total];
            for(int i=0;i<total;i++){
                int value=next();
                if(tag<16)require(value<=11);
                else require(value==0||value==240||(value&15)>=1&&(value&15)<=10);
                symbols[i]=value;
            }
            Codes[] destination=tag<16?dc:ac;
            destination[tag&1]=new Codes(counts,symbols);
        }
    }
    private int bit(){
        if(bits==0){
            pending=next();
            if(pending==255)require(next()==0);
            bits=8;
        }
        bits--;
        return pending>>>bits&1;
    }
    private int symbol(Codes table){
        int offset=0,index=0;
        for(int count:table.counts()){
            index=2*index+bit();
            if(index<count)return table.symbols()[offset+index];
            index-=count;
            offset+=count;
        }
        throw new IllegalArgumentException("ioerror: invalid JPEG code");
    }
    private int amplitude(int length){
        if(length==0)return 0;
        int value=0;
        for(int i=0;i<length;i++)value=value*2+bit();
        return value<(1<<(length-1))?value+1-(1<<length):value;
    }
    private void align(){
        int mask=(1<<bits)-1;
        require((pending&mask)==mask);
        bits=0;
    }
    private void scan(){
        int count=next();
        require(planes[0]!=null&&(count==1||count==2));
        var order=new Plane[count];
        int blocks=0;
        for(int i=0;i<count;i++){
            int id=next(),tables=next();
            var plane=planes[0].id==id?planes[0]:planes[1];
            require(plane.id==id&&!plane.done&&(tables&~0x11)==0);
            plane.dc=dc[tables>>4];
            plane.ac=ac[tables&15];
            require(plane.dc!=null&&plane.ac!=null&&quantizers[plane.table]!=null);
            plane.done=true;
            blocks+=plane.h*plane.v;
            order[i]=plane;
        }
        require(next()==0&&next()==63&&next()==0&&pos==end);
        end=input.length;
        boolean single=count==1;
        require(single||blocks<=10);
        int nx=(width*(single?order[0].h:1)+8*maxH-1)/(8*maxH);
        int ny=(height*(single?order[0].v:1)+8*maxV-1)/(8*maxV);
        int mcu=0,restart=0;
        for(int y=0;y<ny;y++)for(int x=0;x<nx;x++){
            if(interval>0&&mcu>0&&mcu%interval==0){
                align();
                require(marker()==0xd0+(restart++&7));
                for(var plane:order)plane.prediction=0;
            }
            for(var plane:order){
                int h=single?1:plane.h,v=single?1:plane.v;
                for(int row=0;row<v;row++)for(int col=0;col<h;col++)
                    block(plane,8*(x*h+col),8*(y*v+row));
            }
            mcu++;
        }
        align();
    }
    private void block(Plane p,int left,int top){
        int[] q=quantizers[p.table];
        Arrays.fill(coefficients,0);
        p.prediction+=amplitude(symbol(p.dc));
        require(Math.abs(p.prediction)<=2047);
        coefficients[0]=p.prediction*q[0];
        boolean constant=true;
        for(int index=1;index<64;){
            int token=symbol(p.ac);
            if(token==0)break;
            if(token==240){index+=16;require(index<=64);continue;}
            index+=token>>4;
            require(index<64);
            coefficients[ORDER[index]]=q[index]*amplitude(token&15);
            constant=false;
            index++;
        }
        if(constant){
            // A DC-only block has one value even after upsampling.
            write(p,left,top,8,coefficients[0]/8+128);
            return;
        }
        for(int row=0;row<64;row+=8)for(int x=0;x<8;x++){
            double sum=0;
            for(int u=0;u<8;u++)sum+=coefficients[row+u]*BASIS[x*8+u];
            rows[row+x]=sum;
        }
        // Associate each destination pixel centre with a source sample.
        // Clipping at the final row/column discards padding in a partial MCU.
        for(int y=0;y<8;y++)for(int x=0;x<8;x++){
            double sum=128;
            for(int v=0;v<8;v++)sum+=rows[8*v+x]*BASIS[y*8+v];
            write(p,left+x,top+y,1,sum);
        }
    }
    private void write(Plane p,int left,int top,int side,double value){
        byte sample=(byte)Math.clamp(Math.round(value),0,255);
        int right=Math.min(width,boundary(left+side,maxH,p.h));
        int bottom=Math.min(height,boundary(top+side,maxV,p.v));
        for(int j=boundary(top,maxV,p.v);j<bottom;j++)
            for(int i=boundary(left,maxH,p.h);i<right;i++)output[2*(j*width+i)+p.index]=sample;
    }
    // First output column with floor((x + 1/2) * factor / largest) >= index.
    private static int boundary(int index,int largest,int factor){return (2*index*largest+factor-1)/(2*factor);}
    private static int[] order(){
        int[] result=new int[64];
        int n=0;
        for(int diagonal=0;diagonal<=14;diagonal++)for(int j=0;j<8;j++){
            int y=(diagonal&1)==0?7-j:j,x=diagonal-y;
            if(x>=0&&x<8)result[n++]=8*y+x;
        }
        return result;
    }
    private static double[] basis(){
        var values=new double[64];
        for(int i=0;i<64;i++){
            int x=i/8,k=i%8;
            values[i]=k==0?1/Math.sqrt(8):Math.cos((2*x+1)*k*Math.PI/16)/2;
        }
        return values;
    }
}
