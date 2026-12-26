package io.github.carstenartur.postscript;
import io.github.carstenartur.document.font.VariationStore;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/** Bounded CFF1 Type 2 outlines from explicitly embedded OpenType data.
 * Coordinates are unhinted. Charstrings cannot invoke the PostScript VM. */
final class CffOutline {
    private final byte[] data;
    private final boolean cff2;
    private final VariationStore store;
    private final Index chars,global;
    private final Index[] local;
    private final int[] fd;
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("invalidfont: CFF data");}
    private record Index(int[] offsets,int end){
        int size(){return offsets.length-1;}
    }
    CffOutline(byte[] sfnt,int offset,int size,int glyphCount,int units,boolean cff2,double[] coordinates){
        this.cff2=cff2;
        data=java.util.Arrays.copyOfRange(sfnt,offset,offset+size);
        Map<Integer,List<Double>> dict;
        if(cff2){
            if(u(0)!=2||u(1)!=0||u(2)!=5)throw invalid();
            int end=5+u16(3);
            dict=dict(5,end);
            global=index(end);
            if(dict.containsKey(24)){
                int at=required(dict,24),length=u16(at);
                if(length>data.length-at-2)throw invalid();
                store=new VariationStore(java.util.Arrays.copyOfRange(data,at+2,at+2+length),coordinates,false);
            }else store=null;
        }else{
            if(data.length<4||u(0)!=1||u(2)<4||u(2)>data.length)throw invalid();
            Index names=index(u(2)),top=index(names.end),strings=index(top.end);global=index(strings.end);
            if(top.size()!=1)throw invalid();
            dict=dict(top.offsets[0],top.offsets[1]);
            store=null;
        }
        validateMatrix(dict,1.0/units);
        chars=index(required(dict,17));
        if(chars.size()!=glyphCount)throw invalid();
        fd=new int[glyphCount];
        if(dict.containsKey(1236)||dict.containsKey(1237)){
            Index fonts=index(required(dict,1236));if(fonts.size()<1||fonts.size()>256)throw invalid();
            local=new Index[fonts.size()];
            for(int i=0;i<local.length;i++){var face=dict(fonts.offsets[i],fonts.offsets[i+1]);validateMatrix(face,1);local[i]=local(face);}
            if(cff2&&fonts.size()==1&&!dict.containsKey(1237))return;
            int at=required(dict,1237),format=u(at++);
            if(format==0){for(int i=0;i<fd.length;i++)fd[i]=u(at++);}
            else if(cff2&&format==4){
                int ranges=i32(at);at+=4;
                if(ranges<1||ranges>glyphCount||i32(at)!=0)throw invalid();
                at+=4;
                int start=0;
                for(int r=0;r<ranges;r++){
                    int face=u16(at),end=i32(at+2);at+=6;
                    if(end<=start||end>glyphCount)throw invalid();
                    java.util.Arrays.fill(fd,start,end,face);start=end;
                }
                if(start!=glyphCount)throw invalid();
            }
            else if(format==3){
                int ranges=u16(at);at+=2;if(ranges<1||ranges>glyphCount)throw invalid();
                int start=u16(at);at+=2;if(start!=0)throw invalid();
                for(int r=0;r<ranges;r++){int face=u(at++),end=u16(at);at+=2;if(end<=start||end>glyphCount)throw invalid();java.util.Arrays.fill(fd,start,end,face);start=end;}
                if(start!=glyphCount)throw invalid();
            }else throw invalid();
            for(int face:fd)if(face>=local.length)throw invalid();
        }else local=new Index[]{local(dict)};
    }
    private int u(int at){if(at<0||at>=data.length)throw invalid();return data[at]&255;}
    private int u16(int at){return u(at)*256+u(at+1);}
    private int i32(int at){return u(at)*0x1000000+u(at+1)*0x10000+u(at+2)*256+u(at+3);}
    private int integer(double value){if(!Double.isFinite(value)||!PsNumbers.integral(value)||value<Integer.MIN_VALUE||value>Integer.MAX_VALUE)throw invalid();return (int)value;}
    private Index index(int pos){
        int count=cff2?i32(pos):u16(pos);pos+=cff2?4:2;if(count<0||count>65535)throw invalid();if(count==0)return new Index(new int[]{pos},pos);
        int width=u(pos++);if(width<1||width>4||pos+(long)(count+1)*width>data.length)throw invalid();
        int base=pos+(count+1)*width-1;int[] offsets=new int[count+1];
        for(int i=0;i<=count;i++){long v=0;for(int j=0;j<width;j++)v=v*256+u(pos++);if(v<1||v+base>data.length||i==0&&v!=1)throw invalid();offsets[i]=(int)(v+base);if(i>0&&offsets[i]<offsets[i-1])throw invalid();}
        return new Index(offsets,offsets[count]);
    }
    private static void validateMatrix(Map<Integer,List<Double>> dict,double scale){
        var m=dict.get(1207);if(m==null)return;
        if(m.size()!=6||Math.abs(m.get(0)-scale)>1e-10||Math.abs(m.get(3)-scale)>1e-10||m.get(1)!=0||m.get(2)!=0||m.get(4)!=0||m.get(5)!=0)
            throw new IllegalArgumentException("invalidfont: unsupported CFF FontMatrix");
    }
    private int required(Map<Integer,List<Double>> dict,int op){var operands=dict.get(op);if(operands==null||operands.size()!=1)throw invalid();return integer(operands.getFirst());}
    private Index local(Map<Integer,List<Double>> dict){
        var priv=dict.get(18);if(priv==null)return new Index(new int[]{0},0);if(priv.size()!=2)throw invalid();
        int size=integer(priv.get(0)),at=integer(priv.get(1));if(size<0||at<0||at>data.length||size>data.length-at)throw invalid();
        var p=dict(at,at+size);return p.containsKey(19)?index(Math.addExact(at,required(p,19))):new Index(new int[]{0},0);
    }
    private Map<Integer,List<Double>> dict(int at,int end){
        var result=new HashMap<Integer,List<Double>>();var stack=new ArrayList<Double>();
        while(at<end){
            int b=u(at++);double n;
            if(b>=32&&b<=246)n=b-139;
            else if(b>=247&&b<=250)n=(b-247)*256+u(at++)+108;
            else if(b>=251&&b<=254)n=-(b-251)*256-u(at++)-108;
            else if(b==28){n=(short)u16(at);at+=2;}
            else if(b==29){n=i32(at);at+=4;}
            else if(b==30){
                var value=new StringBuilder();boolean done=false;
                while(!done&&at<end){int raw=u(at++);for(int nibble:new int[]{raw>>4,raw&15}){
                    if(nibble==15){done=true;break;}
                    if(nibble<10)value.append(nibble);else if(nibble==10)value.append('.');else if(nibble==11)value.append('E');else if(nibble==12)value.append("E-");else if(nibble==14)value.append('-');else throw invalid();
                    if(value.length()>64)throw invalid();
                }}
                if(!done)throw invalid();try{n=Double.parseDouble(value.toString());}catch(NumberFormatException e){throw invalid();}
            }else{
                int op=b==12?1200+u(at++):b;if(at>end)throw invalid();result.put(op,List.copyOf(stack));stack.clear();continue;
            }
            if(at>end||!Double.isFinite(n)||stack.size()>=48)throw invalid();stack.add(n);
        }
        if(!stack.isEmpty())throw invalid();return result;
    }
    List<Segment> glyph(int glyph,int units){
        if(glyph<0||glyph>=chars.size())throw invalid();
        return new Program(units,local[fd[glyph]]).outline(glyph);
    }
    private final class Program {
        private final Index subrs;
        private final int units;
        private final ArrayList<Double> stack=new ArrayList<>();
        private final List<Segment> path=new ArrayList<>();
        private double x,y;
        private boolean open,widthSeen,ended;
        private int stems,work=100000;
        private final double[] transientValues=new double[32];
        private int variationIndex;
        private boolean selected,blended;
        private double[] weights;
        Program(int units,Index subrs){this.units=units;this.subrs=subrs;widthSeen=cff2;}
        void blend(){
            if(!cff2||store==null)throw invalid();
            if(weights==null)weights=store.blendWeights(variationIndex);
            blended=true;
            int count=integer(pop());
            if(count<=0||count>stack.size()/(weights.length+1))throw invalid();
            int start=stack.size()-count*(weights.length+1);
            int next=start+count;
            for(int i=0;i<count;i++){
                double v=get(start+i);
                for(double weight:weights){tick();v+=weight*get(next++);}
                if(!Double.isFinite(v)||Math.abs(v)>1e12)throw invalid();
                stack.set(start+i,v);
            }
            stack.subList(start+count,stack.size()).clear();
        }
        List<Segment> outline(int glyph){run(chars,glyph,0);if(cff2?!stack.isEmpty():!ended)throw invalid();close();return List.copyOf(path);}
        void tick(){if(--work<0||path.size()>20000)throw new IllegalArgumentException("limitcheck: CFF outline");}
        double get(int i){if(i<0||i>=stack.size())throw invalid();return stack.get(i);}
        double pop(){if(stack.isEmpty())throw invalid();return stack.removeLast();}
        void push(double v){if(!Double.isFinite(v)||Math.abs(v)>1e12||stack.size()>=(cff2?513:48))throw invalid();stack.add(v);}
        void width(int expected){if(!widthSeen){if(stack.size()==expected+1)stack.removeFirst();widthSeen=true;}if(stack.size()!=expected)throw invalid();}
        void hints(){if(!widthSeen){if(stack.size()%2!=0)stack.removeFirst();widthSeen=true;}if(stack.size()%2!=0)throw invalid();stems+=stack.size()/2;if(stems>2048)throw invalid();stack.clear();}
        Point pt(double a,double b){if(!Double.isFinite(a)||!Double.isFinite(b)||Math.abs(a)>1e12||Math.abs(b)>1e12)throw invalid();return new Point(a/units,b/units);}
        void close(){if(open){path.add(new Close());open=false;}}
        void move(double a,double b){close();x+=a;y+=b;path.add(new Move(pt(x,y)));open=true;}
        void line(double a,double b){if(!open)throw invalid();x+=a;y+=b;path.add(new Line(pt(x,y)));}
        void curve(double a,double b,double c,double d,double e,double f){if(!open)throw invalid();double p=x+a,q=y+b,r=p+c,s=q+d;x=r+e;y=s+f;path.add(new Curve(pt(p,q),pt(r,s),pt(x,y)));}
        void cubic(int i){curve(get(i),get(i+1),get(i+2),get(i+3),get(i+4),get(i+5));}
        void call(Index index,int depth){int n=integer(pop());int bias=index.size()<1240?107:index.size()<33900?1131:32768;run(index,Math.addExact(n,bias),depth+1);}
        void run(Index index,int glyph,int depth){
            if(depth>16)throw new IllegalArgumentException("limitcheck: CFF subroutine depth");if(glyph<0||glyph>=index.size())throw invalid();
            int at=index.offsets[glyph],end=index.offsets[glyph+1];
            while(at<end&&!ended){
                tick();int op=u(at++);int n=stack.size();
                if(op>=32&&op<=246){push(op-139);continue;}
                if(op>=247&&op<=250){if(at>=end)throw invalid();push((op-247)*256+u(at++)+108);continue;}
                if(op>=251&&op<=254){if(at>=end)throw invalid();push(-(op-251)*256-u(at++)-108);continue;}
                if(op==28){if(end-at<2)throw invalid();push((short)u16(at));at+=2;continue;}
                if(op==255){if(end-at<4)throw invalid();push(i32(at)/65536.0);at+=4;continue;}
                switch(op){
                    case 1,3,18,23->hints();
                    case 19,20->{hints();at+=(stems+7)/8;if(at>end)throw invalid();}
                    case 4->{width(1);move(0,get(0));stack.clear();}
                    case 21->{width(2);move(get(0),get(1));stack.clear();}
                    case 22->{width(1);move(get(0),0);stack.clear();}
                    case 5->{if(n<2||n%2!=0)throw invalid();for(int i=0;i<n;i+=2)line(get(i),get(i+1));stack.clear();}
                    case 6,7->{if(n<1)throw invalid();boolean horizontal=op==6;for(int i=0;i<n;i++){double v=get(i);line(horizontal?v:0,horizontal?0:v);horizontal=!horizontal;}stack.clear();}
                    case 8->{if(n<6||n%6!=0)throw invalid();for(int i=0;i<n;i+=6)cubic(i);stack.clear();}
                    case 24->{if(n<8||(n-2)%6!=0)throw invalid();for(int i=0;i<n-2;i+=6)cubic(i);line(get(n-2),get(n-1));stack.clear();}
                    case 25->{if(n<8||(n-6)%2!=0)throw invalid();for(int i=0;i<n-6;i+=2)line(get(i),get(i+1));cubic(n-6);stack.clear();}
                    case 26,27->{if(n<4||n%4>1)throw invalid();boolean horizontal=op==27;int i=0;double extra=n%4==1?get(i++):0;for(;i<n;i+=4){if(horizontal)curve(get(i),extra,get(i+1),get(i+2),get(i+3),0);else curve(extra,get(i),get(i+1),get(i+2),0,get(i+3));extra=0;}stack.clear();}
                    case 30,31->{if(n<4||n%4>1)throw invalid();boolean horizontal=op==31;for(int i=0;i+3<n;i+=4){double extra=i+5==n?get(i+4):0;if(horizontal)curve(get(i),0,get(i+1),get(i+2),extra,get(i+3));else curve(0,get(i),get(i+1),get(i+2),get(i+3),extra);horizontal=!horizontal;}stack.clear();}
                    case 10->call(subrs,depth);
                    case 29->call(global,depth);
                    case 15->{
                        if(!cff2||store==null||selected||blended||n!=1)throw invalid();
                        selected=true;variationIndex=integer(pop());weights=store.blendWeights(variationIndex);
                    }
                    case 16->blend();
                    case 11->{if(cff2||depth==0)throw invalid();return;}
                    case 14->{if(cff2)throw invalid();width(0);ended=true;close();if(at!=end)throw invalid();}
                    case 12->{if(at>=end)throw invalid();escape(u(at++));}
                    default->throw invalid();
                }
            }
        }
        void escape(int op){
            double a,b;
            switch(op){
                case 3->{b=pop();a=pop();push(a!=0&&b!=0?1:0);}
                case 4->{b=pop();a=pop();push(a!=0||b!=0?1:0);}
                case 5->push(pop()==0?1:0);
                case 9->push(Math.abs(pop()));
                case 10->{b=pop();push(pop()+b);}
                case 11->{b=pop();push(pop()-b);}
                case 12->{b=pop();push(pop()/b);}
                case 14->push(-pop());
                case 15->{b=pop();push(PsNumbers.equal(pop(),b)?1:0);}
                case 18->pop();
                case 20->{int i=integer(pop());if(i<0||i>=32)throw invalid();transientValues[i]=pop();}
                case 21->{int i=integer(pop());if(i<0||i>=32)throw invalid();push(transientValues[i]);}
                case 22->{double v2=pop(),v1=pop(),s2=pop(),s1=pop();push(v1<=v2?s1:s2);}
                case 24->{b=pop();push(pop()*b);}
                case 26->push(Math.sqrt(pop()));
                case 27->push(get(stack.size()-1));
                case 28->{b=pop();a=pop();push(b);push(a);}
                case 29->{int i=Math.max(0,integer(pop()));push(get(Math.max(0,stack.size()-1-i)));}
                case 30->{int j=integer(pop()),n=integer(pop());if(n<0||n>stack.size())throw invalid();java.util.Collections.rotate(stack.subList(stack.size()-n,stack.size()),j);}
                case 34->{if(stack.size()!=7)throw invalid();curve(get(0),0,get(1),get(2),get(3),0);curve(get(4),0,get(5),-get(2),get(6),0);stack.clear();}
                case 35->{if(stack.size()!=13)throw invalid();cubic(0);cubic(6);stack.clear();}
                case 36->{if(stack.size()!=9)throw invalid();curve(get(0),get(1),get(2),get(3),get(4),0);curve(get(5),0,get(6),get(7),get(8),-get(1)-get(3)-get(7));stack.clear();}
                case 37->{if(stack.size()!=11)throw invalid();double dx=0,dy=0;for(int i=0;i<10;i+=2){dx+=get(i);dy+=get(i+1);}cubic(0);curve(get(6),get(7),get(8),get(9),Math.abs(dx)>Math.abs(dy)?get(10):-dx,Math.abs(dx)>Math.abs(dy)?-dy:get(10));stack.clear();}
                default->throw invalid();
            }
        }
    }
}
