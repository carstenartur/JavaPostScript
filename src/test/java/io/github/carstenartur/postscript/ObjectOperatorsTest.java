package io.github.carstenartur.postscript;

import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ObjectOperatorsTest {
    @Test void strictNamesUseTextEvenForSystemNames(){
        for(var level:new LanguageLevel[]{LanguageLevel.LEVEL_2,LanguageLevel.LEVEL_3}){
            var files=new VirtualFileSystem(Map.of(),Set.of("%stdout"),100000);
            var vm=new Interpreter(100000,new PortableTrueType(),100000,100000,100000,null,null,files)
                    .withLanguageLevel(level);
            vm.executeObjects("1 setobjectformat /add 7 printobject");
            assertEquals("8001000f0307000300000008616464",HexFormat.of().formatHex(files.output("%stdout")));
        }
    }

    @Test void invalidGraphsFailBeforeOpeningOutput(){
        var vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.LEVEL_3);
        assertEquals("typecheck",assertThrows(IllegalArgumentException.class,
                ()->vm.executeObjects("1 1 packedarray 0 printobject")).getMessage());
        assertEquals("limitcheck",assertThrows(IllegalArgumentException.class,
                ()->vm.executeObjects("/a 1 array def a 0 a put a 0 printobject")).getMessage());
    }

    @Test void growthAcceptsLocalReferencesInGlobalMode(){
        var vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.LEVEL_2);
        assertEquals(java.util.List.of(5d),vm.execute(
                "/v [5] def true setglobal 1 v defineuserobject 1 execuserobject 0 get"));
    }
}
