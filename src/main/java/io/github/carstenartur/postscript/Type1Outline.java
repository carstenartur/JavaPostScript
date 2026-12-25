package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/** Basic Type 1 outline interpreter; unsupported operators fail explicitly. */
final class Type1Outline {
    record Glyph(Point advance,List<Segment> path) {Glyph {path=List.copyOf(path);}}
    private final double[] stack=new double[24];
    private int size;
    private double x,y,sx,sy,wx,wy;
    private boolean metrics,open;
    private final List<Segment> path=new ArrayList<>();
    private int remaining;
    private List<byte[]> subrs;
    static Glyph decode(byte[] bytes,int limit){return decode(bytes,List.of(),limit);}
    static Glyph decode(byte[] bytes,List<byte[]> subrs,int limit){
        var interpreter=new Type1Outline();
        interpreter.remaining=limit;interpreter.subrs=subrs;
        interpreter.run(bytes,0);
        return new Glyph(new Point(interpreter.wx,interpreter.wy),interpreter.path);
    }
    private void require(int n){if(size!=n)throw new IllegalArgumentException("charstring operands");}
    private Point point(){return new Point(x,y);}
    private void move(double dx,double dy){x+=dx;y+=dy;sx=x;sy=y;open=true;path.add(new Move(point()));}
    private void line(double dx,double dy){if(!open)throw new IllegalArgumentException("charstring path");x+=dx;y+=dy;path.add(new Line(point()));}
    private void curve(double a,double b,double c,double d,double e,double f){
        if(!open)throw new IllegalArgumentException("charstring path");
        x+=a;y+=b;Point first=point();x+=c;y+=d;Point second=point();x+=e;y+=f;path.add(new Curve(first,second,point()));
    }
    private void run(byte[] bytes,int depth){
        if(depth>=10||bytes.length>remaining)throw new IllegalArgumentException("charstring limit");
        remaining-=bytes.length;
        var reader=new Type1CharStringReader(bytes,bytes.length);
        for(var t=reader.next();t!=null;t=reader.next()){
            if(t.number()){if(size==stack.length)throw new IllegalArgumentException("charstring stack");stack[size++]=t.value();continue;}
            switch(t.value()){
                case 13 -> {require(2);x=stack[0];y=0;wx=stack[1];metrics=true;}
                case 0x0c07 -> {require(4);x=stack[0];y=stack[1];wx=stack[2];wy=stack[3];metrics=true;}
                case 21 -> {require(2);move(stack[0],stack[1]);}
                case 22 -> {require(1);move(stack[0],0);}
                case 4 -> {require(1);move(0,stack[0]);}
                case 5 -> {require(2);line(stack[0],stack[1]);}
                case 6 -> {require(1);line(stack[0],0);}
                case 7 -> {require(1);line(0,stack[0]);}
                case 8 -> {require(6);curve(stack[0],stack[1],stack[2],stack[3],stack[4],stack[5]);}
                case 30 -> {require(4);curve(0,stack[0],stack[1],stack[2],stack[3],0);}
                case 31 -> {require(4);curve(stack[0],0,stack[1],stack[2],0,stack[3]);}
                case 9 -> {require(0);if(!open)throw new IllegalArgumentException("charstring path");path.add(new Close());x=sx;y=sy;open=false;}
                case 1,3 -> require(2);
                case 10 -> {
                    if(size==0)throw new IllegalArgumentException("charstring operands");
                    double index=stack[--size];
                    if(index!=Math.rint(index)||index<0||index>=subrs.size())throw new IllegalArgumentException("charstring subroutine index");
                    run(subrs.get((int)index),depth+1);continue;
                }
                case 11 -> {if(depth==0)throw new IllegalArgumentException("charstring return");return;}
                case 0x0c0c -> {
                    if(size<2||stack[size-1]==0)throw new IllegalArgumentException("charstring div");
                    stack[size-2]/=stack[size-1];size--;continue;
                }
                case 14 -> {require(0);if(depth!=0||!metrics)throw new IllegalArgumentException("charstring metrics");return;}
                default -> throw new IllegalArgumentException("unsupported charstring operator: "+t.value());
            }
            size=0;
        }
        throw new IllegalArgumentException(depth==0?"missing charstring endchar":"missing charstring return");
    }
}
