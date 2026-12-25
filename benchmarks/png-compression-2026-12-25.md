# Lossless PNG compression study

[Run 51857016096](https://github.com/carstenartur/JavaPostScript/actions/runs/51857016096), revision e5beeec09b1946fc322e22427e0948d65f0ef4a9. Two forks, three warmup and three measurement iterations. All setup pixel checks passed. In-memory ARGB PNG encoding of synthetic RGB gradients.

| Quality | HD ms | HD bytes | Full HD ms | Full HD bytes | UHD ms | UHD bytes |
|---|---:|---:|---:|---:|---:|---:|
| default | 65.091 | 1955451 | 128.520 | 3990860 | 412.397 | 13625366 |
| 0.0 | 93.365 | 1936145 | 207.140 | 3925594 | 715.831 | 13138894 |
| 0.5 | 63.677 | 1955451 | 125.946 | 3990860 | 396.461 | 13625366 |
| 0.75 | 51.940 | 1982161 | 103.988 | 4059739 | 335.168 | 14216694 |
| 0.9 | 47.116 | 1988855 | 98.450 | 4059794 | 337.402 | 14193404 |
| 1.0 | 18.843 | 3689047 | 44.871 | 8299679 | 182.572 | 33195852 |

0.75 is a candidate for balanced compression, 0.9 also plausible. 1.0 substantially increases file size. Validate on real document output and photographic content before changing defaults. No end-to-end speedup established by this isolated study.
