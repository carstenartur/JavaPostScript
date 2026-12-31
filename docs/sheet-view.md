# Check physical sheets in Print jobs

Open a PostScript file, run the full scan, then expand **Physical sheets**.
**Previous** and **Next** open the front of the adjacent sheet. Choose
**Turn over** or select either face to open its page. A small preview
appears when you visit a face. The viewer keeps up to four thumbnails
and renders no additional pages in the background. Short-edge backs
appear rotated 180° in the sheet preview. The full-page view stays upright.

Try this three-page file. Page 2 is a real blank page. Sheet 2 has a
blank back added by the planner. Enter `1, 2` under **Recipient start
pages** to see a warning that the next recipient begins on the back of
the first sheet. Enter `1, 3` to check a front-only boundary instead.

```postscript
%!PS
<< /PageSize [612 792] /Duplex true /Tumble false >> setpagedevice
40 40 100 100 rectfill showpage
showpage
60 40 100 100 rectfill showpage
```

- The shared document-core sheet planner pairs consecutive sides of the
  same size and duplex mode. Changes leave an open back blank. Missing
  duplex settings are shown as assumed simplex.
- Counts follow emitted page order, including copies already produced by
  the interpreter. Sets multiply the physical sheet estimate. The model
  assumes one page per side. Enter physical sheet numbers and tray numbers
  in **Planned trays**. For example, `1=2, 3=1` assigns the first two
  sheets to tray 2 and the rest to tray 1. Counts are per set. This
  local stock plan leaves the job untouched. It cannot inspect printer
  overrides, preprinted stock, collation or finishing.
- The panel shows paper dimensions in points. A different preview viewport
  can change the visible area and the reported blank status. A page
  labelled blank has no detected marks in the scanned area.
- Enter the one-based starts from the actual recipient list. These checks
  flag shared sheets without modifying the job. The viewer cannot infer
  recipients from page labels.
