# Packed vector scaling

[Run 51845329694](https://github.com/carstenartur/JavaPostScript/actions/runs/51845329694), revision 6fc1535506bc64ec0781ae245e62416b5f999804. All PNG comparisons passed.

| Samples per curve | Off 1 KiB | On 1 KiB | On 2 KiB | Off 2 KiB |
|---:|---:|---:|---:|---:|
| 200 | 72652 | 71772 | 72356 | 71164 |
| 2000 | 75768 | 75920 | 76248 | 75328 |
| 10000 | 81224 | 83396 | 83576 | 82388 |
| 20000 | 105584 | 101408 | 101844 | 97796 |
| 100000 | 128512 | 129444 | 128996 | 129668 |

Two cold process trials per mode; no demonstrated peak RSS reduction. This is not retained Java heap size. The later builder capacity release change is not included. Before further representation changes, profile retained heap and allocation sources on dense documents. Keep packed mode disabled pending evidence.
