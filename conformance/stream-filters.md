# Filter construction and reusable streams

The streamio probes exercise filter at Levels 2 and 3 (Adobe PLRM third
edition §§3.8, 3.13 and 8.2). They cover strings, procedure sources,
encoded output, byte and line reads, hexadecimal input, subfiles, closure
and errors on unknown filters and inaccessible or invalid sources.

For Level 3 the interpreter snapshots reusable streams within the job
budget. Table 3.24 permits eager reads even with AsyncRead true. Intent
is a storage hint. Filter and DecodeParms have corresponding shapes,
with null placeholders in parameter arrays. SubFileDecode requires
both end-marker parameters in a chain. Closing the snapshot or restoring
its allocation closes the original file only when the outer CloseSource
requests it. Intermediate stages cannot override that policy. At EOF
bytesavailable reports zero and the reusable stream remains seekable.

All 27 programs run on the JVM and both TeaVM targets. Ghostscript 10.05.1
agrees on 24. The closeoriginal, keeporiginal and restore probes differ on
source lifetime. They retain the Table 3.24 expectations. Separate codec
tests cover bit packing, compression predictors and image codecs. The
review concerns construction and supported streams. It does not certify
every codec, optional device or external file system.
