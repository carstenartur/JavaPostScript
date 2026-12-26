package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.Java2DFontMetrics;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CompositeAndType42Test {
    private final Interpreter i=new Interpreter(100000,new Java2DFontMetrics());
    // Original triangle outline, generated with FontTools; 1000 UPM, 600 advance.
    private static final String TTF="AAEAAAAKAIAAAwAgT1MvMkUhRDUAAAEoAAAAYGNtYXAADACUAAABkAAAADRnbHlmCHsoEQAAAcwAAAAWaGVhZC+zqDQAAACsAAAANmhoZWEFFgH2AAAA5AAAACRobXR4AlgAAAAAAYgAAAAGbG9jYQALAAAAAAHEAAAABm1heHAABAAFAAABCAAAACBuYW1lA6TMxwAAAeQAAAEdcG9zdNrbzuIAAAMEAAAALwABAAAAAQAA3uU1+18PPPUAAwPoAAAAAOdUskwAAAAA51SyTAAAAAAB9AK8AAAAAwACAAAAAAAAAAEAAAMg/zgAAAJYAAAAZAH0AAEAAAAAAAAAAAAAAAAAAAABAAEAAAACAAMAAQAAAAAAAgAAAAAAAAAAAAAAAAAAAAAAAwJYAZAABQAEAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAPz8/PwAAAEEAQQMg/zgAAAMgAMgAAAAAAAAAAAAAAAAAAAAgAAACWAAAAAAAAAAAAAIAAAADAAAAFAADAAEAAAAUAAQAIAAAAAQABAABAAAAQf//AAAAQf///8AAAQAAAAAAAAAAAAsAAAABAAAAAAH0ArwAAgAAMSEDAfT6ArwAAAAAAAoAfgABAAAAAAABABgAAAABAAAAAAACAAcAGAABAAAAAAADABYAHwABAAAAAAAEABgAAAABAAAAAAAGABYAHwADAAEECQABADAANQADAAEECQACAA4AZQADAAEECQADACwAcwADAAEECQAEADAANQADAAEECQAGACwAc1Bvc3RTY3JpcHQgVGVzdCBUcmlhbmdsZVJlZ3VsYXJQb3N0U2NyaXB0VGVzdFRyaWFuZ2xlAFAAbwBzAHQAUwBjAHIAaQBwAHQAIABUAGUAcwB0ACAAVAByAGkAYQBuAGcAbABlAFIAZQBnAHUAbABhAHIAUABvAHMAdABTAGMAcgBpAHAAdABUAGUAcwB0AFQAcgBpAGEAbgBnAGwAZQAAAAACAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAIAAAECCHRyaWFuZ2xlAA==";
    static String type42(){
        return "/enc 256 array def 0 1 255 { enc exch /.notdef put } for enc 65 /triangle put /Triangle << /FontType 42 /FontName /Triangle /FontMatrix [1 0 0 1 0 0] /FontBBox [0 0 500 700] /Encoding enc /CharStrings << /.notdef 0 /triangle 1 >> /sfnts [<"+HexFormat.of().formatHex(Base64.getDecoder().decode(TTF))+">] >> definefont 10 scalefont setfont ";
    }
    static String composite(int type){
        return "/Comp << /FontType 0 /FontMatrix [1 0 0 1 0 0] /FMapType "+type+" /Encoding [0 1] /FDepVector [/Courier findfont /Courier-Bold findfont] >> definefont 10 scalefont setfont ";
    }
    @Test void compositeMaps(){
        String[] data={"<00410142>","<41C2>","<004100C2>"};
        for(int j=0;j<data.length;j++){
            String ps=composite(j+2+(j>0?1:0));
            var width=i.execute(ps+data[j]+" stringwidth");assertEquals(12,width.getFirst(),.1);assertEquals(0,width.getLast());
            assertEquals(2,i.render(ps+"0 0 moveto "+data[j]+" show").drawings().size());
            assertEquals(List.of(5.0,0.0),i.execute(ps+"0 0 moveto "+data[j]+" [2 3] xshow currentpoint"));
        }
    }
    @Test void nestedCompositeAndPortableFont(){
        String nested=composite(2)+"/Outer << /FontType 0 /FontMatrix [1 0 0 1 0 0] /FMapType 2 /Encoding [0] /FDepVector [/Comp findfont] >> definefont 10 scalefont setfont ";
        var width=i.execute(nested+"<000041000142> stringwidth");assertEquals(12,width.getFirst(),.1);assertEquals(0,width.getLast());
        assertEquals(2,i.render(nested+"0 0 moveto <000041000142> show").drawings().size());
        var portable=new Interpreter(100000,new PortableTrueType());
        assertEquals(12,portable.execute(type42()+"(AA) stringwidth").getFirst(),.001);
        assertFalse(portable.render(type42()+"0 0 moveto (A) show").drawings().getFirst().path().isEmpty());
        assertThrows(IllegalArgumentException.class,()->new PortableTrueType().embeddedTrueType(new byte[8]));
    }
    static String verticalFont(){
        return "/enc 256 array def 0 1 255 { enc exch /.notdef put } for enc 65 /A put /F << /FontType 3 /FontMatrix [.1 0 0 .1 0 0] /FontBBox [0 0 10 10] /Encoding enc /WMode 1 /BuildGlyph {pop pop 10 0 0 0 8 8 0 -12 3 4 setcachedevice2 0 0 8 8 rectfill} >> definefont setfont ";
    }
    @Test void verticalCacheDevice(){
        var width=i.execute(verticalFont()+"(AA) stringwidth");
        assertEquals(0,width.getFirst());assertEquals(-2.4,width.getLast(),.00001);
        var page=i.render(verticalFont()+"10 10 moveto (A) show");
        var first=(GraphicsModel.Move)page.drawings().getFirst().path().getFirst();
        assertEquals(9.7,first.point().x(),.00001);assertEquals(9.6,first.point().y(),.00001);
    }
    @Test void embeddedTrueType(){
        var width=i.execute(type42()+"(AA) stringwidth");assertEquals(12,width.getFirst(),.05);assertEquals(0,width.getLast());
        var page=i.render(type42()+"0 0 moveto (A) show");
        assertEquals(1,page.drawings().size());assertFalse(page.drawings().getFirst().path().isEmpty());
        assertEquals(1,i.render(type42()+"0 0 moveto /triangle glyphshow").drawings().size());
        assertEquals(1,i.render(type42()+"0 0 moveto (A) false charpath fill").drawings().size());
        assertThrows(IllegalArgumentException.class,()->new Interpreter(100000).execute(type42()+"(A) stringwidth"));
    }
}
