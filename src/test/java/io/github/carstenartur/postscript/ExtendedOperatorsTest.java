package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.Java2DFontMetrics;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExtendedOperatorsTest {
    private final Interpreter i=new Interpreter(100000,new PortableTrueType());
    private static List<Object> objects(Interpreter interpreter,String ps){
        return interpreter.executeObjects(ps).stream().map(v->v instanceof PsString?v.toString():v).toList();
    }
    private static VirtualFileSystem files(){return new VirtualFileSystem(Map.of("input",new byte[]{65}),Set.of("output","renamed","%stdout"),100000);}
    private static Interpreter withFiles(VirtualFileSystem files){return new Interpreter(100000,new Java2DFontMetrics(),100000,100000,100000,null,null,files);}
    @Test void searchAndAliasing(){
        assertEquals(List.of("def","bc","a",true,"bc","a",true),objects(i,"(abcdef) (bc) search (abc) (a) anchorsearch"));
        assertEquals(List.of("abc",false,"abc",false),objects(i,"(abc) (xx) search (abc) (b) anchorsearch"));
        assertEquals(List.of("aXcd"),objects(i,"/s (abcd) def s 1 2 getinterval 0 88 put s"));
        assertEquals(List.of("aabc"),objects(i,"/s (abcd) def s 1 s 0 3 getinterval putinterval s"));
        assertEquals(List.of(12d),objects(i,"12 dict maxlength"));
        var program=i.compile("/s (abc) def s 0 1 getinterval 0 88 put s");
        assertEquals(List.of("Xbc"),i.executeObjects(program));assertEquals(List.of("Xbc"),i.executeObjects(program));
        assertEquals(List.of("abc"),i.executeStreaming("/s (abc) def /v save def s 0 1 getinterval 0 88 put v restore s"));
    }
    @Test void outputFilesAndJobs(){
        var fs=files();var j=withFiles(fs);
        j.executeObjects("(abc) = /abc == [1 true (x)] == /f (output) (w) file def f <0AFF> writehexstring f closefile (output) (renamed) renamefile");
        assertEquals("abc\n/abc\n[1 true (x)]\n",new String(fs.output("%stdout"),StandardCharsets.ISO_8859_1));
        assertEquals("0aff",new String(fs.output("renamed"),StandardCharsets.ISO_8859_1));
        assertNull(fs.output("output"));
        assertEquals(List.of("renamed"),objects(j,"(ren*) {} 20 string filenameforall"));
        j.executeObjects("(renamed) deletefile");assertNull(fs.output("renamed"));
        assertThrows(IllegalArgumentException.class,()->j.executeObjects("(input) deletefile"));
        assertThrows(IllegalArgumentException.class,()->j.executeObjects("(%ram%) << /Mounted false >> setdevparams (input) (r) file"));
        assertEquals(List.of(9d,false,3d),objects(i,"1 {9} defineuserobject 1 execuserobject 1 undefineuserobject false 0 startjob languagelevel quit 99"));
    }
    @Test void graphicsStateAndPaths(){
        assertEquals(List.of(0d,1d,.5d,true),objects(i,"0 setgray /g gstate def 1 setgray g setgstate currentgray 1 setgray g currentgstate pop 0 setgray g setgstate currentgray .5 setsmoothness currentsmoothness true setstrokeadjust currentstrokeadjust"));
        String path="{0 0 20 20 setbbox 0 0 moveto 10 0 lineto 10 10 lineto 0 10 lineto closepath}";
        assertEquals(List.of(true,false,true),objects(i,path+" uappend 5 5 infill 15 15 ineofill 5 5 "+path+" inufill"));
        assertEquals(1,i.render(path+" ufill").drawings().size());
        assertEquals(1,i.render("[[0 0 20 20 0 0 10 0 10 10] <000103030A>] ufill").drawings().size());
        assertEquals(1,i.render(path+" uappend false upath newpath ufill").drawings().size());
        assertEquals(1,i.render(path+" ustrokepath fill").drawings().size());
        assertEquals(1,i.render("clipsave 0 0 2 2 rectclip cliprestore 0 0 10 10 rectfill").drawings().size());
        assertEquals(0,i.render("nulldevice 0 0 10 10 rectfill").drawings().size());
        assertEquals(1,i.render("<< /FormType 1 /BBox [0 0 10 10] /Matrix [1 0 0 1 0 0] /PaintProc {pop 0 0 10 10 rectfill} >> execform").drawings().size());
    }
    @Test void paramsAndCompoundCopy(){
        assertEquals(List.of(345d,12d,345d,new Interpreter.Name("A")),objects(i,"mark 12 345 setcacheparams currentcacheparams exch pop exch pop exch pop 12 345 /StandardEncoding findencoding 65 get"));
        assertEquals(List.of(200d),objects(i,"<< /MaxOpStack 200 >> setuserparams /MaxOpStack getuserparam"));
        assertEquals(List.of("abc",3d),objects(i,"(abc) 5 string copy [1 2 3] 5 array copy length"));
        assertThrows(IllegalArgumentException.class,()->i.executeObjects("<< /Password 0 >> setsystemparams"));
    }
    @Test void transferAndColorState(){
        var drawing=i.render("{1 exch sub} settransfer 0 setgray 0 0 10 10 rectfill").drawings().getFirst();
        assertEquals(new GraphicsModel.Color(1,1,1),drawing.color());
        assertEquals(List.of(0d,true,true),objects(i,".5 currentblackgeneration exec true setoverprint currentoverprint true setoverprintmode currentoverprintmode"));
        assertEquals(List.of(70d,30d),objects(i,"70 30 {pop} setscreen currentscreen pop"));
        var rendered=i.render("true setoverprint true setoverprintmode 1 0 0 0 setcmykcolor 0 0 10 10 rectfill").drawings().getFirst();
        assertNotNull(rendered.ink());
    }
    @Test void binaryObjectSequence(){
        var fs=files();var j=withFiles(fs);var hex=HexFormat.of();
        j.executeObjects("1 setobjectformat 123 7 printobject (abc) 8 printobject true 9 printobject /foo 10 printobject [12 (x) false] 11 printobject 1.25 12 printobject");
        assertEquals("8001000c010700000000007b8001000f05080003000000086162638001000c04090000000000018001000f030a000300000008666f6f80010025090b000300000008010000000000000c05000001000000200400000000000000788001000c020c00003fa00000",hex.formatHex(fs.output("%stdout")));
        j.executeObjects("2 setobjectformat /f (output) (w) file def f 123 7 writeobject f closefile");
        assertEquals("81010c00010700007b000000",hex.formatHex(fs.output("output")));
        assertThrows(IllegalArgumentException.class,()->j.executeObjects("0 setobjectformat 1 0 printobject"));
        assertThrows(IllegalArgumentException.class,()->j.executeObjects("1 256 printobject"));
    }
    static String cidFont(){
        return CompositeAndType42Test.type42()+" /CID << /CIDFontType 2 /CIDCount 2 /CIDMap <0001> /GDBytes 1 /FontMatrix [1 0 0 1 0 0] /sfnts /Triangle findfont /sfnts get >> /CIDFont defineresource pop ";
    }
    @Test void identityAndExplicitCmap(){
        String base=cidFont();
        String identity=base+"/Comp /Identity-H [/CID] composefont 10 scalefont setfont ";
        assertEquals(12,i.execute(identity+"<00010001> stringwidth").getFirst(),.001);
        assertEquals(2,i.render(identity+"0 0 moveto <00010001> show").drawings().size());
        String mapped=base+"/CIDInit /ProcSet findresource begin 10 dict begin begincmap 1 begincodespacerange <10> <20> endcodespacerange 1 begincidchar <15> 1 endcidchar 1 begincidrange <18> <19> 0 endcidrange endcmap /Local currentdict /CMap defineresource pop end end /Comp /Local [/CID] composefont 10 scalefont setfont ";
        assertEquals(12,i.execute(mapped+"<1519> stringwidth").getFirst(),.001);
        assertThrows(IllegalArgumentException.class,()->i.execute(mapped+"<30> stringwidth"));
    }
}
