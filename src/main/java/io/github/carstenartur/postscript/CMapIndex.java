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

    // PLRM §5.11.4. Each byte must satisfy its own bounds. Keep contiguous
    // ranges indexed, without expanding a four-byte rectangle into rows.
    private static final class Codespace {
        private final Table linear;
        private final List<Range> rectangles=new ArrayList<>();

        Codespace(List<Range> ranges,Runnable tick){
            var intervals=new ArrayList<Range>();
            for(var range:ranges){
                boolean different=false,contiguous=true;
                for(int shift=8*(range.length()-1);shift>=0;shift-=8){
                    int low=octet(range.first(),shift),high=octet(range.last(),shift);
                    if(low>high)throw new IllegalArgumentException("rangecheck: codespace byte");
                    if(different&&(low!=0||high!=255))contiguous=false;
                    different|=low!=high;
                }
                (contiguous?intervals:rectangles).add(range);
            }
            linear=new Table(intervals,tick);
        }

        long end(long value,Runnable tick){
            var range=linear.find(value,tick);
            if(range!=null)return range.last();
            for(var box:rectangles){
                tick.run();
                if(value<box.first()||value>box.last())continue;
                int shift=8*(box.length()-1);
                while(shift>=0&&contains(box,shift,octet(value,shift)))shift-=8;
                if(shift<0)return (value&~255L)|(box.last()&255);
            }
            return -1;
        }
    }

    private static int octet(long value,int shift){return (int)(value>>>shift)&255;}
    private static boolean contains(Range range,int shift,int value){
        return value>=octet(range.first(),shift)&&value<=octet(range.last(),shift);
    }

    private record Width(Codespace space,Table normal,Table fallback) {}
    private final Width[] widths=new Width[4];
    private final List<Range> spaces;
    List<Range> spaces(){return spaces;}
    boolean covers(int width,long first,long last,Runnable tick){
        Width w=widths[width-1];
        if(w==null)return false;
        while(first<=last){
            long end=w.space.end(first,tick);
            if(end<0)return false;
            first=end+1;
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
            widths[n-1]=new Width(new Codespace(bounds,tick),new Table(normal,tick),new Table(fallback,tick));
        }
    }
    boolean hasCid(String text,int start,int end,Runnable tick){
        var width=widths[end-start-1];
        if(width==null)return false;
        long value=0;
        for(int i=start;i<end;i++)value=value*256+(text.charAt(i)&255);
        return width.space.end(value,tick)>=0&&width.normal.find(value,tick)!=null;
    }
    Code fallback(String text,int start,int end,Runnable tick){
        long value=0;
        for(int i=start;i<end;i++)value=value*256+(text.charAt(i)&255);
        var width=widths[end-start-1];
        return width==null?new Code(0,0,end):fallback(width,value,end,tick);
    }
    private static Code fallback(Width w,long value,int end,Runnable tick){
        var r=w.fallback.find(value,tick);
        return r==null?new Code(0,0,end):new Code(r.cid(),r.font(),end);
    }
    Code decode(String text,int start,Runnable tick){
        return decode(text,start,tick,true);
    }
    Code decode(String text,int start,Runnable tick,boolean substitute){
        long value=0;
        for(int i=0;i<4&&start+i<text.length();i++){
            value=(value<<8)|(text.charAt(start+i)&255);
            Width w=widths[i];
            if(w==null||w.space.end(value,tick)<0)continue;
            int end=start+i+1;
            var r=w.normal.find(value,tick);
            if(r!=null&&r.base()!=null)return new Code(-1,r.font(),end,r.base().offset(value-r.first()));
            if(r!=null)return new Code(r.cid()+(int)(value-r.first()),r.font(),end);
            return fallback(w,value,end,tick);
        }
        if(!substitute||start>=text.length()||spaces.isEmpty())
            throw new IllegalArgumentException("rangecheck: CMap code");
        // PLRM p. 390. A failed match consumes the shortest code with
        // the longest valid prefix. The following character starts afresh.
        int best=-1,length=5;
        for(var range:spaces){
            tick.run();
            int matched=0;
            while(matched<range.length()&&start+matched<text.length()
                    &&contains(range,8*(range.length()-matched-1),text.charAt(start+matched)&255))matched++;
            if(matched>best||matched==best&&range.length()<length){
                best=matched;
                length=range.length();
            }
        }
        return new Code(0,0,Math.min(text.length(),start+length));
    }
}
