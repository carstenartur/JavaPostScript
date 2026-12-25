# Dynamic opcode transitions in dvips

[Successful profiling run 51839999669](https://github.com/carstenartur/JavaPostScript/actions/runs/51839999669), revision b3853a4fc4778665dfeed16644d8dd846cab043d. Counts per document, not timing measurements.

| First | Second | Count |
|---|---|---:|
| EXCH | DUP | 1792 |
| IFELSE | POP | 1545 |
| DUP | TYPE | 1543 |
| TYPE | NE | 1543 |
| NE | IFELSE | 1542 |
| EXCH | PUT | 1537 |
| INDEX | EXCH | 1536 |
| PUT | INDEX | 1530 |
| POP | POP | 1498 |
| DUP | LE | 1497 |
| LE | IFELSE | 1497 |
| POP | SUB | 1497 |
| SUB | DUP | 1497 |

Prioritize investigating EXCH DUP, POP POP and INDEX EXCH once adjacent bound instruction counts are available. Dynamic transitions may cross procedure boundaries or have intervening literal pushes; equal frequencies do not establish longer contiguous sequences. Preserve individual instruction budgets and error ordering. Do not claim performance gains from counts alone.
