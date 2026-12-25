package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PsArrayTest {
 @Test void overlap(){var a=new PsArray(new Object[]{1,2,3,4});a.copyFrom(1,a.subList(0,3));assertEquals(List.of(1,1,2,3),a);}
 @Test void nested(){var a=new PsArray(new Object[]{1,2,3,4});a.subList(1,4).subList(1,2).set(0,9);assertEquals(9,a.get(2));}
 @Test void fixed(){var a=new PsArray(new Object[]{1});assertThrows(UnsupportedOperationException.class,()->a.add(2));}
 @Test void range(){var a=new PsArray(new Object[]{1});assertThrows(IndexOutOfBoundsException.class,()->a.copyFrom(1,a));}
}
