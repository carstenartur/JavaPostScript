package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class Latin1TemplateTest {
    @Test void independentStorage(){
        var a=Latin1Encoding.create();
        var b=Latin1Encoding.create();
        assertEquals(256,a.size());
        assertEquals(a,b);
        assertSame(a.get(65),b.get(65));
        a.set(65,new Interpreter.Name("changed"));
        assertEquals(new Interpreter.Name("A"),b.get(65));
        assertEquals(b,Latin1Encoding.create());
    }
}
