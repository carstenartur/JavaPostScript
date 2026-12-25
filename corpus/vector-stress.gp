# Original deterministic vector-heavy EPS fixture.
set terminal postscript eps color enhanced size 6,4
if (!exists('output_file')) output_file = 'target/corpus/gnuplot-vector-stress.eps'
set output output_file
if (!exists('sample_count')) sample_count = 2000
set samples sample_count
set xrange [0:40]
set yrange [-2:2]
set grid
set key off
plot sin(x)*cos(x/7) with lines linewidth 1.5, cos(x*1.3) with lines linewidth 0.8, sin(x*2.1)*0.4 with lines linewidth 2
unset output
