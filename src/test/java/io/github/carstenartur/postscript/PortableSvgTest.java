package io.github.carstenartur.postscript;
import io.github.carstenartur.postscript.render.PortableSvg;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PortableSvgTest {
 @Test void render() {String svg=PortableSvg.render("0 0 10 10 rectfill showpage",100,0,0,20,20);assertTrue(svg.contains("<path"));assertTrue(svg.endsWith("</svg>"));}
 @Test void viewportTranslationIsStableAcrossSignedZeros() {
   String zero=PortableSvg.render("",100,0,0,20,20);
   assertEquals(zero,PortableSvg.render("",100,-0.0,0,20,20));
   assertTrue(zero.contains("matrix(1 0 0 -1 0.0 20.0)"));
   assertTrue(PortableSvg.render("",100,1.25,0,20,20).contains("matrix(1 0 0 -1 -1.25 20.0)"));
 }
 @Test void imageMatrixHasCanonicalZeroes() {
   String svg=PortableSvg.render("2 1 8 [2 0 0 -1 0 1] <00FF> image",1000,0,0,20,20);
   assertTrue(svg.contains("matrix(0.5 0.0 0.0 -1.0 0.0 1.0)"),svg);
 }
 @Test void budget() {assertThrows(IllegalArgumentException.class,()->PortableSvg.render("{} loop",100,0,0,20,20));}
 @Test void viewport() {assertThrows(IllegalArgumentException.class,()->PortableSvg.render("",100,0,0,0,20));}
}
