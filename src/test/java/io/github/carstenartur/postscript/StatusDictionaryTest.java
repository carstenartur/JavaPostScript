package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class StatusDictionaryTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void identity(){assertEquals(List.of(1.0),i.execute("statusdict systemdict /statusdict get eq {1} {0} ifelse"));}
 @Test void unknown(){assertEquals(List.of(0.0),i.execute("statusdict /setpageparams known {1} {0} ifelse"));}
 @Test void isolation(){i.executeObjects("statusdict /custom 1 put");assertEquals(List.of(0.0),i.execute("statusdict /custom known {1} {0} ifelse"));}
}
