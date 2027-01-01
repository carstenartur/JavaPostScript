package io.github.carstenartur.postscript;

/**
 * Logical cache costs shared by native outlines, embedded fonts, Type 3 masks and CID bitmaps.
 *
 * PLRM §5.5 and §8.2 (cachestatus and setcacheparams) describe the observable cache limits. The
 * byte charges are estimates for this virtual device.
 */
final class GlyphBudget {
    static final int ENTRY_LIMIT=5000;
    static final int FACE_LIMIT=200;
    int bytes,entries,max,upper;

    void reset(int total,int item){
        bytes=entries=0;
        max=total;
        upper=item;
    }

    void retain(BitmapFontCache bitmaps,Type3GlyphCache stencils){
        stencils.trim(max-bitmaps.bytes(),ENTRY_LIMIT-bitmaps.entries());
        bytes=bitmaps.bytes()+stencils.bytes();
        entries=bitmaps.entries()+stencils.entries();
    }

    boolean reserve(int segments){
        return reserveBytes(64L+64L*segments);
    }

    boolean reserveBytes(long cost){
        if(cost>upper||cost>max-bytes||entries>=ENTRY_LIMIT)return false;
        bytes+=(int)cost;
        entries++;
        return true;
    }

    void status(OperandStack stack,int faces,BitmapFontCache bitmaps,Type3GlyphCache stencils){
        stack.push(bytes);
        stack.push(max);
        stack.push(faces+stencils.matrices()+bitmaps.fontCount());
        // Every nonempty bitmap font owns at least one pinned entry.
        stack.push(FACE_LIMIT+Type3GlyphCache.MATRIX_LIMIT+ENTRY_LIMIT);
        stack.push(entries);
        stack.push(ENTRY_LIMIT);
        stack.push(upper);
    }
}
