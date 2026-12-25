package io.github.carstenartur.postscript;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class Type1CipherTest {
 @Test void eexec(){assertArrayEquals(new byte[]{65,66,67},Type1Cipher.decrypt(HexFormat.of().parseHex("d9d66f631ecce8"),55665,4,7));}
 @Test void firstByte(){assertEquals(0,new Type1Cipher(55665).decode(217));assertEquals(0,new Type1Cipher(4330).decode(16));}
 @Test void limits(){assertThrows(IllegalArgumentException.class,()->Type1Cipher.decrypt(new byte[5],55665,4,4));assertThrows(IllegalArgumentException.class,()->Type1Cipher.decrypt(new byte[3],55665,4,10));}
}
