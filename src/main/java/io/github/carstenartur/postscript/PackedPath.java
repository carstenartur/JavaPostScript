package io.github.carstenartur.postscript;

import java.util.AbstractList;
import java.util.List;
import java.util.RandomAccess;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/**
 * Immutable experimental primitive representation of a path.
 *
 * PLRM §4.4.1 defines the subpath and segment semantics. This storage layout is private to the
 * renderer and differs from encoded user paths (§4.6.2).
 */
final class PackedPath extends AbstractList<Segment> implements RandomAccess {
    private final byte[] kinds;
    private final int[] offsets;
    private final double[] coordinates;
    private PackedPath(byte[] kinds,int[] offsets,double[] coordinates){
        this.kinds=kinds;this.offsets=offsets;this.coordinates=coordinates;
    }
    static final class Builder implements PathSink {
        private byte[] kinds=new byte[16];
        private int[] offsets=new int[16];
        private double[] coordinates=new double[32];
        private int size,used;
        private void append(byte kind,int count){
            if(size==kinds.length){
                int capacity=Math.multiplyExact(size,2);
                kinds=java.util.Arrays.copyOf(kinds,capacity);
                offsets=java.util.Arrays.copyOf(offsets,capacity);
            }
            int required=Math.addExact(used,count);
            if(required>coordinates.length)
                coordinates=java.util.Arrays.copyOf(coordinates,Math.max(required,Math.multiplyExact(coordinates.length,2)));
            kinds[size]=kind;offsets[size++]=used;
        }
        void moveTo(double x,double y){
            if(size>0&&kinds[size-1]==0){coordinates[used-2]=x;coordinates[used-1]=y;}
            else move(x,y);
        }
        public void move(double x,double y){append((byte)0,2);coordinates[used++]=x;coordinates[used++]=y;}
        public void line(double x,double y){append((byte)1,2);coordinates[used++]=x;coordinates[used++]=y;}
        public void curve(double x1,double y1,double x2,double y2,double x3,double y3){
            append((byte)2,6);
            coordinates[used++]=x1;coordinates[used++]=y1;coordinates[used++]=x2;coordinates[used++]=y2;coordinates[used++]=x3;coordinates[used++]=y3;
        }
        public void close(){append((byte)3,0);}
        int size(){return size;}
        void truncate(int length){
            if(length<size){used=offsets[length];size=length;}
        }
        boolean endsInClose(){return size>0&&kinds[size-1]==3;}
        void clear(){
            if(kinds.length>4096){kinds=new byte[16];offsets=new int[16];}
            if(coordinates.length>24576)coordinates=new double[32];
            size=0;used=0;
        }
        PackedPath snapshot(){
            return new PackedPath(java.util.Arrays.copyOf(kinds,size),java.util.Arrays.copyOf(offsets,size),java.util.Arrays.copyOf(coordinates,used));
        }
    }
    PackedPath(List<Segment> source){
        kinds=new byte[source.size()];
        offsets=new int[source.size()];
        int count=0;
        for(Segment segment:source)count=Math.addExact(count,segment instanceof Curve?6:segment instanceof Close?0:2);
        coordinates=new double[count];
        int i=0,p=0;
        for(Segment segment:source){
            offsets[i]=p;
            switch(segment){
                case Move m -> {kinds[i]=0;put(p,m.point());p+=2;}
                case Line l -> {kinds[i]=1;put(p,l.point());p+=2;}
                case Curve c -> {kinds[i]=2;put(p,c.first());put(p+2,c.second());put(p+4,c.end());p+=6;}
                case Close ignored -> kinds[i]=3;
            }
            i++;
        }
    }
    private void put(int p,Point point){coordinates[p]=point.x();coordinates[p+1]=point.y();}
    private Point point(int p){return new Point(coordinates[p],coordinates[p+1]);}
    void traverse(PathSink sink){
        for(int i=0;i<kinds.length;i++){
            int p=offsets[i];
            switch(kinds[i]){
                case 0 -> sink.move(coordinates[p],coordinates[p+1]);
                case 1 -> sink.line(coordinates[p],coordinates[p+1]);
                case 2 -> sink.curve(coordinates[p],coordinates[p+1],coordinates[p+2],coordinates[p+3],coordinates[p+4],coordinates[p+5]);
                case 3 -> sink.close();
                default -> throw new AssertionError("invalid path kind");
            }
        }
    }
    @Override public int size(){return kinds.length;}
    @Override public Segment get(int index){
        int p=offsets[index];
        return switch(kinds[index]){
            case 0 -> new Move(point(p));
            case 1 -> new Line(point(p));
            case 2 -> new Curve(point(p),point(p+2),point(p+4));
            case 3 -> new Close();
            default -> throw new AssertionError("invalid path kind");
        };
    }
}
