package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import static org.junit.jupiter.api.Assertions.*;

@ResourceLock("java.lang.System.properties")
class StackPairExperimentTest {
    @Test void compareEnabledAndDisabled(){
        String key="postscript.stackPairs";
        String old=System.getProperty(key);
        try {
            for(String source:List.of("/p {exch dup} bind def 1 2 p",
                    "/p {exch dup} bind def /dup {pop} def 1 2 p",
                    "/p {exch dup} def /dup {pop} def 1 2 p")){
                System.setProperty(key,"false");
                var expected=new Interpreter(1000).executeStreaming(source);
                System.setProperty(key,"true");
                assertEquals(expected,new Interpreter(1000).executeStreaming(source));
            }
            for(int limit=1;limit<=40;limit++){
                int budget=limit;
                String source="/p {exch dup} bind def 1 2 p";
                System.setProperty(key,"false");
                Object expected=outcome(source,budget);
                System.setProperty(key,"true");
                assertEquals(expected,outcome(source,budget));
            }
        } finally {
            if(old==null)System.clearProperty(key);else System.setProperty(key,old);
        }
    }
    private static Object outcome(String source,int budget){
        try{return new Interpreter(budget).executeStreaming(source);}
        catch(IllegalArgumentException e){return e.getMessage();}
    }
}
