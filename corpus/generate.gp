set terminal postscript eps color size 3,2
set output 'target/corpus/gnuplot-lines.eps'
set xlabel 'x'
set ylabel 'y'
plot [0:6] sin(x) title 'sin(x)' with lines
