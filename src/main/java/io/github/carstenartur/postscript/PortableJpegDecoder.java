package io.github.carstenartur.postscript;

import java.util.Arrays;

/** Sequential, single-scan 8-bit Huffman JPEG decoding without java.desktop.
 *  Independent implementation of baseline entropy decoding and separable IDCT.
 *  Progressive, arithmetic-coded and multi-scan JPEGs are rejected. */
public final class PortableJpegDecoder implements DctDecoder {
    private static final int[] ZIGZAG={0,1,8,16,9,2,3,10,17,24,32,25,18,11,4,5,
        12,19,26,33,40,48,41,34,27,20,13,6,7,14,21,28,35,42,49,56,57,50,43,36,29,22,
        15,23,30,37,44,51,58,59,52,45,38,31,39,46,53,60,61,54,47,55,62,63};
    private static final double[][] BASIS=basis();
    private static double[][] basis(){
        var values=new double[8][8];
        for(int x=0;x<8;x++)for(int k=0;k<8;k++)values[x][k]=(k==0?1/Math.sqrt(2):1)*Math.cos((2*x+1)*k*Math.PI/16)/2;
        return values;
    }
    private static IllegalArgumentException malformed(){return new IllegalArgumentException("ioerror: malformed baseline JPEG");}
    @Override public byte[] decode(byte[] jpeg,int width,int height,int components,int colorTransform){
        if(width<1||height<1||(components!=1&&components!=3&&components!=4)||(long)width*height*components>1_000_000||jpeg.length>1_000_000)
            throw new IllegalArgumentException("limitcheck: portable JPEG");
        return new Scan(jpeg,width,height,components,colorTransform).decode();
    }
    private static final class Huffman {
        private final int[] first=new int[17], count=new int[17], offset=new int[17], symbols;
        Huffman(int[] lengths,int[] symbols){
            this.symbols=symbols;int code=0,index=0;
            for(int len=1;len<=16;len++){
                first[len]=code;count[len]=lengths[len-1];offset[len]=index;
                code+=count[len];index+=count[len];if(code>(1<<len))throw malformed();code*=2;
            }
        }
        int read(Scan s){
            int code=0;
            for(int len=1;len<=16;len++){code=code*2+s.bit();int at=code-first[len];if(at>=0&&at<count[len])return symbols[offset[len]+at];}
            throw malformed();
        }
    }
    private static final class Component {
        int id,h,v,quant,dc,ac,predictor,stride,rows,validWidth,validHeight;
        byte[] plane;
    }
    private static final class Scan {
        private final byte[] jpeg;
        private final int width,height,components,transform;
        private final int[][] quant=new int[4][];
        private final Huffman[][] tables=new Huffman[2][4];
        private Component[] frame;
        private int p,maxH,maxV,adobe=-1,restart,bitBuffer,bits;
        Scan(byte[] jpeg,int width,int height,int components,int transform){this.jpeg=jpeg;this.width=width;this.height=height;this.components=components;this.transform=transform;}
        int next(){if(p>=jpeg.length)throw malformed();return Byte.toUnsignedInt(jpeg[p++]);}
        int word(){return next()*256+next();}
        int marker(){if(next()!=255)throw malformed();int mark;do{mark=next();}while(mark==255);return mark;}
        int bit(){
            if(bits==0){bitBuffer=next();if(bitBuffer==255&&next()!=0)throw malformed();bits=8;}
            return (bitBuffer>>--bits)&1;
        }
        int receive(int size){
            if(size==0)return 0;int value=0;
            for(int i=0;i<size;i++)value=value*2+bit();
            return value<(1<<(size-1))?value+1-(1<<size):value;
        }
        byte[] decode(){
            if(word()!=0xffd8)throw malformed();
            while(true){
                int mark=marker();
                if(mark==217)throw malformed();
                int length=word()-2;if(length<0||length>jpeg.length-p)throw malformed();int end=p+length;
                switch(mark){
                    case 192 -> frame(end);
                    case 196 -> huffman(end);
                    case 219 -> quantization(end);
                    case 221 -> {if(length!=2)throw malformed();restart=word();}
                    case 238 -> {if(length>=12&&jpeg[p]=='A'&&jpeg[p+1]=='d'&&jpeg[p+2]=='o'&&jpeg[p+3]=='b'&&jpeg[p+4]=='e')adobe=Byte.toUnsignedInt(jpeg[p+11]);p=end;}
                    case 218 -> {return scan(end);}
                    default -> {if(mark>=193&&mark<=207)throw new IllegalArgumentException("unsupported: non-baseline JPEG");p=end;}
                }
                if(p!=end)throw malformed();
            }
        }
        void frame(int end){
            if(frame!=null||end-p!=6+3*components||next()!=8||word()!=height||word()!=width||next()!=components)throw malformed();
            frame=new Component[components];int blocks=0;
            for(int i=0;i<components;i++){
                var c=new Component();frame[i]=c;c.id=next();int sampling=next();c.h=sampling>>4;c.v=sampling&15;c.quant=next();
                if(c.h<1||c.h>4||c.v<1||c.v>4||c.quant>3)throw malformed();
                for(int j=0;j<i;j++)if(frame[j].id==c.id)throw malformed();
                maxH=Math.max(maxH,c.h);maxV=Math.max(maxV,c.v);blocks+=c.h*c.v;
            }
            if(blocks>10)throw malformed();
            if(components==1){maxH=maxV=1;frame[0].h=frame[0].v=1;}
        }
        void quantization(int end){
            while(p<end){
                int table=next();if(table>3||end-p<64)throw malformed();int[] q=new int[64];
                for(int i=0;i<64;i++){int v=next();if(v==0)throw malformed();q[ZIGZAG[i]]=v;}quant[table]=q;
            }
        }
        void huffman(int end){
            while(p<end){
                if(end-p<17)throw malformed();int table=next(),kind=table>>4,id=table&15;if(kind>1||id>3)throw malformed();
                int[] lengths=new int[16];int total=0;for(int i=0;i<16;i++){lengths[i]=next();total+=lengths[i];}
                if(total==0||total>256||total>end-p)throw malformed();
                int[] symbols=new int[total];for(int i=0;i<total;i++)symbols[i]=next();
                tables[kind][id]=new Huffman(lengths,symbols);
            }
        }
        byte[] scan(int end){
            if(frame==null||end-p!=4+2*components||next()!=components)throw new IllegalArgumentException("unsupported: multi-scan JPEG");
            Component[] order=new Component[components];
            for(int i=0;i<components;i++){
                int id=next(),select=next();Component c=null;
                for(var item:frame)if(item.id==id)c=item;
                if(c==null||select>>4>3||(select&15)>3)throw malformed();
                for(int j=0;j<i;j++)if(order[j]==c)throw malformed();
                order[i]=c;c.dc=select>>4;c.ac=select&15;
                if(tables[0][c.dc]==null||tables[1][c.ac]==null||quant[c.quant]==null)throw malformed();
            }
            if(next()!=0||next()!=63||next()!=0||p!=end)throw malformed();
            int mx=(width+8*maxH-1)/(8*maxH),my=(height+8*maxV-1)/(8*maxV);
            long allocated=0;
            for(var c:frame){
                c.stride=mx*c.h*8;c.rows=my*c.v*8;
                if((allocated+=(long)c.stride*c.rows)>4_000_000)throw new IllegalArgumentException("limitcheck: JPEG plane");
                c.plane=new byte[c.stride*c.rows];c.validWidth=(width*c.h+maxH-1)/maxH;c.validHeight=(height*c.v+maxV-1)/maxV;
            }
            int[] block=new int[64];double[] tmp=new double[64];int count=0,rst=0;
            for(int y=0;y<my;y++)for(int x=0;x<mx;x++){
                if(restart>0&&count==restart){
                    bits=0;if(marker()!=208+(rst++&7))throw malformed();count=0;for(var c:frame)c.predictor=0;
                }
                for(var c:order)for(int by=0;by<c.v;by++)for(int bx=0;bx<c.h;bx++){
                    coefficients(c,block);idct(c,block,tmp,(x*c.h+bx)*8,(y*c.v+by)*8);
                }
                count++;
            }
            bits=0;if(marker()!=217)throw new IllegalArgumentException("unsupported: multi-scan JPEG");
            return output();
        }
        void coefficients(Component c,int[] block){
            Arrays.fill(block,0);int size=tables[0][c.dc].read(this);if(size>11)throw malformed();
            c.predictor+=receive(size);if(Math.abs(c.predictor)>32768)throw malformed();int[] q=quant[c.quant];block[0]=c.predictor*q[0];
            int i=1;
            while(i<64){
                int value=tables[1][c.ac].read(this),run=value>>4;size=value&15;
                if(size==0){if(run==0)break;if(run!=15||i+16>64)throw malformed();i+=16;continue;}
                i+=run;if(i>=64||size>10)throw malformed();int at=ZIGZAG[i++];block[at]=receive(size)*q[at];
            }
        }
        void idct(Component c,int[] block,double[] tmp,int x,int y){
            for(int row=0;row<8;row++)for(int i=0;i<8;i++){
                double sum=0;for(int k=0;k<8;k++)sum+=block[row*8+k]*BASIS[i][k];tmp[row*8+i]=sum;
            }
            for(int j=0;j<8;j++)for(int i=0;i<8;i++){
                double sum=128;for(int k=0;k<8;k++)sum+=tmp[k*8+i]*BASIS[j][k];c.plane[(y+j)*c.stride+x+i]=sample(sum);
            }
        }
        double component(Component c,int x,int y){
            double u=Math.clamp((x+.5)*c.h/maxH-.5,0,c.validWidth-1),v=Math.clamp((y+.5)*c.v/maxV-.5,0,c.validHeight-1);
            int i=(int)u,j=(int)v,k=Math.min(i+1,c.validWidth-1),l=Math.min(j+1,c.validHeight-1);double a=u-i,b=v-j;
            return (1-b)*((1-a)*unsigned(c,i,j)+a*unsigned(c,k,j))+b*((1-a)*unsigned(c,i,l)+a*unsigned(c,k,l));
        }
        int unsigned(Component c,int x,int y){return Byte.toUnsignedInt(c.plane[y*c.stride+x]);}
        byte[] output(){
            byte[] out=new byte[width*height*components];int at=0;
            boolean rgb=components==3&&(transform==1||transform<0&&adobe!=0&&!(frame[0].id=='R'&&frame[1].id=='G'&&frame[2].id=='B'));
            boolean ycck=components==4&&(adobe==2||adobe<0&&transform==1);
            for(int y=0;y<height;y++)for(int x=0;x<width;x++){
                if(rgb||ycck){
                    double l=component(frame[0],x,y),cb=component(frame[1],x,y)-128,cr=component(frame[2],x,y)-128;
                    byte r=sample(l+1.402*cr),g=sample(l-.344136*cb-.714136*cr),b=sample(l+1.772*cb);
                    out[at++]=ycck?(byte)(255-Byte.toUnsignedInt(r)):r;out[at++]=ycck?(byte)(255-Byte.toUnsignedInt(g)):g;out[at++]=ycck?(byte)(255-Byte.toUnsignedInt(b)):b;
                    if(ycck)out[at++]=sample(component(frame[3],x,y));
                }else for(var c:frame)out[at++]=sample(component(c,x,y));
            }
            return out;
        }
    }
    private static byte sample(double v){return (byte)Math.clamp(Math.round(v),0,255);}
}
