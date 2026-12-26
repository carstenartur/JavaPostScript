package io.github.carstenartur.postscript;

import java.util.AbstractList;
import java.util.Objects;
import java.util.RandomAccess;

/** Fixed-length PostScript array or view over shared backing storage. */
final class PsArray extends AbstractList<Object> implements RandomAccess {
    private final Object[] data;
    private final int offset,length;
    PsArray(Object[] data) {this(data,0,data.length);}
    private PsArray(Object[] data,int offset,int length) {
        this.data=data;this.offset=offset;this.length=length;
    }
    @Override public int size(){return length;}
    @Override public Object get(int index){return data[offset+Objects.checkIndex(index,length)];}
    @Override public Object set(int index,Object value){
        int pos=offset+Objects.checkIndex(index,length);
        Object previous=data[pos];data[pos]=value;return previous;
    }
    @Override public PsArray subList(int from,int to){
        Objects.checkFromToIndex(from,to,length);
        return new PsArray(data,offset+from,to-from);
    }
    boolean sameInterval(PsArray other){
        return length==other.length&&(length==0||data==other.data&&offset==other.offset);
    }
    Object storageIdentity(){return data;}
    int storageOffset(){return offset;}
    void copyFrom(int index,PsArray source){
        Objects.checkFromIndexSize(index,source.length,length);
        System.arraycopy(source.data,source.offset,data,offset+index,source.length);
    }
}
