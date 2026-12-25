package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class ReadonlyTest {
 private final Interpreter i=new Interpreter(100);
 @Test void queries() {assertEquals(List.of(true,false),i.executeObjects("[1] readonly dup rcheck exch wcheck"));}
 @Test void arrayAlias() {assertThrows(IllegalArgumentException.class,()->i.executeObjects("[1] dup readonly pop 0 2 put"));}
 @Test void dictionaryAlias() {assertThrows(IllegalArgumentException.class,()->i.executeObjects("1 dict dup readonly pop /x 2 put"));}
 @Test void readable() {assertEquals(List.of(1.0),i.execute("[1] readonly 0 get"));}
 @Test void executable() {assertEquals(List.of(3.0),i.execute("{1 2 add} readonly exec"));}
 @Test void matrixWrite() {assertThrows(IllegalArgumentException.class,()->i.executeObjects("matrix readonly currentmatrix"));}
}
