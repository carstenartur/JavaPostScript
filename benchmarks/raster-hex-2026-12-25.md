# Specialized hexadecimal decoder ABBA

[Run 51853001242](https://github.com/carstenartur/JavaPostScript/actions/runs/51853001242), baseline eeae61194d7757ad7cb1fde8bcbc7d6e68fc78f7, candidate e66a84ac09463ffb5ef690a81a6479ef24b12e0b. Same runner, identical EPS bytes, two forks per round, three warmup and three measurement iterations.

| Size | A1 us | B1 us | B2 us | A2 us | Speedup | A mean B/op | B mean B/op |
|---|---:|---:|---:|---:|---:|---:|---:|
| 16 | 132.481 | 20.578 | 19.676 | 132.170 | 6.57 | 19008.932 | 19264.142 |
| 64 | 1924.686 | 96.967 | 97.586 | 1918.905 | 19.76 | 42421.437 | 43216.685 |
| 128 | 7759.640 | 294.373 | 303.708 | 7739.048 | 25.91 | 116643.246 | 118163.308 |

Timing improvement far exceeds reported uncertainty. Allocations increase slightly (about 1.3–1.9%). This is interpretation of generated scanline hex RGB fixtures, not full PNG conversion or a Ghostscript speed comparison. [Scaling run 51853001176](https://github.com/carstenartur/JavaPostScript/actions/runs/51853001176) verifies exact RGB pixels for all five sizes through 512x512 with explicit limits. HD/UHD validation pending.
