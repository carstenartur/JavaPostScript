package io.github.carstenartur.postscript.eps;
import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.render.*;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class EpsReaderTest {
 private final Interpreter interpreter=new Interpreter(1000);
 private EpsReader.Document read(String s) {
   return new EpsReader(interpreter,10000).read(("%!PS-Adobe-3.0 EPSF-3.0\n"+s).getBytes(StandardCharsets.ISO_8859_1));
 }
 @Test void render() {
   var doc=read("%%BoundingBox: -10 -20 90 80\n%%EndComments\n0 0 moveto 10 10 lineto stroke");
   assertEquals(new Viewport(-10,-20,100,100),doc.viewport());
   assertEquals(1,doc.interpret(interpreter).drawings().size());
 }
 @Test void hires() {assertEquals(new Viewport(0.5,0.5,9,9),read("%%BoundingBox: 0 0 10 10\n%%HiResBoundingBox: .5 .5 9.5 9.5").viewport());}
 @Test void trailer() {assertEquals(new Viewport(0,0,10,20),read("%%BoundingBox: (atend)\n%%EndComments\n%%Trailer\n%%BoundingBox: 0 0 10 20").viewport());}
 @Test void nested() {assertEquals(new Viewport(0,0,10,20),read("%%BoundingBox: (atend)\n%%EndComments\n%%BeginDocument: nested\n%%Trailer\n%%BoundingBox: 0 0 1 1\n%%EndDocument\n%%Trailer\n%%BoundingBox: 0 0 10 20").viewport());}
 @Test void missing() {assertThrows(IllegalArgumentException.class,()->read("%%EndComments"));}
 @Test void binary() {assertThrows(IllegalArgumentException.class,()->read("%%BoundingBox: 0 0 10 10\n%%BeginBinary: 10"));}
 @Test void limit() {assertThrows(IllegalArgumentException.class,()->new EpsReader(interpreter,1).read(new byte[2]));}
 @Test void lineEndingsAndTrailingLines() {
   var reader=new EpsReader(interpreter,10000);
   for(String sep:new String[]{"\r","\n","\r\n"}) {
     for(String suffix:new String[]{"",sep,sep+sep}) {
       String source=String.join(sep,"%!PS-Adobe-3.0 EPSF-3.0","%%BoundingBox: (atend)","% comment","%%BeginDocument: nested","","%%BoundingBox: 0 0 1 1","%%EndDocument","0 0 moveto","%%Trailer","%%BoundingBox: 0 0 10 20")+suffix;
       var doc=reader.readStreaming(source.getBytes(StandardCharsets.ISO_8859_1));
       assertEquals(new Viewport(0,0,10,20),doc.viewport());
       assertEquals(source,doc.source());
     }
   }
 }
 @Test void headerCannotSpanLines() {
   var reader=new EpsReader(interpreter,10000);
   assertThrows(IllegalArgumentException.class,()->reader.readStreaming("%!PS-Adobe-3.0\n% EPSF-3.0\n%%BoundingBox: 0 0 10 10".getBytes(StandardCharsets.ISO_8859_1)));
 }
 @Test void emptyLineEndsHeader() {
   assertThrows(IllegalArgumentException.class,()->read("\n%%BoundingBox: 0 0 10 10"));
 }
 @Test void nestedBinaryStillRejected() {
   assertThrows(IllegalArgumentException.class,()->read("%%BoundingBox: 0 0 10 10\n%%BeginDocument: nested\n%%BeginData: 10\n%%EndDocument"));
 }
}
