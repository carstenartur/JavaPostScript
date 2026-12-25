package io.github.carstenartur.postscript;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class VmMutationsTest {
 @Test void arrayAlias(){
   var log=new VmUndoLog(()->{});var m=new VmMutations(log);
   var a=new PsArray(new Object[]{1,2,3});var token=log.save();
   m.set(a.subList(1,3),0,9);m.set(a,1,8);
   log.restore(token);assertEquals(List.of(1,2,3),a);
 }
 @Test void dictionary(){
   var log=new VmUndoLog(()->{});var m=new VmMutations(log);
   var d=new HashMap<String,Object>();d.put("a",1);
   var token=log.save();m.put(d,"a",2);m.put(d,"b",3);m.remove(d,"a");
   log.restore(token);assertEquals(1,d.get("a"));assertFalse(d.containsKey("b"));
 }
 @Test void inactive(){
   var log=new VmUndoLog(()->fail("inactive journal charged"));var m=new VmMutations(log);
   var a=new PsArray(new Object[]{1});m.set(a,0,2);assertEquals(2,a.get(0));
 }
}
