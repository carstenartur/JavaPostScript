package io.github.carstenartur.postscript;

/** Unicode cmap lookup restricted to the 256 byte codes supported by host text. */
final class ByteCmap {
    private ByteCmap(){}
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("invalidfont: cmap");}
    private static int word(byte[] b,int at){
        if(at<0||at>b.length-2)throw invalid();
        return (b[at]&255)*256+(b[at+1]&255);
    }
    private static int wide(byte[] b,int at){
        int value=word(b,at)<<16|word(b,at+2);
        if(value<0)throw invalid();
        return value;
    }
    static void decode(byte[] b,int[] ids){
        if(word(b,0)!=0)throw invalid();
        int count=word(b,2),start=-1;
        if(count>256)throw invalid();
        for(int i=0;i<count;i++){
            int p=4+i*8,platform=word(b,p),encoding=word(b,p+2);
            if(platform!=0&&!(platform==3&&(encoding==1||encoding==10)))continue;
            int at=wide(b,p+4),format=word(b,at);
            if(format==12){start=at;break;}
            if(format==4)start=at;
        }
        if(start<0)throw invalid();
        if(word(b,start)==12){
            int length=wide(b,start+4),groups=wide(b,start+12);
            if(length<16||length>b.length-start||groups>(length-16)/12)throw invalid();
            int previous=-1;
            for(int i=0;i<groups;i++){
                int p=start+16+i*12,from=wide(b,p),to=wide(b,p+4),glyph=wide(b,p+8);
                if(from<=previous||to<from||to>0x10ffff||glyph>65535)throw invalid();
                for(int c=from;c<=to&&c<256;c++)ids[c]=glyph+c-from;
                previous=to;
            }
        }else{
            int length=word(b,start+2),twice=word(b,start+6);
            if(length>b.length-start||twice<2||twice%2!=0||length<16+4*twice)throw invalid();
            int previous=-1;
            for(int j=0;j<twice;j+=2){
                int end=word(b,start+14+j),from=word(b,start+16+twice+j);
                int delta=word(b,start+16+2*twice+j),pos=start+16+3*twice+j,range=word(b,pos);
                if(from<=previous||from>end||range%2!=0)throw invalid();
                for(int c=from;c<=end&&c<256;c++){
                    int address=pos+range+2*(c-from);
                    if(range!=0&&(address<start+16+4*twice||address>start+length-2))throw invalid();
                    int glyph=range==0?c:word(b,address);
                    ids[c]=range!=0&&glyph==0?0:(glyph+delta)&65535;
                }
                previous=end;
            }
        }
    }
}
