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
  var guide=Files.readAllLines(Path.of("docs/CONFORMANCE.md"));
  var statuses=new ArrayList<String>();
  for(String name:names)statuses.add(rows.get(name));
  assertTrue(guide.contains("| "+inventoryCounts(statuses)+" |"),"Refresh registered counts in docs/CONFORMANCE.md");
  var levels=new TreeMap<String,List<String>>();
  for(String line:Files.readAllLines(Path.of("docs/language-levels.tsv"))){
   String[] fields=line.split("\\t");
   if(!fields[2].equals("summary"))continue;
   String status=fields[3].equals("dictionary")?"dictionary":rows.get(fields[0]);
   levels.computeIfAbsent(fields[1],key->new ArrayList<>()).add(status);
  }
  levels.forEach((level,entries)->{
   String expected="| "+level+" | "+inventoryCounts(entries)+" | "+Collections.frequency(entries,"dictionary")+" |";
   assertTrue(guide.contains(expected),"Refresh docs/CONFORMANCE.md row "+expected);
  });
 }
 private static String inventoryCounts(List<String> states){
  return states.size()+" | "+Collections.frequency(states,"partial")+" | "+
    Collections.frequency(states,"implemented-unverified")+" | "+Collections.frequency(states,"verified");
 }
 @Test void procedureSetBindingsResolveInBothModes() throws Exception {
  var job=new StringBuilder();
  var expected=new ArrayList<String>();
  for(String row:Files.readAllLines(Path.of("docs/language-levels.tsv")).stream().skip(1).toList()){
   String[] fields=row.split("\\t");
   if(!fields[2].startsWith("ProcSet.")||fields[3].equals("gap"))continue;
   String owner=fields[2].substring("ProcSet.".length());
   expected.add(owner+"."+fields[0]);
   job.append("/").append(owner).append(" /ProcSet findresource /").append(fields[0]).append(" get xcheck ");
  }
  assertFalse(expected.isEmpty());
  var interpreter=new Interpreter(100000,new PortableTrueType());
  for(var result:List.of(interpreter.executeObjects(job.toString()),interpreter.executeStreaming(job.toString()))){
   assertEquals(expected.size(),result.size());
   for(int i=0;i<result.size();i++)assertEquals(Boolean.TRUE,result.get(i),expected.get(i));
  }
 }
 @Test void transcribedNamesResolveInRunningInterpreter() throws Exception {
  var names=new LinkedHashSet<String>();
  for(String line:Files.readAllLines(Path.of("docs/plrm-8.1.txt"))){
   if(line.startsWith("#")||line.isBlank())continue;
   for(String name:line.strip().split("\\s+"))assertTrue(names.add(name),name);
  }
  assertEquals(343,names.size());
  var job=new StringBuilder("0 1 defineuserobject ");
  for(String name:names)job.append("(").append(name).append(") cvn where {pop true} {false} ifelse ");
  var interpreter=new Interpreter(100000,new PortableTrueType());
  for(var result:List.of(interpreter.executeObjects(job.toString()),interpreter.executeStreaming(job.toString()))){
   assertEquals(names.size(),result.size());
   int n=0;
   for(String name:names)assertEquals(Boolean.TRUE,result.get(n++),name);
  }
 }
}
