import io.github.carstenartur.postscript.render.EpsRasterCli;
public final class JavaBatch {
    private JavaBatch(){}
    public static void main(String[] args) throws Exception {
        if(args.length!=2&&args.length!=4)throw new IllegalArgumentException("input output [warmup samples]");
        int warmup=args.length==4?Integer.parseInt(args[2]):10;
        int samples=args.length==4?Integer.parseInt(args[3]):50;
        if(warmup<0||warmup>10000||samples<1||samples>10000)throw new IllegalArgumentException("invalid counts");
        String[] paths={args[0],args[1]};
        for(int i=-warmup;i<samples;i++){
            long start=System.nanoTime();
            EpsRasterCli.main(paths);
            double elapsed=(System.nanoTime()-start)/1_000_000.0;
            if(i>=0)System.out.printf(java.util.Locale.ROOT,"%d\t%.6f%n",i,elapsed);
        }
    }
}
