# Find recurring forms

In **Print jobs**, choose **Scan job**. Once the whole job has finished, open **Recurring forms**. Jump between layouts or use **Next in layout** to step through a batch of similar pages. The **Review one-off changes** list includes unique layouts among repeated forms and pages with a tile that differs from all other copies in just one place.

The preview overlay uses a 12 × 16 grid. The counts under the layout selector apply to the page currently displayed. Choose a single type of area or switch the overlay off. Closing the panel removes the overlay. It sits above the image, so scans, comparisons and exported images remain unchanged.

| Area | How to read it |
|---|---|
| Fixed | Teal tiles have the same visible marks throughout a layout. |
| Variable | Gold tiles differ among occurrences of that layout. These often contain recipient text or amounts. |
| Unusual | A pink outline marks a variable tile for which every other page in the layout agrees. At least three pages are needed. |

The shared document core groups pages of the same raster dimensions by similarities in their printed regions. Each new page needs at least one third of the occupied tiles in the union to match the first page of a layout. Entirely blank pages form a separate layout. Only the first 64 layouts are indexed. Further unmatched pages are counted separately.

This is a heuristic. Page order, resolution, displaced graphics and variable fields crossing tile boundaries can change the grouping. A one-off change can be intentional. Check the original page before taking action.
