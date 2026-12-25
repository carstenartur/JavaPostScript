import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import jdk.jfr.consumer.RecordingFile;

class JfrHotspots {
    public static void main(String[] args) throws Exception {
        var cpu=new HashMap<String,Long>();
        var alloc=new HashMap<String,Long>();
        var projectCpu=new HashMap<String,Long>();
        var projectAlloc=new HashMap<String,Long>();
        try(var file=new RecordingFile(Path.of(args[0]))){
            while(file.hasMoreEvents()){
                var event=file.readEvent();
                String type=event.getEventType().getName();
                boolean execution=type.equals("jdk.ExecutionSample");
                if(!execution&&!type.equals("jdk.ObjectAllocationSample"))continue;
                var trace=event.getStackTrace();
                if(trace==null||trace.getFrames().isEmpty())continue;
                long weight=execution?1:event.getLong("weight");
                var frames=trace.getFrames();
                var method=frames.getFirst().getMethod();
                String leaf=method.getType().getName()+"."+method.getName();
                (execution?cpu:alloc).merge(leaf,weight,Long::sum);
                for(var frame:frames){
                    var m=frame.getMethod();
                    String owner=m.getType().getName();
                    if(owner.startsWith("io.github.carstenartur.postscript.")){
                        (execution?projectCpu:projectAlloc).merge(owner+"."+m.getName(),weight,Long::sum);
                        break;
                    }
                }
            }
        }
        print("CPU leaf samples",cpu);
        print("CPU nearest project frame samples",projectCpu);
        print("Allocation leaf sampled weight bytes",alloc);
        print("Allocation nearest project frame sampled weight bytes",projectAlloc);
    }
    static void print(String title,Map<String,Long> values){
        System.out.println(title);
        long total=values.values().stream().mapToLong(Long::longValue).sum();
        values.entrySet().stream().sorted(Map.Entry.<String,Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey())).limit(15)
            .forEach(e->System.out.printf(java.util.Locale.ROOT,"%12d %6.2f%% %s%n",e.getValue(),100.0*e.getValue()/total,e.getKey()));
    }
}
