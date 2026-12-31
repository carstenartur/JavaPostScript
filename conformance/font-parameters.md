# Font cache parameters

Original fontparams probes cover PLRM third edition §8.2 (setcachelimit,
setcacheparams and currentcacheparams) and Appendix C.

The marked list contains the size, compression threshold and item limit.
Missing operands retain existing values. Extra operands below the three
effective values are discarded. The host bounds cache values by the job
budget. The explicit language profiles run without system administrator
privileges and reject size changes via setcacheparams. The compatibility
profile retains job-local resizing. Tests also exercise an unchanged size,
invalid operands, missing marks and VM restoration.

MaxFontItem and MinFontCompress share storage with the user parameters.
The admission limit applies to new entries. BitmapPlacementTest checks
stencil identity across a limit change. The compression threshold is
observable but the host does not emulate printer-specific compression.
