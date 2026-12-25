# Raster decoder ABBA

[Run 51852349483](https://github.com/carstenartur/JavaPostScript/actions/runs/51852349483). Baseline 938b4c0f3ebf608358d0e348067ace74b14f43a6; candidate eeae61194d7757ad7cb1fde8bcbc7d6e68fc78f7. Identical fixtures, same runner, two forks per round, three warmup and three measurement iterations.

| Size | Baseline mean us | Candidate mean us | Baseline mean B/op | Candidate mean B/op |
|---|---:|---:|---:|---:|
| 16 | 282.0175 | 253.9955 | 20417.9855 | 19009.782 |
| 64 | 3759.7765 | 3732.1225 | 57114.3675 | 42434.0315 |
| 128 | 15512.277 | 15379.4135 | 174871.5555 | 120721.2865 |

Allocation reductions 6.90%, 25.71%, 30.97%. Timing uncertainty overlaps; no established speedup. Later hex decoder changes excluded. [JFR run 51852237784](https://github.com/carstenartur/JavaPostScript/actions/runs/51852237784) attributed 95.61% of nearest project CPU samples to State.operator, motivating readhexstring specialization.
