import io.github.carstenartur.postscript.render.EpsRasterCli;
public final class JavaBatch {
    private JavaBatch(){}
    public static void main(String[] args) throws Exception {
        if(args.length!=2)throw new IllegalArgumentException("input output");
        for(int i=-10;i<50;i++){
            long start=System.nanoTime();
            EpsRasterCli.main(args);
            double elapsed=(System.nanoTime()-start)/1_000_000.0;
            if(i>=0)System.out.printf(java.util.Locale.ROOT,"%d\t%.6f%n",i,elapsed);
        }
    }
}
