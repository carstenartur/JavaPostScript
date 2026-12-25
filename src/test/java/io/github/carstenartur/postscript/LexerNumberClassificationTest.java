package io.github.carstenartur.postscript;
import java.util.Random;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class LexerNumberClassificationTest {
 @Test void grammar(){
    var pattern=Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");
    var random=new Random(42);
    String alphabet="0123456789.eE+-abc";
    for(int i=0;i<100000;i++){
        var word=new StringBuilder();
        int n=random.nextInt(20);
        for(int j=0;j<n;j++)word.append(alphabet.charAt(random.nextInt(alphabet.length())));
        String s=word.toString();
        assertEquals(pattern.matcher(s).matches(),Lexer.numberWord(s),s);
    }
 }
}
