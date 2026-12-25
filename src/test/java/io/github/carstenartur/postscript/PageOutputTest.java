package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PageOutputTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void single() {assertEquals(1,i.render("0 0 10 10 rectfill showpage").drawings().size());}
 @Test void multiple() {assertEquals(2,i.renderPages("0 0 10 10 rectfill showpage 0 0 20 20 rectfill showpage").size());}
 @Test void blank() {assertEquals(2,i.renderPages("showpage showpage").size());}
 @Test void rejectMultiple() {assertThrows(IllegalArgumentException.class,()->i.render("showpage showpage"));}
}
