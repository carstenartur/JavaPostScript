package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InterpreterParametersTest {
    private final Interpreter vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.LEVEL_2);

    @Test void systemUpdatesAreAtomic(){
        assertEquals(List.of(true),vm.executeObjects("""
            currentsystemparams /MaxUPathCache get
            { << /MaxUPathCache 11 /Password 1 >> setsystemparams } stopped
            { pop currentsystemparams /MaxUPathCache get eq } { pop false } ifelse
            """));
    }

    @Test void userLimitsCannotRaiseHostCeilings(){
        assertEquals(List.of(100000d,128d,128d,6400000d),vm.execute("""
            << /MaxOpStack 2147483647 /MaxDictStack 2147483647
               /MaxExecStack 2147483647 /MaxGlobalVM 2147483647 >> setuserparams
            currentuserparams begin MaxOpStack MaxDictStack MaxExecStack MaxGlobalVM end
            """));
    }

    @Test void deviceSettingsAreJobLocal(){
        vm.executeObjects("(%ram%) << /Mounted false >> setdevparams");
        assertEquals(List.of(true,false),vm.executeObjects(
                "(%ram%) currentdevparams dup /Mounted get exch /Writeable get"));
    }
}
