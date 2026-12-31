package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FormOperatorTest {
    private static final String FORM="/f << /FormType 1 /BBox [0 0 6 6] /Matrix matrix /PaintProc ";
    private final Interpreter interpreter=new Interpreter(10000);

    @Test void invalidCallbackLeavesTheOperandRepairable(){
        assertEquals(List.of(true,true,false,false),interpreter.executeObjects(
                FORM+"17 >> def {f execform} stopped {clear true} if "+
                "f wcheck f /Implementation known f /PaintProc {pop} put f execform f wcheck"));
    }

    @Test void stopRestoresCurrentPathAndGraphicsStack(){
        assertEquals(List.of(true,3.0,7.0,2.0,1.0),interpreter.executeObjects(
                FORM+"{pop gsave 8 setlinewidth newpath stop} >> def "+
                "1 setlinewidth gsave 2 setlinewidth 3 7 moveto {f execform} stopped "+
                "currentpoint currentlinewidth grestore currentlinewidth"));
    }

    @Test void frozenDictionaryDoesNotBypassArrayChecks(){
        assertEquals(List.of(new Interpreter.Name("typecheck")),interpreter.executeObjects(
                FORM+"{pop} >> def f execform f /BBox get 1 false put "+
                "{f execform} stopped {clear $error /errorname get} if"));
    }

    @Test void callbackReceivesTheSameFrozenDictionary(){
        assertEquals(List.of(true,false,true),interpreter.executeObjects(
                FORM+"{dup f eq exch dup wcheck exch /Implementation known} >> def f execform"));
    }
}
