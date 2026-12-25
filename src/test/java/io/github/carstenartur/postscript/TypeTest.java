package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class TypeTest {
 private final Interpreter i=new Interpreter(100);
 @Test void numbers() {assertEquals(List.of(true,true),i.executeObjects("1 type /integertype eq 1.5 type /realtype eq"));}
 @Test void composites() {assertEquals(List.of(true,true,true),i.executeObjects("[] type /arraytype eq {} type /arraytype eq 1 dict type /dicttype eq"));}
 @Test void scalars() {assertEquals(List.of(true,true,true,true),i.executeObjects("true type /booleantype eq (a) type /stringtype eq /a type /nametype eq null type /nulltype eq"));}
 @Test void operators() {assertEquals(List.of(true,true),i.executeObjects("/add load type /operatortype eq mark type /marktype eq exch pop"));}
}
