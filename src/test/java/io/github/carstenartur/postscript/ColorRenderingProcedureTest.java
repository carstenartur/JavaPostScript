package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** PLRM 3rd ed. §7.1.3. Synthetic CRD names and a one-cell threshold screen. */
class ColorRenderingProcedureTest {
    private final Interpreter vm=new Interpreter(100_000);

    private void both(String source,Object... expected) {
        assertEquals(List.of(expected),vm.executeObjects(source),source);
        assertEquals(List.of(expected),vm.executeStreaming(source),source);
    }

    @Test void defaultsAreScopedAndExecutable() {
        both("""
            systemdict /GetPageDeviceName known
            /ColorRendering /ProcSet findresource begin
              GetPageDeviceName /none eq GetHalftoneName /none eq
              (X) GetSubstituteCRD /DefaultColorRendering eq
            end
            /X findcolorrendering exch /DefaultColorRendering eq
            {1 findcolorrendering} stopped {pop $error /errorname get /typecheck eq} if
            """,false,true,true,true,false,true,true);
    }

    @Test void intentDeviceAndHalftoneSelectAnExactResource() {
        both("""
            /X.Desk.Fine << /ColorRenderingType 1 >> /ColorRendering defineresource pop
            /checkpoint save def
            << /PageDeviceName /Desk >> setpagedevice
            << /HalftoneType 3 /Width 1 /Height 1 /Thresholds <7F> /HalftoneName /Fine >> sethalftone
            (X) findcolorrendering exch /X.Desk.Fine eq
            checkpoint restore /X findcolorrendering exch /DefaultColorRendering eq
            """,true,true,false,true);
    }

    @Test void replacementProceduresReceiveTheOriginalIntentOnlyForFallback() {
        both("""
            /X.D.S 7 /ColorRendering defineresource pop
            /Alternate 8 /ColorRendering defineresource pop
            /ColorRendering <<
              /GetPageDeviceName { /D } /GetHalftoneName { /S }
              /GetSubstituteCRD { (Y) eq { /Alternate } { /Wrong } ifelse }
            >> /ProcSet defineresource pop
            /X findcolorrendering exch /ColorRendering findresource
            (Y) findcolorrendering exch /ColorRendering findresource
            """,true,7d,false,8d);
    }
}
