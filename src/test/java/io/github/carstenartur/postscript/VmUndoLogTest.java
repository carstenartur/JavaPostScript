package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class VmUndoLogTest {
 @Test void nested(){
   var log=new VmUndoLog(()->{});int[] a={0};
   var outer=log.save();log.record(()->a[0]=0);a[0]=1;
   var inner=log.save();log.record(()->a[0]=1);a[0]=2;
   log.restore(inner);assertEquals(1,a[0]);log.restore(outer);assertEquals(0,a[0]);assertFalse(log.active());
 }
 @Test void outerInvalidatesInner(){
   var log=new VmUndoLog(()->{});var outer=log.save();var inner=log.save();
   log.restore(outer);assertThrows(IllegalArgumentException.class,()->log.restore(inner));
 }
 @Test void foreignToken(){
   var a=new VmUndoLog(()->{});var b=new VmUndoLog(()->{});
   assertThrows(IllegalArgumentException.class,()->a.restore(b.save()));
 }
 @Test void inactive(){var log=new VmUndoLog(()->fail("inactive journal charged"));log.record(()->fail("undo called"));}
 @Test void budget(){
   int[] budget={1},value={1};var log=new VmUndoLog(()->{if(budget[0]--<=0)throw new IllegalArgumentException("limitcheck");});
   var token=log.save();log.record(()->value[0]=0);
   assertThrows(IllegalArgumentException.class,()->log.restore(token));assertEquals(1,value[0]);assertTrue(log.active());
 }
}
