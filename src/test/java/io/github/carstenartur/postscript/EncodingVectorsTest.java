package io.github.carstenartur.postscript;

import static org.junit.jupiter.api.Assertions.*;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

class EncodingVectorsTest {
    @Test void resolvedHostFacesHaveRealOutlines(){
        var host=new io.github.carstenartur.postscript.render.Java2DFontMetrics();
        var vectors=new EncodingVectors();
        var latin=new HashSet<String>();
        for(var vector:new PsArray[]{vectors.standard,vectors.latin})
            for(Object entry:vector)latin.add(((Interpreter.Name)entry).text());
        latin.remove(".notdef");
        // Named glyphs available by reencoding or glyphshow.
        latin.addAll(java.util.List.of("Scaron","scaron","Zcaron","zcaron","Ydieresis","trademark","Euro"));
        for(String face:FontManager.STANDARD_FONTS){
            if(face.equals("Symbol")||face.equals("ZapfDingbats"))continue;
            for(String glyph:latin)assertOutline(host,face,glyph);
        }
        // The Symbol face is optional. Verify the entire vector when
        // a host supplies the Symbol private-use assembly pieces.
        if(host.canDisplay("Symbol",0xf8eb)){
            int checked=0;
            for(Object entry:HostGlyphs.symbol()){
                String glyph=((Interpreter.Name)entry).text();
                if(glyph.equals(".notdef"))continue;
                assertOutline(host,"Symbol",glyph);
                checked++;
            }
            assertEquals(189,checked);
            assertNotEquals(host.glyphText("Symbol","copyrightsans","©"),
                    host.glyphText("Symbol","copyrightserif","©"));
        }
    }

    private static void assertOutline(io.github.carstenartur.postscript.render.Java2DFontMetrics host,
                                      String face,String glyph){
        String key=face+" /"+glyph;
        String value=host.glyphText(face,glyph,HostGlyphs.text(glyph));
        assertTrue(host.canDisplay(face,value.codePointAt(0)),key);
        if(glyph.equals("space"))assertTrue(host.advance(face,value).x()>0,key);
        else assertFalse(host.outline(face,value).isEmpty(),key);
    }

    @Test void everyDefinedSelectorResolves(){
        var vectors=new EncodingVectors();
        var names=new HashSet<String>();
        for(var vector:new PsArray[]{vectors.standard,vectors.latin}){
            assertEquals(256,vector.size());
            int missing=0;
            for(Object entry:vector){
                String name=((Interpreter.Name)entry).text();
                if(name.equals(".notdef"))missing++;
                else {
                    names.add(name);
                    assertNotNull(HostGlyphs.text(name),name);
                }
            }
            assertEquals(vector==vectors.standard?107:51,missing);
        }
        assertEquals(222,names.size());
        for(int i=0;i<128;i++)if(i!=45)assertEquals(vectors.standard.get(i),vectors.latin.get(i));
        assertEquals("Ł",HostGlyphs.text("Lslash"));
        assertEquals("œ",HostGlyphs.text("oe"));
        assertEquals("˛",HostGlyphs.text("ogonek"));
        vectors.standard.set(65,null);
        assertNotNull(vectors.latin.get(65));
        assertNotNull(new EncodingVectors().standard.get(65));
    }
}
