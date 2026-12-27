import io.github.carstenartur.postscript.*;
import io.github.carstenartur.postscript.render.*;
import java.util.*;
public class Widths{
 public static void main(String[] args)throws Exception{
  var ps=new Interpreter(100000,new Java2DFontMetrics());
  for(String name:List.of("Helvetica","Helvetica-Bold","Helvetica-Oblique","Helvetica-BoldOblique","Times-Roman","Times-Italic","Times-Bold","Times-BoldItalic","Courier","Courier-Bold","Courier-Oblique","Courier-BoldOblique","Symbol","Palatino-Roman","NewCenturySchlbk-Roman","Bookman-Light")){
   var init="/"+name+" 1000 selectfont ";
   var gs=new ProcessBuilder("gs","-q","-dSAFER","-dNODISPLAY","-dBATCH","-c",init+"32 1 126 {1 string dup 0 4 -1 roll put stringwidth pop =} for").redirectErrorStream(true).start();
   var lines=gs.inputReader().lines().toList();if(gs.waitFor()!=0||lines.size()!=95)throw new IllegalArgumentException(name);
   for(int i=32;i<127;i++){
    String input=init+"<"+Integer.toHexString(i)+"> stringwidth pop";
    try{System.out.println(name+" "+i+" "+ps.execute(input).getFirst()+" "+lines.get(i-32));}
    catch(IllegalArgumentException ex){System.out.println(name+" "+i+" NA "+lines.get(i-32));}
   }
  }
 }
}
