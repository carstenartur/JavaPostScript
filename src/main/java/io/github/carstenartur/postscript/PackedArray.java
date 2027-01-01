package io.github.carstenartur.postscript;

import java.util.AbstractList;
import java.util.RandomAccess;

/**
 * A read-only view over the same cells as executable packed procedures.
 *
 * PLRM §3.3.6 describes packed arrays and §8.2 (getinterval) retains their type when selecting a
 * subrange.
 */
final class PackedArray extends AbstractList<Object> implements RandomAccess {
    private final PsArray cells;
    PackedArray(Object[] contents){this(new PsArray(contents));}
    PackedArray(PsArray cells){this.cells=cells;}
    PsArray cells(){return cells;}
    @Override public int size(){return cells.size();}
    @Override public Object get(int index){return cells.get(index);}
    @Override public PackedArray subList(int from,int to){return new PackedArray(cells.subList(from,to));}
}
