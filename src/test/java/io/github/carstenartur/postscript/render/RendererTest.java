package io.github.carstenartur.postscript.render;
import io.github.carstenartur.postscript.Interpreter;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class RendererTest {
 private static final Viewport VIEW=new Viewport(0,0,100,100);
 private static final String TRIANGLE="1 0 0 setrgbcolor 10 10 moveto 90 10 lineto 50 90 lineto closepath fill";
 @Test void rasterFill() {
   var image=new Java2DRenderer(1,10000).render(new Interpreter(100).render(TRIANGLE),VIEW);
   assertEquals(0xffff0000,image.getRGB(50,50));
   assertEquals(0,image.getRGB(0,0));
 }
 @Test void svgFill() throws Exception {
   var svg=new SvgRenderer().render(new Interpreter(100).render(TRIANGLE),VIEW);
   var factory=javax.xml.parsers.DocumentBuilderFactory.newInstance();
   factory.setNamespaceAware(true);
   var doc=factory.newDocumentBuilder().parse(new org.xml.sax.InputSource(new java.io.StringReader(svg)));
   assertEquals("svg",doc.getDocumentElement().getLocalName());
   assertEquals(1,doc.getElementsByTagNameNS("http://www.w3.org/2000/svg","path").getLength());
 }
 @Test void rasterLimit() {
   assertThrows(IllegalArgumentException.class,()->new Java2DRenderer(2,10000).render(new Interpreter(100).render(TRIANGLE),VIEW));
 }
 @Test void anisotropicStroke() {
   var page=new Interpreter(100).render("2 3 scale 2 setlinewidth 10 10 moveto 20 10 lineto stroke");
   var image=new Java2DRenderer(1,10000).render(page,VIEW);
   assertEquals(0xff000000,image.getRGB(30,72));
   assertEquals(0,image.getRGB(30,75));
   assertTrue(new SvgRenderer().render(page,VIEW).contains("matrix(2.0 0.0 0.0 3.0"));
 }
 @Test void viewportValidation() {assertThrows(IllegalArgumentException.class,()->new Viewport(0,0,0,1));}
}
