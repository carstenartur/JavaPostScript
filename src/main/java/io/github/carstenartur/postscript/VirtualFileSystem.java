package io.github.carstenartur.postscript;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Host-authorized, in-memory named files. No name is interpreted as a filesystem path.
 *
 * PLRM §§3.8.2–3.8.3 describe named files and special streams. The host decides which names a job
 * may read or write.
 */
public final class VirtualFileSystem {
    private final Store store;
    public VirtualFileSystem(Map<String,byte[]> inputs,Set<String> writable,int maximumBytes){
        store=new Store(inputs,writable,maximumBytes);
    }
    /** Two isolated, initially absent RAM files and a private stdout buffer. */
    public static VirtualFileSystem scratch(int maximumBytes){
        return new VirtualFileSystem(Map.of(),Set.of("%ram%0","%ram%1","%stdout"),maximumBytes);
    }
    public byte[] output(String name){return store.output(name);}
    Store store(){return store;}

    /** Only this store is shared with the VM. All output access uses its monitor. */
    static final class Store {
        private final Map<String,byte[]> inputs=new HashMap<>();
        private final Set<String> writable;
        private final Map<String,byte[]> outputs=new HashMap<>();
        private final int maximumBytes;
        private final boolean ramWrite;
        Store(Map<String,byte[]> inputs,Set<String> writable,int maximumBytes){
            if(maximumBytes<=0)throw new IllegalArgumentException("file limit");
            this.maximumBytes=maximumBytes;this.writable=Set.copyOf(writable);
            boolean named=false;
            for(String name:this.writable){
                if(!name.startsWith("%")||name.startsWith("%ram%")&&name.length()>5){
                    named=true;
                    break;
                }
            }
            ramWrite=named;
            long total=0;
            for(var entry:inputs.entrySet()){
                byte[] data=Objects.requireNonNull(entry.getValue());
                total+=data.length;if(total>maximumBytes)throw new IllegalArgumentException("file limit");
                this.inputs.put(Objects.requireNonNull(entry.getKey()),data.clone());
            }
        }
        synchronized byte[] output(String name){
            var result=outputs.get(name);return result==null?null:result.clone();
        }
        synchronized byte[] read(String name){
            var value=outputs.get(name);if(value==null)value=inputs.get(name);
            if(value==null)throw new IllegalArgumentException("undefinedfilename");
            return value.clone();
        }
        synchronized int length(String name){
            byte[] data=outputs.get(name);
            if(data==null)data=inputs.get(name);
            return data==null?-1:data.length;
        }
        synchronized boolean exists(String name){return outputs.containsKey(name)||inputs.containsKey(name);}
        boolean writableRam(){return ramWrite;}
        boolean writable(String name){return writable.contains(name);}
        int maximumBytes(){return maximumBytes;}
        synchronized java.util.List<String> names(){
            var names=new java.util.TreeSet<>(inputs.keySet());names.addAll(outputs.keySet());return java.util.List.copyOf(names);
        }
        synchronized void delete(String name){
            if(!writable(name)||inputs.containsKey(name))throw new IllegalArgumentException("invalidfileaccess");
            if(outputs.remove(name)==null)throw new IllegalArgumentException("undefinedfilename");
        }
        synchronized void rename(String from,String to){
            if(!writable(from)||!writable(to)||inputs.containsKey(from)||inputs.containsKey(to))throw new IllegalArgumentException("invalidfileaccess");
            byte[] value=outputs.get(from);if(value==null)throw new IllegalArgumentException("undefinedfilename");
            if(!from.equals(to)){outputs.remove(from);outputs.put(to,value);}
        }
        synchronized void commit(String name,byte[] data){
            if(!writable(name))throw new IllegalArgumentException("invalidfileaccess");
            long total=data.length;
            for(var entry:outputs.entrySet())if(!entry.getKey().equals(name))total+=entry.getValue().length;
            if(total>maximumBytes)throw new IllegalArgumentException("limitcheck: virtual file output");
            outputs.put(name,data.clone());
        }
    }
}
