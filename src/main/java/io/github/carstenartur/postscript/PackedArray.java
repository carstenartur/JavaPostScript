package io.github.carstenartur.postscript;

import java.util.AbstractList;
import java.util.Objects;
import java.util.RandomAccess;

/** Read-only, compactly represented literal packed array (values retain identity). */
final class PackedArray extends AbstractList<Object> implements RandomAccess {
    private final Object[] contents;
    private final int offset,length;
    PackedArray(Object[] contents){this(contents,0,contents.length);}
    private PackedArray(Object[] contents,int offset,int length){this.contents=contents;this.offset=offset;this.length=length;}
    @Override public int size(){return length;}
    @Override public Object get(int index){return contents[offset+Objects.checkIndex(index,length)];}
    @Override public PackedArray subList(int from,int to){Objects.checkFromToIndex(from,to,length);return new PackedArray(contents,offset+from,to-from);}
}
