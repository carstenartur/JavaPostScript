package io.github.carstenartur.postscript;

/**
 * Per-job Park-Miller sequence with Ghostscript-compatible signed seeds.
 *
 * PLRM §8.2 (rand, srand and rrand) specifies repeatability and per-context state. The particular
 * generator and signed seed mapping are implementation choices.
 */
final class PostScriptRandom {
    private static final int MODULUS=2147483647;
    private int state=1;
    int state(){return state;}
    void seed(int seed){
        state=seed>0?Math.min(seed,MODULUS-1):1+(int)(-(long)seed%(MODULUS-1));
    }
    int next(){
        state=(int)(16807L*state%MODULUS);
        return state;
    }
}
