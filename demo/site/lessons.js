// Original teaching programs. Names mirror the topics in CS390, Fall 2026.
// Share stable identifiers, never fetch a program from a URL.
const fan = `1 1 20 {
  /i exch def
  /t i 20 div def
  1 t sub t 0 setrgbcolor
  newpath
  i 1 sub 10 mul 0 moveto
  0 21 i sub 10 mul lineto
  stroke
} for
showpage`;

const page = (source, size=220) =>
  '%!PS\n%%BoundingBox: -10 -10 ' + size + ' ' + size + '\n' + source;

export const lessons = new Map([
  ['stack', '/x 25 def\n10 x 1 add mul'],
  ['assignment', '/x 42 def\nx'],
  ['double', '/double { 2 mul } def\n21 double'],
  ['if', '/x -7 def\nx 0 lt { /x x neg def } if\nx'],
  ['ifelse', '/x -7 def\nx 0 lt { /absx x neg def } { /absx x def } ifelse\nabsx'],
  ['absolute', '/absolute { dup 0 lt { neg } if } def\n-7 absolute'],
  ['repeat', '1 16 { 2 mul } repeat'],
  ['loop', '5 { 1 sub dup 0 le { exit } if } loop'],
  ['for', '0 1 1 5 { add } for'],
  ['inch', '/inch { 72 mul } def\n1.5 inch'],
  ['box1', page(`newpath 0 0 moveto
72 0 rlineto 0 72 rlineto -72 0 rlineto
closepath stroke showpage`,90)],
  ['fan', page(`/x 0 def
20 {
  newpath x 0 moveto 0 200 x sub lineto stroke
  /x x 10 add def
} repeat
showpage`)],
  ['box2', page(`/square {
  gsave translate
  0 0 72 72 rectstroke
  grestore
} def
0 0 square
72 72 square
108 36 square
showpage`,195)],
  ['fancolor', page(fan)],
  ['box4', page(`% Fixed seed for identical replay at every step
42 srand
/unit { rand 256 mod 255 div } def
10 {
  unit unit unit setrgbcolor
  rand 100 mod rand 200 mod
  rand 100 mod dup rectfill
} repeat
showpage`,310)],
  ['arcs', page(`100 100 translate
10 10 360 {
  /angle exch def
  newpath 0 0 angle 0.25 mul angle 0 arcn
  stroke
} for
showpage`)],
  ['fanclip', page('newpath 30 30 25 0 360 arc clip newpath\n' + fan,65)]
]);
