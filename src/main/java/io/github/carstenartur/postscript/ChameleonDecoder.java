package io.github.carstenartur.postscript;

import java.util.List;

/**
 * Optional host reader for product-specific Chameleon FontSets (PLRM §5.8.1).
 * Only the host can select this reader. The default VM has no Adobe binary
 * decoder. Resource names are not format signatures.
 *
 * <p>Inputs are untrusted, length-delimited copies. Readers must positively
 * identify their format, validate sizes before allocating, charge work through
 * tick, reject unknown or truncated inputs with an IllegalArgumentException
 * starting with "invalidfont", and propagate budget exceptions unchanged.
 * Readers can be shared by independent jobs and must not retain job state.</p>
 */
public interface ChameleonDecoder {
    /** Read a master block. CFF1 is always handled by the built-in reader. */
    ChameleonFont.Master readMaster(byte[] data,Runnable tick);

    /** Decode one to 256 faces for the exact master resolved by the current job. */
    List<ChameleonFont.Descriptor> readDescriptors(ChameleonFont.Master master,byte[] data,Runnable tick);
}
