package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SystemParametersTest {
    private static Interpreter host(String... writable){
        var files=new VirtualFileSystem(Map.of(),Set.of(writable),500);
        return new Interpreter(10000,(name,text)->new GraphicsModel.Point(0,0),
                10000,1000,1000,null,null,files).withLanguageLevel(LanguageLevel.LEVEL_3);
    }

    @Test void deviceCapabilitiesFollowIndividualHostGrants(){
        String query="(%stdout%) currentdevparams /Writeable get "+
                "(%stderr) currentdevparams /Writeable get (%ram%) currentdevparams /Writeable get";
        assertEquals(List.of(false,false,false),host().executeObjects(query));
        assertEquals(List.of(true,false,false),host("%stdout").executeObjects(query));
        assertEquals(List.of(false,true,true),host("%stderr","%ram%out").executeObjects(query));
        assertEquals(List.of(false,false,true),host("output").executeObjects(query));
        assertEquals(List.of(false,false,false),host("output").executeObjects(
                "(%ram%) << /Mounted false >> setdevparams "+query));
    }

    @Test void millisecondClockWrapsAsSignedInteger(){
        long next=(1L+Integer.MAX_VALUE)*1_000_000L;
        assertEquals(Integer.MAX_VALUE,ParameterOperators.milliseconds(next-1));
        assertEquals(Integer.MIN_VALUE,ParameterOperators.milliseconds(next));
        assertEquals(0,ParameterOperators.milliseconds(next*2));
    }

    @Test void singleParameterQueriesAreExtensions(){
        var compat=new Interpreter(10000);
        assertEquals(List.of(true,true),compat.executeObjects(
                "/MaxOpStack getuserparam currentuserparams /MaxOpStack get eq "+
                "(LanguageLevel) getsystemparam languagelevel eq"));
        assertEquals(List.of(false,false),host().executeObjects(
                "systemdict /getuserparam known systemdict /getsystemparam known"));
    }
}
