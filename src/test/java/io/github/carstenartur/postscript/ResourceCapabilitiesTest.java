package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** PLRM §§3.9.2, 3.13, 5.8, 7.4 and Appendices A, D. */
class ResourceCapabilitiesTest {
    private static final ChameleonDecoder READER=new ChameleonDecoder(){
        @Override public ChameleonFont.Master readMaster(byte[] data,Runnable tick){throw new AssertionError();}
        @Override public List<ChameleonFont.Descriptor> readDescriptors(
                ChameleonFont.Master master,byte[] data,Runnable tick){throw new AssertionError();}
    };

    private static Interpreter host(DctDecoder codec){
        return new Interpreter(100_000,new PortableTrueType(),100_000,100_000,100_000,codec);
    }

    private static boolean advertised(Interpreter vm,String key,String category){
        var stack=vm.executeStreaming(key+" /"+category+" resourcestatus { pop pop true } { false } ifelse");
        assertEquals(1,stack.size());
        return (Boolean)stack.getFirst();
    }

    @Test void declaredResourcesMatchTheJobWithoutInvokingCodecs(){
        var bare=host(null);
        var jpeg=host((data,w,h,n,t)->{throw new AssertionError();});
        var both=host(new PortableJpegDecoder());
        for(var base:List.of(bare,jpeg,both)){
            for(var level:LanguageLevel.values()){
                var vm=base.withChameleonDecoder(READER).withLanguageLevel(level);
                var caps=vm.capabilities();
                assertEquals(level,caps.languageLevel());
                if(level==LanguageLevel.LEVEL_1){
                    assertTrue(caps.filters().isEmpty());
                    assertTrue(caps.fontTypes().isEmpty());
                    assertTrue(caps.halftoneTypes().isEmpty());
                    assertEquals(List.of(false),vm.executeObjects("/resourcestatus where"));
                    continue;
                }
                assertEquals(base!=bare,caps.filters().contains("DCTDecode"));
                assertEquals(base==both,caps.filters().contains("CCITTFaxDecode"));
                assertEquals(level.number()==3,caps.filters().contains("FlateDecode"));
                assertEquals(level.number()==3,caps.fontTypes().contains(14));
                assertEquals(level==LanguageLevel.LEVEL_3,caps.halftoneTypes().contains(16));
                for(String f:Set.of("DCTDecode","CCITTFaxDecode","FlateDecode","ASCIIHexDecode","Unknown"))
                    assertEquals(caps.filters().contains(f),advertised(vm,"/"+f,"Filter"));
                assertEquals(caps.fontTypes().stream().map(Integer::doubleValue).toList(),
                        vm.executeObjects("(*) {} 1 string /FontType resourceforall"));
                assertEquals(caps.halftoneTypes().stream().map(Integer::doubleValue).toList(),
                        vm.executeObjects("(*) {} 1 string /HalftoneType resourceforall"));
            }
            assertFalse(base.capabilities().fontTypes().contains(14));
        }
    }

    @Test void capabilityQueriesCannotChangeTheProfile(){
        var vm=host(null).withLanguageLevel(LanguageLevel.LEVEL_3);
        var caps=vm.capabilities();
        assertThrows(UnsupportedOperationException.class,()->caps.filters().add("DCTDecode"));
        assertThrows(UnsupportedOperationException.class,()->caps.fontTypes().add(14));
        assertThrows(UnsupportedOperationException.class,()->caps.halftoneTypes().removeFirst());
        assertFalse(advertised(vm,"14","FontType"));
        assertFalse(advertised(vm,"/DCTDecode","Filter"));
    }
}
