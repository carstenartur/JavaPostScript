package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FontCacheParametersTest {
    @Test void explicitJobsRejectSystemResizeWithoutChangingUserThresholds(){
        for(int level=2;level<=3;level++){
            var vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.of(level));
            String ps="""
                    mark 10 20 setcacheparams
                    { mark 40000 15 25 setcacheparams } stopped
                    { clear $error /errorname get /invalidaccess eq } if
                    currentcacheparams ] aload pop
                    """;
            var expected=List.of(true,100000d,10d,20d);
            assertEquals(expected,vm.executeObjects(ps));
            assertEquals(expected,vm.executeStreaming(ps));
        }
    }

    @Test void legacyJobsBoundRequestedLimitsAndIgnoreLeadingOperands(){
        var vm=new Interpreter(100000);
        assertEquals(List.of(50000d,0d,100000d),
                vm.execute("mark 99 50000 -7 200000 setcacheparams currentcacheparams ] aload pop"));
    }
}
