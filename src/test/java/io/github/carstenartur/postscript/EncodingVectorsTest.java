package io.github.carstenartur.postscript;

import static org.junit.jupiter.api.Assertions.*;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

class EncodingVectorsTest {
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
