# High resolution persistent Ghostscript comparison

[Run 51854899485](https://github.com/carstenartur/JavaPostScript/actions/runs/51854899485), revision 37b187f1c1c74e3f3ff0b4f22cc0f335d17a8981. All 90 native PNG reference comparisons passed.

| Fixture | Java JMH mean ms | JMH error ms | Persistent GS mean ms |
|---|---:|---:|---:|
| 1280x720 | 94.611901 | 0.738167 | 65.089694 |
| 1920x1080 | 189.609480 | 1.711958 | 146.434460 |
| 3840x2160 | 658.613690 | 25.893482 | 622.423673 |

Same runner and input bytes, engine startup excluded, complete file-to-PNG conversion. Different warmup/sampling and output filename policies; no symmetric statistical superiority claim. Java means 45.4%, 29.5%, 5.8% higher respectively. Earlier phase measurements exclude PNG and use a different runner; do not subtract them as an exact encoding cost. Investigate PNG phase and retained input buffers next.
