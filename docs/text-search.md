# Searching print jobs

In **Print jobs**, open the PostScript file and choose **Scan job**. Open
**Text & bookmarks** to see how many pages contain mapped text. A full-text
search ignores case. Select a result to jump to its page. The amber highlight
marks the entire contributing text run where its geometry is available.
It is a separate preview layer and does not change rendering or comparison.

* **Heading bookmarks** lists the first nonempty mapped line of each page.
  Enter an optional filter to narrow the list.
* **Group pages** with a blank query groups similar headings such as
  “Invoice 12” and “Invoice 13”. For customer groups, enable **Regular expression**
  and enter `Customer (\d+)`. The first capture of the first match per page is
  the group key. Without a capture the whole match becomes the key.
* **Full text** also supports regular expressions. For instance, `AB\s+123`
  accepts a line break between two text runs.

Mapping follows drawing order. Some fonts lack reliable character names, and
images and outlines contain no mapped text. An unknown mapping can suppress the
page's text. No OCR is performed. Headings and spaces are approximate. Search
runs in a disposable local worker with a 2.5 second timeout, 160 query characters
and at most 2,000 results. Zero-width matches are rejected.

The shared document-core `TextIndex` reads logical structure or positioned runs.
The private viewer index holds at most 65,536 UTF-16 units per page and budgets
4 million serialized characters per job plus 2 million for optional positions.
A truncated text index is indicated. The index is kept out of regular job reports.
