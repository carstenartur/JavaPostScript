# Find expensive drawings in the playground

Open [the playground](https://carstenartur.github.io/JavaPostScript/), enable
**Profile**, choose **Profile lab** and scroll to **Execution profile**.

[Flame graph, memory timeline, object heatmap and scan comparison](PERFORMANCE.md)

## Follow a cost to the source

Sort **Source lines** by **Most time** or **Most work** and select a line.
The editor selects its first executed token. **Procedure bodies** groups
calls by their invoking name and the offset of the first body token. In
this example, `repeat` invokes the same body four times. **Operators**
groups resolved built-ins. The `repeat` operator itself runs once.

**Self** measures direct execution. **Total** also includes nested procedure
bodies. Parent and child totals overlap, including in recursive calls.
Line work and time each count a cost once. Operator rows exclude operands
and procedure calls by name. Generated code may share a row. The profile
keeps 512 procedure groups plus one overflow row.

The timer samples elapsed time across instructions and procedure boundaries.
This includes debugger overhead and can include pauses by the host. It
excludes drawing the final SVG in the browser. Short samples can read zero.
Compare **Work** first and repeat timings on the same engine and machine.
JSON exports include names, source offsets and durations in nanoseconds.

## Stop on a page or drawing

Use the following example to see two fills on the same area.

```postscript
100 100 200 200 rectfill
1 0 0 setrgbcolor
150 150 100 100 rectfill
showpage
```

1. Choose **Render** and **Break at point**. Tap the center of the red
   square. The debugger replays from the start and stops just after the
   larger black square. **Continue** stops after the red square.
2. Choose **Break in area** and tap two opposite corners. The debugger
   tests the centers of a 5 × 5 grid in page coordinates. Thin marks
   between samples can be missed. Use the point mode for a specific spot.
3. Choose **After output page**, enter `1` and continue. The last preview
   shows the completed page. The debugger counts explicit page emissions,
   including `copypage` and copies. An operation that emits several copies
   stops after the entire operation. DSC labels do not affect the count.

The point and area modes check newly painted objects on each page. They
respect clipping and transparent image samples. Even white or subsequently
covered paint can trigger a stop. If a geometric query exceeds its separate
limit, the debugger reports an incomplete check. Ordinary breakpoints
remain active. **Restart** preserves the condition.

For keyboard use, enable **Debug** and **Profile**, then select **Pause on**.
The same values work in the [Java API](../docs/USER_GUIDE.md#profile-a-replay).

| Condition | Trigger | Argument |
| --- | --- | --- |
| After output page | `PAGE` | `1` |
| Paint at point | `POINT` | `200,200` for x and y |
| Paint in sampled area | `REGION` | `150,150,100,100` for x, y, width and height |

Coordinates use page points with y increasing upward. An optional final
value sets points per preview pixel for hairlines. The picker supplies
this scale automatically. Manual input defaults to one point per pixel.
