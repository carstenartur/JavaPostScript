package io.github.carstenartur.postscript;
import io.github.carstenartur.postscript.render.PortableSvg;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PortableSvgTest {
 @Test void render() {String svg=PortableSvg.render("0 0 10 10 rectfill showpage",100,0,0,20,20);assertTrue(svg.contains("<path"));assertTrue(svg.endsWith("</svg>"));}
 @Test void budget() {assertThrows(IllegalArgumentException.class,()->PortableSvg.render("{} loop",100,0,0,20,20));}
 @Test void viewport() {assertThrows(IllegalArgumentException.class,()->PortableSvg.render("",100,0,0,0,20));}
}
