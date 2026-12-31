package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.TreeMap;
import java.util.List;

/** Immutable lookup tables built once when composing a CID font. */
final class CMapIndex {
    // Preserve leading zero bytes when a selector is itself a composite code.
    record Base(long code,int width,Interpreter.Name name) {
        Base(Interpreter.Name name){this(-1,0,name);}
        Base offset(long delta){return delta==0?this:new Base(code+delta,width,null);}
        String bytes(){
            char[] bytes=new char[width];
            for(int i=0;i<width;i++)bytes[width-1-i]=(char)((code>>>(8*i))&255);
            return new String(bytes);
        }
    }
    record Range(int length,long first,long last,int cid,int font,boolean notdef,Base base) {
        Range(int length,long first,long last,int cid,int font,boolean notdef){
            this(length,first,last,cid,font,notdef,null);
        }
    }
    record Code(int cid,int font,int end,Base base) {
        Code(int cid,int font,int end){this(cid,font,end,null);}
    }

    private static final class Table {
        private final List<Range> ranges;
        Table(List<Range> input,Runnable tick) {
            // Resolve overlaps once in declaration order. A derived CMap may
            // replace just part of an inherited range, leaving both tails live.
            var entries=new TreeMap<Long,Range>();
            for(var next:input){
                var previous=entries.floorEntry(next.first());
                if(previous!=null&&previous.getValue().last()>=next.first()){
                    var r=previous.getValue();
                    entries.remove(r.first());
                    if(r.first()<next.first())entries.put(r.first(),part(r,r.first(),next.first()-1));
                    if(r.last()>next.last())entries.put(next.last()+1,part(r,next.last()+1,r.last()));
                }
                for(var entry=entries.ceilingEntry(next.first());entry!=null&&entry.getKey()<=next.last();
                        entry=entries.ceilingEntry(next.first())){
                    tick.run();
                    var r=entry.getValue();
                    entries.remove(entry.getKey());
                    if(r.last()>next.last())entries.put(next.last()+1,part(r,next.last()+1,r.last()));
                }
                entries.put(next.first(),next);
            }
            ranges=List.copyOf(entries.values());
        }
        private static Range part(Range r,long first,long last){
            int cid=r.notdef()||r.cid()<0?r.cid():Math.toIntExact(r.cid()+first-r.first());
            return new Range(r.length(),first,last,cid,r.font(),r.notdef(),
                    r.base()==null?null:r.base().offset(first-r.first()));
        }
        Range find(long code,Runnable tick) {
            int low=0,high=ranges.size()-1;
            while(low<=high){
                tick.run();
                int mid=(low+high)>>>1;
                var r=ranges.get(mid);
                if(code<r.first())high=mid-1;
                else if(code>r.last())low=mid+1;
                else return r;
            }
            return null;
        }
    }

    private record Width(Table space,Table normal,Table fallback) {}
    private final Width[] widths=new Width[4];
    private final List<Range> spaces;
    List<Range> spaces(){return spaces;}
    boolean covers(int width,long first,long last,Runnable tick){
        Width w=widths[width-1];
        if(w==null)return false;
        while(first<=last){
            var range=w.space.find(first,tick);
            if(range==null)return false;
            first=range.last()+1;
        }
        return true;
    }
    CMapIndex(List<Range> spaces,List<Range> mappings,Runnable tick){
        this.spaces=List.copyOf(spaces);
        for(int n=1;n<=4;n++){
            var bounds=new ArrayList<Range>();
            var normal=new ArrayList<Range>();
            var fallback=new ArrayList<Range>();
            for(var r:spaces)if(r.length()==n){tick.run();bounds.add(r);}
            if(bounds.isEmpty())continue;
            for(var r:mappings)if(r.length()==n){tick.run();(r.notdef()?fallback:normal).add(r);}
            widths[n-1]=new Width(new Table(bounds,tick),new Table(normal,tick),new Table(fallback,tick));
        }
    }
    Code fallback(String text,int start,int end,Runnable tick){
        long value=0;
        for(int i=start;i<end;i++)value=value*256+(text.charAt(i)&255);
        return fallback(widths[end-start-1],value,end,tick);
    }
    private static Code fallback(Width w,long value,int end,Runnable tick){
        var r=w.fallback.find(value,tick);
        return r==null?new Code(0,0,end):new Code(r.cid(),r.font(),end);
    }
    Code decode(String text,int start,Runnable tick){
        long value=0;
        for(int i=0;i<4&&start+i<text.length();i++){
            value=(value<<8)|(text.charAt(start+i)&255);
            Width w=widths[i];
            if(w==null||w.space.find(value,tick)==null)continue;
            int end=start+i+1;
            var r=w.normal.find(value,tick);
            if(r!=null&&r.base()!=null)return new Code(-1,r.font(),end,r.base().offset(value-r.first()));
            if(r!=null)return new Code(r.cid()+(int)(value-r.first()),r.font(),end);
            return fallback(w,value,end,tick);
        }
        throw new IllegalArgumentException("rangecheck: CMap code");
    }
}
