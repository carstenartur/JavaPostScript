package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Immutable lookup tables built once when composing a CID font. */
final class CMapIndex {
    record Range(int length,long first,long last,int cid,int font,boolean notdef) {}
    record Code(int cid,int font,int end) {}

    private static final class Table {
        private final List<Range> ranges;
        private final boolean ordered;
        Table(List<Range> input) {
            var sorted=new ArrayList<>(input);
            sorted.sort(Comparator.comparingLong(Range::first));
            long end=-1;
            for(var range:sorted){
                if(range.first()<=end){
                    // Local definitions override inherited entries, including partial overlaps.
                    ranges=List.copyOf(input);
                    ordered=false;
                    return;
                }
                end=range.last();
            }
            ranges=List.copyOf(sorted);
            ordered=true;
        }
        Range find(long code,Runnable tick) {
            if(!ordered){
                for(int i=ranges.size()-1;i>=0;i--){
                    tick.run();
                    var r=ranges.get(i);
                    if(r.first()<=code&&code<=r.last())return r;
                }
                return null;
            }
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
    CMapIndex(List<Range> spaces,List<Range> mappings,Runnable tick){
        for(int n=1;n<=4;n++){
            var bounds=new ArrayList<Range>();
            var normal=new ArrayList<Range>();
            var fallback=new ArrayList<Range>();
            for(var r:spaces)if(r.length()==n){tick.run();bounds.add(r);}
            if(bounds.isEmpty())continue;
            for(var r:mappings)if(r.length()==n){tick.run();(r.notdef()?fallback:normal).add(r);}
            widths[n-1]=new Width(new Table(bounds),new Table(normal),new Table(fallback));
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
            if(r!=null)return new Code(r.cid()+(int)(value-r.first()),r.font(),end);
            return fallback(w,value,end,tick);
        }
        throw new IllegalArgumentException("rangecheck: CMap code");
    }
}
