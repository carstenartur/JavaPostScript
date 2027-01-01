package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** PLRM §§3.9.2, 8.2. Discover only resources the particular interpreter provides. */
class ResourceDiscoveryTest {
    private final Interpreter vm = new Interpreter(100_000);

    private void both(String source, Object... stack) {
        assertEquals(List.of(stack), vm.executeObjects(source), source);
        assertEquals(List.of(stack), vm.executeStreaming(source), source);
    }

    @Test void fontInventoryTracksMetricsEvenAfterDictionaryLookup(){
        String query="/Helvetica findfont pop /Helvetica /Font resourcestatus {pop pop true}{false}ifelse "+
                "0 (Helvetica) {pop 1 add} 32 string /Font resourceforall";
        both(query,false,0d);
        both("{ /Helvetica /Font findresource } stopped {clear $error /errorname get /undefinedresource eq} if",true);
        assertEquals(List.of(false,0d),new Interpreter(100000,new PortableTrueType()).executeObjects(query));
        var desktop=new Interpreter(100000,new io.github.carstenartur.postscript.render.Java2DFontMetrics());
        assertEquals(List.of(true,1d),desktop.executeObjects(query+
                " /Helvetica findfont 12 scalefont setfont 10 10 moveto (Test) show"));
        both("/Helvetica << /FontType 3 /FontMatrix [1 0 0 1 0 0] >> definefont pop "+query,true,1d);
    }

    @Test void streamDevicesUseDelimitedNames(){
        both("(%stdin%) currentdevparams /Type get /Special eq "+
                "(%ram%) currentdevparams /Type get /FileSystem eq",true,true);
        both("[(%stdin%) (%stdout%) (%stderr%)] {dup /IODevice findresource eq} forall "+
                "0 (%std*%) {pop 1 add} 32 string /IODevice resourceforall",true,true,true,3d);
    }

    @Test void integerCapabilitiesHaveNoVmSizeAndMatchOnlyTheWildcard() {
        both("3 /ImageType resourcestatus 7 /ShadingType findresource 1 /FunctionType resourcestatus",
                0d, 0d, true, 7d, false);
        both("(*) {} 0 string /ImageType resourceforall (1) {} 0 string /ImageType resourceforall", 1d, 3d, 4d);
        both("9 /FMapType findresource 42 /FontType findresource 1 /FormType findresource", 9d, 42d, 1d);
        both("0 /FunctionType findresource 2 /PatternType findresource 5 /HalftoneType findresource", 0d, 2d, 5d);
        both("1 /ColorRenderingType findresource /DeviceN /ColorSpaceFamily findresource /DeviceN eq", 1d, true);
    }

    @Test void filterCapabilitiesReflectTheConfiguredCodecs() {
        both("/DCTDecode /Filter resourcestatus /CCITTFaxDecode /Filter resourcestatus", false, false);
        var portable = new Interpreter(100_000,new PortableTrueType(),100_000,1000,1000,new PortableJpegDecoder());
        assertEquals(List.of(0d,0d,true,0d,0d,true), portable.executeObjects(
                "/DCTDecode /Filter resourcestatus /CCITTFaxDecode /Filter resourcestatus"));
        both("(ASCIIHexDecode) /Filter findresource type /nametype eq /NullEncode /Filter resourcestatus",
                true, 0d, 0d, true);
        both("(4142>) /ASCIIHexDecode /Filter findresource filter 3 string readstring", "AB", false);
        both("(/) /Filter resourcestatus /Imaginary /Filter resourcestatus", false, false);
    }

    @Test void hiddenLocalEntriesAndGlobalEntriesHaveIndependentLifetimes() {
        both("""
            true setglobal /X 91 /ProcSet defineresource pop false setglobal
            /X 7 /ProcSet defineresource pop /L 3 /ProcSet defineresource pop
            true setglobal /X /ProcSet findresource /L /ProcSet resourcestatus
            (L) {pop 99} 20 string /ProcSet resourceforall
            false setglobal /X /ProcSet findresource /X /ProcSet undefineresource /X /ProcSet findresource
            """, 91d, false, 7d, 91d);
    }

    @Test void fontDirectoryTracksTheAllocationModeAndRestore() {
        both("""
            /localFonts FontDirectory def /same {FontDirectory GlobalFontDirectory eq} def
            shareddict globaldict eq SharedFontDirectory GlobalFontDirectory eq same
            /s save def true setglobal same systemdict /FontDirectory get GlobalFontDirectory eq
            /G << /FontType 3 /FontMatrix [1 0 0 1 0 0] >> /Font defineresource pop
            FontDirectory /G known s restore same FontDirectory localFonts eq
            /G /Font findresource GlobalFontDirectory /G get eq
            true setshared /G /Font undefineresource /G /Font resourcestatus
            """, true, true, false, true, true, true, false, true, true, false);
    }

    @Test void namedEnumerationSuppliesReusedWritableStringViews() {
        both("""
            /ab 1 /ProcSet defineresource pop /ac 2 /ProcSet defineresource pop
            /buf (....) def (a?) {dup type /stringtype eq exch dup cvn exch} buf /ProcSet resourceforall
            """, true, new Interpreter.Name("ab"), "ac", true, new Interpreter.Name("ac"), "ac");
        both("(ASCII*Decode) {cvn} 32 string /Filter resourceforall",
                new Interpreter.Name("ASCII85Decode"),new Interpreter.Name("ASCIIHexDecode"));
        both("(ASCII*) {pop 41 exit} 32 string /Filter resourceforall", 41d);
        both("{(NullEncode) {} 3 string /Filter resourceforall} stopped {clear $error /errorname get /rangecheck eq} if", true);
    }

    @Test void builtInEncodingsAreFoundAndImplicitDefinitionsAreProtected() {
        both("/StandardEncoding /Encoding findresource StandardEncoding eq "
                + "/ISOLatin1Encoding /Encoding findresource ISOLatin1Encoding eq",true,true);
        both("{/F 7 /Filter defineresource} stopped {clear $error /errorname get /invalidaccess eq} if",true);
        both("{/FlateDecode /Filter undefineresource} stopped {clear $error /errorname get /invalidaccess eq} if",true);
        both("{9 /ShadingType findresource} stopped {clear $error /errorname get /undefinedresource eq} if",true);
    }
}
