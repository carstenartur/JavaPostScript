package io.github.carstenartur.postscript;
import io.github.carstenartur.document.font.Type1CharStringReader;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class Type1CharStringReaderTest {
 private Type1CharStringReader reader(String hex){return new Type1CharStringReader(HexFormat.of().parseHex(hex),100);}
 @Test void small(){var r=reader("208bf6");assertEquals(-107,r.next().value());assertEquals(0,r.next().value());assertEquals(107,r.next().value());assertNull(r.next());}
 @Test void medium(){var r=reader("f700fafffb00feff");assertEquals(108,r.next().value());assertEquals(1131,r.next().value());assertEquals(-108,r.next().value());assertEquals(-1131,r.next().value());}
 @Test void large(){var r=reader("ff80000000ff7fffffff");assertEquals(Integer.MIN_VALUE,r.next().value());assertEquals(Integer.MAX_VALUE,r.next().value());}
 @Test void operators(){var r=reader("0d0c0c0e");assertEquals(new Type1CharStringReader.Token(false,13),r.next());assertEquals(new Type1CharStringReader.Token(false,0xc0c),r.next());assertEquals(new Type1CharStringReader.Token(false,14),r.next());}
 @Test void truncated(){assertThrows(IllegalArgumentException.class,()->reader("ff00").next());assertThrows(IllegalArgumentException.class,()->reader("0c").next());}
}
