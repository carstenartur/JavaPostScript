# Original deterministic vector-heavy EPS fixture.
set terminal postscript eps color enhanced size 6,4
set output 'target/corpus/gnuplot-vector-stress.eps'
set samples 2000
set xrange [0:40]
set yrange [-2:2]
set grid
set key off
plot sin(x)*cos(x/7) with lines linewidth 1.5, cos(x*1.3) with lines linewidth 0.8, sin(x*2.1)*0.4 with lines linewidth 2
unset output
