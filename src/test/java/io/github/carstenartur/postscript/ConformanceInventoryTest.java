package io.github.carstenartur.postscript;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ConformanceInventoryTest {
 @Test void inventoryTracksRegisteredNames() throws Exception {
  var rows=new HashMap<String,String>();
  for(String line:Files.readAllLines(Path.of("docs/conformance.tsv")).stream().skip(1).toList()) {
   String[] fields=line.split("\\t");
   assertEquals(2,fields.length);
   assertNull(rows.put(fields[0],fields[1]),"Duplicate "+fields[0]);
   assertTrue(Set.of("partial","implemented-unverified","missing","verified").contains(fields[1]));
  }
  var names=Interpreter.registeredNames();
  for(String name:names) assertTrue(rows.containsKey(name)&&!rows.get(name).equals("missing"),"Untracked "+name);
  for(var entry:rows.entrySet()) if(!entry.getValue().equals("missing")) assertTrue(names.contains(entry.getKey()),"Unregistered "+entry.getKey());
 }
}
