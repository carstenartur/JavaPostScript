package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GlobalModeTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void defaultLocal(){assertEquals(List.of(false),i.executeObjects("currentglobal"));}
 @Test void switching(){assertEquals(List.of(true,false),i.executeObjects("true setglobal currentglobal false setglobal currentglobal"));}
 @Test void localAllocation(){assertEquals(List.of(2.0),i.execute("true setglobal false setglobal 2 array length"));}
 @Test void globalArray(){assertEquals(List.of(2.0),i.execute("true setglobal 2 array length"));}
 @Test void survivesRestore(){assertEquals(List.of(9.0),i.execute("true setglobal 1 array false setglobal /a exch def save a 0 9 put restore a 0 get"));}
 @Test void globalDictionary(){assertEquals(List.of(9.0),i.execute("true setglobal 1 dict false setglobal /d exch def save d /k 9 put restore d /k get"));}
 @Test void localReferenceRejected(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("true setglobal 1 array false setglobal 0 1 array put"));}
}
