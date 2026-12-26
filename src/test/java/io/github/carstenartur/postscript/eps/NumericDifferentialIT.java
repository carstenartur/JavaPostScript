package io.github.carstenartur.postscript.eps;

import io.github.carstenartur.postscript.Interpreter;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NumericDifferentialIT {
    @Test void stringSavePrograms() throws Exception {
        var programs=new ArrayList<String>();
        for(int b=0;b<=255;b+=17){
            String hex=String.format(Locale.ROOT,"%02X",b);
            String prefix="/s (ABC) def save ";
            String suffix=" restore s 1 get";
            programs.add(prefix+"s 1 "+b+" put"+suffix);
            programs.add(prefix+"s 1 <"+hex+"> putinterval"+suffix);
            programs.add(prefix+"<"+hex+"> s 1 1 getinterval copy pop"+suffix);
            programs.add(prefix+"("+hex+") /ReusableStreamDecode filter s 1 1 getinterval readhexstring pop pop"+suffix);
        }
        compare(programs,"string-save-differential");
    }
    @Test void radixPrograms() throws Exception {
        var programs=new ArrayList<String>();
        for(int base=2;base<=36;base++){
            var literal=base+"#"+Integer.toString(12345,base);
            programs.add(literal);
            programs.add("("+literal.toUpperCase(Locale.ROOT)+" rest) cvi");
            programs.add("("+literal+") cvr");
        }
        compare(programs,"radix-differential");
    }
    @Test void compareNumericPrograms() throws Exception {
        var random=new Random(20261225L);
        var programs=new ArrayList<String>();
        for(int i=0;i<100;i++) {
            int a=random.nextInt(201)-100,b=random.nextInt(99)+1;
            for(String op:List.of("add","sub","mul","div","idiv","mod"))
                programs.add(a+" "+b+" "+op);
            programs.add(b+" sqrt");
            programs.add(a+" sin");
            programs.add(a+" cos");
            programs.add(a+" "+b+" atan");
        }
        compare(programs,"numeric-differential");
    }
    @Test void compareMatrices() throws Exception {
        var random=new Random(20261226L);
        var programs=new ArrayList<String>();
        for(int i=0;i<100;i++) {
            int a=random.nextInt(7)+1,d=random.nextInt(7)+1,b=random.nextInt(3),c=random.nextInt(3);
            if(a*d==b*c) d+=3;
            String m="["+a+" "+b+" "+c+" "+d+" "+(random.nextInt(21)-10)+" "+(random.nextInt(21)-10)+"]";
            String point=(random.nextInt(41)-20)+" "+(random.nextInt(41)-20)+" ";
            for(String op:List.of("transform","dtransform","itransform","idtransform")) {
                programs.add(point+m+" "+op+" pop");
                programs.add(point+m+" "+op+" exch pop");
            }
            programs.add(point+m+" matrix invertmatrix transform pop");
            programs.add(point+m+" matrix invertmatrix transform exch pop");
        }
        compare(programs,"matrix-differential");
    }
    @Test void compareStackPrograms() throws Exception {
        var random=new Random(20261227L);
        var programs=new ArrayList<String>();
        for(int i=0;i<100;i++) {
            int a=random.nextInt(201)-100,b=random.nextInt(201)-100,c=random.nextInt(201)-100;
            String two=a+" "+b+" ",three=two+c+" ";
            programs.add(a+" dup add");
            programs.add(two+"exch sub");
            programs.add(three+"pop sub");
            programs.add(three+"count 4 1 roll pop pop pop");
            programs.add(three+"2 index 4 1 roll pop pop pop");
            programs.add(three+"3 1 roll pop sub");
            programs.add(three+"3 -1 roll pop sub");
            programs.add(two+"2 copy add add add");
            programs.add(a+" mark "+two+"counttomark 4 1 roll cleartomark add");
            programs.add(a+" mark "+two+"cleartomark");
        }
        compare(programs,"stack-differential");
    }
    @Test void compareCompositePrograms() throws Exception {
        var random=new Random(20261228L);
        var programs=new ArrayList<String>();
        for(int i=0;i<100;i++) {
            int a=random.nextInt(201)-100,b=random.nextInt(201)-100,c=random.nextInt(201)-100;
            String array="["+a+" "+b+" "+c+"]";
            programs.add(array+" 1 get");
            programs.add(array+" length");
            programs.add(array+" dup 1 "+a+" put 1 get");
            programs.add(array+" aload pop add add");
            programs.add(a+" "+b+" "+c+" 3 array astore 2 get");
            programs.add("1 dict dup /k "+a+" put /k get");
            programs.add("<< /k "+a+" /v "+b+" >> length");
            programs.add("1 dict begin /k "+a+" def k end");
            programs.add("1 dict dup /k "+a+" put dup /k undef length");
            programs.add("1 dict dup /k "+a+" put /k known {1} {0} ifelse");
        }
        compare(programs,"composite-differential");
    }
    @Test void compareControlPrograms() throws Exception {
        var random=new Random(20261229L);
        var programs=new ArrayList<String>();
        for(int i=0;i<100;i++) {
            int a=random.nextInt(201)-100,b=random.nextInt(201)-100,n=random.nextInt(20)+1;
            programs.add(a+" "+b+" lt {1} {0} ifelse");
            programs.add(a+" "+b+" ge {1} {0} ifelse");
            programs.add(a+" true {1 add} if");
            programs.add(a+" false {1 add} if");
            programs.add(a+" "+n+" {1 add} repeat");
            programs.add("0 1 1 "+n+" {add} for");
            programs.add("0 "+n+" -1 1 {add} for");
            programs.add("0 ["+a+" "+b+"] {add} forall");
            programs.add("0 {1 add dup "+n+" ge {exit} if} loop");
            programs.add("/p {"+a+" add} bind def "+b+" /p load exec");
        }
        compare(programs,"control-differential");
    }
    @Test void compareCombinedPrograms() throws Exception {
        var random=new Random(20261230L);
        var programs=new ArrayList<String>();
        for(int i=0;i<10000;i++) {
            var program=new StringBuilder(Integer.toString(random.nextInt(101)-50));
            for(int j=0;j<8;j++) {
                int n=random.nextInt(21)-10;
                switch(random.nextInt(8)) {
                    case 0 -> program.append(" ").append(n).append(" add");
                    case 1 -> program.append(" ").append(n).append(" sub");
                    case 2 -> program.append(" ").append(random.nextInt(3)-1).append(" mul");
                    case 3 -> program.append(" dup add");
                    case 4 -> program.append(" ").append(n).append(" exch sub");
                    case 5 -> program.append(" dup 0 lt {neg} if");
                    case 6 -> program.append(" ").append(random.nextInt(4)).append(" {1 add} repeat");
                    case 7 -> program.append(" ").append(n).append(" 2 array astore aload pop add");
                    default -> throw new AssertionError();
                }
            }
            programs.add(program.toString());
        }
        compare(programs,"combined-differential");
    }
    @Test void compareGraphicsCoordinates() throws Exception {
        var random=new Random(20261231L);
        var programs=new ArrayList<String>();
        for(int i=0;i<100;i++) {
            int x=random.nextInt(41)-20,y=random.nextInt(41)-20;
            int dx=random.nextInt(21)-10,dy=random.nextInt(21)-10;
            String start="matrix setmatrix newpath "+x+" "+y+" moveto ";
            String delta=dx+" "+dy+" ";
            for(String suffix:List.of("currentpoint",delta+"rmoveto currentpoint",
                    delta+"rlineto currentpoint",delta+"rlineto closepath currentpoint",
                    "gsave "+delta+"translate currentpoint grestore")) {
                // Restore graphics state after extracting the coordinate pair, not before.
                programs.add(start+suffix+" pop");
                programs.add(start+suffix+" exch pop");
            }
        }
        compare(programs,"graphics-coordinate-differential");
    }
    @Test void compareRandomState() throws Exception {
        var programs=new ArrayList<String>();
        for(int seed:new int[]{0,1,2,-1,-2,100,2147483647,-2147483647,Integer.MIN_VALUE}){
            String init=seed+" srand ";
            programs.add(init+"rrand");
            programs.add(init+"rand");
            programs.add(init+"rand pop rand");
            programs.add(init+"save rand pop restore rrand");
        }
        compare(programs,"random-differential");
    }
    @Test void compareVmPrograms() throws Exception {
        var random=new Random(20270101L);
        var programs=new ArrayList<String>();
        for(int i=0;i<100;i++) {
            int a=random.nextInt(201)-100,b=random.nextInt(201)-100;
            programs.add("/x "+a+" def save /x "+b+" def restore x");
            programs.add("/a ["+a+" 0] def save a 0 "+b+" put restore a 0 get");
            programs.add("/d << /k "+a+" >> def save d /k "+b+" put restore d /k get");
            programs.add("/d << /k "+a+" >> def save d /k undef restore d /k get");
            programs.add("/d 1 dict def save d /k "+b+" put restore d length");
            programs.add("/x "+a+" def save /x "+b+" def save /x 0 def restore restore x");
            programs.add("/a ["+a+" 0] def save a 0 1 getinterval 0 "+b+" put restore a 0 get");
            programs.add("/a ["+a+" 0] def save a 0 ["+b+"] putinterval restore a 0 get");
            programs.add("2 setlinewidth save 5 setlinewidth restore currentlinewidth");
            programs.add("matrix setmatrix save 2 3 translate restore 0 0 transform pop");
        }
        compare(programs,"vm-differential");
    }
    private static void compare(List<String> programs,String name) throws Exception {
        Path dir=Files.createDirectories(Path.of("target/corpus"));
        Path source=dir.resolve(name+".ps"), output=dir.resolve(name+".txt");
        Files.writeString(source,String.join(" ==\n",programs)+" ==\n");
        var process=new ProcessBuilder(System.getProperty("ghostscript.executable","gs"),
            "-q","-dSAFER","-dBATCH","-dNOPAUSE","-dNODISPLAY",source.toAbsolutePath().toString())
            .redirectErrorStream(true).redirectOutput(output.toFile()).start();
        if(!process.waitFor(30,TimeUnit.SECONDS)) {process.destroyForcibly();fail("Ghostscript timeout");}
        assertEquals(0,process.exitValue(),Files.readString(output));
        var lines=Files.readAllLines(output);
        assertEquals(programs.size(),lines.size());
        var interpreter=new Interpreter(1000);
        var report=new ArrayList<String>();
        report.add("program\treference\tactual\tabsolute_error\tstatus");
        int failures=0;
        for(int i=0;i<programs.size();i++) {
            String program=programs.get(i);
            double expected=Double.parseDouble(lines.get(i).trim());
            var result=interpreter.execute(program);
            assertEquals(1,result.size(),program);
            double actual=result.getFirst(),error=Math.abs(expected-actual);
            // Ghostscript == prints limited precision and its reals need not be doubles.
            boolean exact=name.equals("string-save-differential")||name.equals("radix-differential")||name.equals("random-differential")||name.equals("vm-differential")||name.equals("combined-differential")||name.equals("control-differential")||name.equals("composite-differential")||name.equals("stack-differential")||program.endsWith(" add")||program.endsWith(" sub")||program.endsWith(" mul")||program.endsWith(" idiv")||program.endsWith(" mod");
            double tolerance=exact?0:Math.max(1e-6,Math.abs(expected)*1e-5);
            boolean ok=Double.isFinite(actual)&&error<=tolerance;
            if(!ok) failures++;
            report.add(program+"\t"+expected+"\t"+actual+"\t"+error+"\t"+(ok?"PASS":"FAIL"));
        }
        Files.write(dir.resolve(name+".tsv"),report);
        System.out.println(name+" cases: "+programs.size()+", failures: "+failures);
        assertEquals(0,failures,"See "+name+".tsv");
    }
}
