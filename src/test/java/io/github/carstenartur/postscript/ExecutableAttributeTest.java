package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ExecutableAttributeTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void name(){assertEquals(List.of(42.0),i.execute("/x 42 def /x cvx exec"));}
 @Test void array(){assertEquals(List.of(42.0),i.execute("[42] cvx exec"));}
 @Test void flags(){assertEquals(List.of(false,true,false),i.executeObjects("/x xcheck /x cvx xcheck {1} cvlit xcheck"));}
 @Test void literal(){assertEquals(List.of(42.0),i.execute("{42} cvlit 0 get"));}
}
