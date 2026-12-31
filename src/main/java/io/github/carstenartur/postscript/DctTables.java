package io.github.carstenartur.postscript;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;

import static io.github.carstenartur.postscript.Interpreter.error;

/** ITU-T T.81 Annex B. Supply missing baseline table definitions before the first scan. */
final class DctTables implements DctDecoder {
    private final DctDecoder codec;
    private final int[][] quant,codes;
    private final int limit;

    DctTables(DctDecoder codec,int[][] quant,int[][] codes,int limit){
        this.codec=codec;
        this.quant=quant;
        this.codes=codes;
        this.limit=limit;
    }

    private static IllegalArgumentException malformed(){return error("ioerror: malformed DCT tables");}

    private static void supply(ByteArrayOutputStream out,int[][] entries,int index,int[] data){
        if(entries[index]!=null){
            // A table in the stream overrides a dictionary entry.
            if(entries[index].length!=0&&!Arrays.equals(entries[index],data))throw malformed();
            return;
        }
        entries[index]=data;
        int length=3+data.length;
        out.write(255);
        out.write(index<4?219:196);
        out.write(length>>>8);
        out.write(length);
        out.write(index<4?index:index<8?index-4:16+index-8);
        for(int value:data)out.write(value);
    }

    private static void definitions(byte[] data,int pos,int end,boolean huffman,int[][] entries){
        while(pos<end){
            int id=data[pos++]&255;
            if((id&15)>3||id>19)throw malformed();
            entries[(huffman?4+(id>>>4)*4:0)+(id&15)]=new int[0];
            if(huffman){
                if(end-pos<16)throw malformed();
                int count=0;
                for(int i=0;i<16;i++)count+=data[pos++]&255;
                pos+=count;
            }else pos+=(id<16?64:128);
            if(pos>end)throw malformed();
        }
    }

    @Override public byte[] decode(byte[] jpeg,int width,int height,int colors,int transform){
        int[][] entries=new int[12][];
        int[] component=new int[256];
        Arrays.fill(component,-1);
        var extra=new ByteArrayOutputStream();
        int scan=-1;
        for(int pos=2;pos<jpeg.length;){
            if((jpeg[pos++]&255)!=255)throw malformed();
            while(pos<jpeg.length&&jpeg[pos]==-1)pos++;
            if(jpeg.length-pos<3)throw malformed();
            int marker=jpeg[pos++]&255;
            if(marker==1)continue;
            int length=(jpeg[pos]&255)*256+(jpeg[pos+1]&255);
            if(length<2||length>jpeg.length-pos)throw malformed();
            int end=pos+length;
            pos+=2;
            if(marker==219||marker==196)definitions(jpeg,pos,end,marker==196,entries);
            if(marker==192||marker==193||marker==194){
                if(end-pos!=6+3*colors)throw malformed();
                for(int i=0;i<colors;i++){
                    int id=jpeg[pos+6+i*3]&255;
                    if(component[id]>=0)throw malformed();
                    component[id]=i;
                }
                // Read the selectors after all in-stream definitions before SOS.
                scan=pos;
            }
            if(marker==218){
                if(scan<0||end-pos<4||end-pos!=4+2*(jpeg[pos]&255))throw malformed();
                for(int i=0;i<colors;i++){
                    int id=jpeg[scan+8+3*i]&255;
                    if(id>3)throw malformed();
                    if(quant.length>0&&entries[id]==null&&i>=quant.length&&quant.length!=1)throw malformed();
                    if(quant.length!=0&&(quant.length==1||i<quant.length))
                        supply(extra,entries,id,quant[quant.length==1?0:i]);
                }
                for(int i=0;i<(jpeg[pos]&255)&&codes.length!=0;i++){
                    int channel=component[jpeg[pos+1+2*i]&255];
                    int ids=jpeg[pos+2+2*i]&255;
                    if(channel<0||(ids&15)>3||ids>63)throw malformed();
                    for(int kind=0;kind<2;kind++){
                        int id=kind==0?4+(ids>>>4):8+(ids&15);
                        if(entries[id]!=null&&entries[id].length==0)continue;
                        int index=channel*2+kind;
                        if(index>=codes.length)throw malformed();
                        supply(extra,entries,id,codes[index]);
                    }
                }
                if(extra.size()==0)return codec.decode(jpeg,width,height,colors,transform);
                if(extra.size()>limit-jpeg.length)throw error("limitcheck: DCT table input");
                int split=pos-4;
                byte[] complete=new byte[jpeg.length+extra.size()];
                System.arraycopy(jpeg,0,complete,0,split);
                System.arraycopy(extra.toByteArray(),0,complete,split,extra.size());
                System.arraycopy(jpeg,split,complete,split+extra.size(),jpeg.length-split);
                return codec.decode(complete,width,height,colors,transform);
            }
            pos=end;
        }
        throw malformed();
    }
}
