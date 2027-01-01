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
    static String stateful(int type){
        String fixture="/enc 256 array def 0 1 255 {enc exch /A put} for /F << /FontType 3 /FontName /F /FontMatrix [.001 0 0 .001 0 0] /FontBBox [0 0 500 700] /Encoding enc /BuildGlyph {pop pop 600 0 setcharwidth 0 0 500 700 rectfill} >> definefont pop ";
        return fixture+composite(type).replace("/Courier-Bold findfont","/F findfont 1.5 scalefont").replace("/Courier findfont","/F findfont");
    }
    @Test void statefulComposite(){
        for(int type:new int[]{3,8}){
            String switchText=type==3?"<41FF014142FF0043>":"<410E41420F43>";
            String ps=stateful(type);
            assertEquals(30,i.execute(ps+switchText+" stringwidth").getFirst(),.15);
            assertEquals(4,i.render(ps+"0 0 moveto "+switchText+" show").drawings().size());
            assertEquals(List.of(10.0,0.0),i.execute(ps+"0 0 moveto "+switchText+" [1 2 3 4] xshow currentpoint"));
            assertEquals(List.of(65.0,65.0,66.0,67.0),i.execute(ps+switchText+" {pop pop} cshow"));
        }
        assertThrows(IllegalArgumentException.class,()->i.execute(stateful(3)+"<FF> stringwidth"));
        assertEquals(0,i.execute(stateful(3)+"<FF01> stringwidth").getFirst());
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
    @Test void trueTypeCollectionFaces(){
        byte[] source=Base64.getDecoder().decode(TTF);
        int faceA=20,faceB=faceA+source.length;
        var collection=java.nio.ByteBuffer.allocate(faceB+source.length);
        collection.putInt(0x74746366).putInt(0x10000).putInt(2).putInt(faceA).putInt(faceB);
        for(int offset:new int[]{faceA,faceB}){
            collection.position(offset);collection.put(source);
            int tables=Short.toUnsignedInt(collection.getShort(offset+4));
            for(int j=0;j<tables;j++){int pos=offset+12+j*16;int tableOffset=collection.getInt(pos+8);collection.putInt(pos+8,tableOffset+offset);}
        }
        // Face 1 has a different advance for glyph 1.
        int count=Short.toUnsignedInt(collection.getShort(faceB+4));
        for(int j=0;j<count;j++){int pos=faceB+12+j*16;if(collection.getInt(pos)==0x686d7478)collection.putShort(collection.getInt(pos+8),(short)800);}
        var provider=new PortableTrueType();
        assertEquals(.6,provider.embeddedTrueType(collection.array(),0).glyph(1,true).advance().x(),.001);
        assertEquals(.8,provider.embeddedTrueType(collection.array(),1).glyph(1,true).advance().x(),.001);
        assertThrows(IllegalArgumentException.class,()->provider.embeddedTrueType(collection.array(),2));
        String ps=type42().replace(HexFormat.of().formatHex(source),HexFormat.of().formatHex(collection.array())).replace("/FontType 42","/FontType 42 /FontIndex 1");
        var portable=new Interpreter(100000,provider,100000,1000,1000,null,null,null,new PortablePathResolver());
        assertEquals(8,portable.execute(ps+"(A) stringwidth").getFirst(),.001);
    }
    @Test void cffOpenTypeAndCollection() throws Exception {
        byte[] cff,ttc;
        try(var in=getClass().getResourceAsStream("/portable-font/synthetic.otf")){assertNotNull(in);cff=in.readAllBytes();}
        try(var in=getClass().getResourceAsStream("/portable-font/synthetic.ttc")){assertNotNull(in);ttc=in.readAllBytes();}
        var provider=new PortableTrueType();var host=new Java2DFontMetrics();
        for(int glyph=1;glyph<=2;glyph++){
            var nativeGlyph=provider.embeddedTrueType(cff).glyph(glyph,true);
            var desktop=host.embeddedTrueType(cff).glyph(glyph,true);
            assertEquals(desktop.advance().x(),nativeGlyph.advance().x(),.001);
            assertFalse(nativeGlyph.path().isEmpty());
            assertEquals(glyph==2,nativeGlyph.path().stream().anyMatch(segment->segment instanceof GraphicsModel.Curve));
        }
        assertEquals(.8,provider.embeddedTrueType(ttc,1).glyph(1,true).advance().x(),.001);
        assertEquals(.8,host.embeddedTrueType(ttc,1).glyph(1,true).advance().x(),.001);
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
        var single=type42().replace("/FontType 42","/FontType 42 /WMode 1");
        assertEquals(i.execute(type42()+"(A) stringwidth"),i.execute(single+"(A) stringwidth"));
        var width=i.execute(type42()+"(AA) stringwidth");assertEquals(12,width.getFirst(),.05);assertEquals(0,width.getLast());
        var page=i.render(type42()+"0 0 moveto (A) show");
        assertEquals(1,page.drawings().size());assertFalse(page.drawings().getFirst().path().isEmpty());
        assertEquals(1,i.render(type42()+"0 0 moveto /triangle glyphshow").drawings().size());
        assertEquals(1,i.render(type42()+"0 0 moveto (A) false charpath fill").drawings().size());
        assertThrows(IllegalArgumentException.class,()->new Interpreter(100000).execute(type42()+"(A) stringwidth"));
    }
}
