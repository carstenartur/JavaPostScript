package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.io.InputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.function.IntSupplier;

/**
 * Lexical scanner; does not execute or resolve names.
 *
 * PLRM §§3.2.1–3.2.2, Table 3.1 define white space, delimiters and literal forms. Section 3.14.1
 * describes binary tokens and §3.12.2 covers immediately evaluated names.
 */
public final class Lexer {
    public enum Kind { NUMBER, NAME, LITERAL_NAME, IMMEDIATE_NAME, STRING, DELIMITER, BINARY }
    public record Token(Kind kind, String text, int offset) {}
    private Lexer() {}
    static boolean space(char c) {
        return c == 0 || c == 9 || c == 10 || c == 12 || c == 13 || c == 32;
    }
    private static boolean delimiter(char c) { return "()<>[]{}/%".indexOf(c) >= 0; }
    private static final byte[] HEX=hexValues();
    private static byte[] hexValues(){
        byte[] values=new byte[256];
        java.util.Arrays.fill(values,(byte)-1);
        for(byte i=0;i<10;i++)values['0'+i]=i;
        for(byte i=0;i<6;i++)values['A'+i]=values['a'+i]=(byte)(10+i);
        return values;
    }
    static int hexDigit(int value){return (value&~255)==0?HEX[value]:-1;}
    static IllegalArgumentException syntax(String problem, int start) {
        return new IllegalArgumentException("syntaxerror: " + problem + " at " + start);
    }
    private static boolean digit(char c){return c>='0'&&c<='9';}
    // PLRM §3.2.2. A regular token must match the entire number grammar to avoid name lookup.
    static boolean numberWord(String word){
        int n=word.length(),p=0;
        if(n==0)return false;
        char first=word.charAt(0);
        if(first=='+'||first=='-')p++;
        int digits=0;
        while(p<n&&digit(word.charAt(p))){p++;digits++;}
        if(p<n&&word.charAt(p)=='#')return PsNumbers.radixWord(word,p);
        if(p<n&&word.charAt(p)=='.'){
            p++;
            while(p<n&&digit(word.charAt(p))){p++;digits++;}
        }
        if(digits==0)return false;
        if(p<n&&(word.charAt(p)=='e'||word.charAt(p)=='E')){
            p++;
            if(p<n&&(word.charAt(p)=='+'||word.charAt(p)=='-'))p++;
            int start=p;
            while(p<n&&digit(word.charAt(p)))p++;
            if(p==start)return false;
        }
        return p==n;
    }
    public static List<Token> scan(String source, int maxTokens) {return scan(source,maxTokens,1_000_000);}
    static List<Token> scan(String source,int maxTokens,int maxSourceChars){
        return scan(source,maxTokens,maxSourceChars,LanguageLevel.COMPATIBILITY);
    }
    static List<Token> scan(String source,int maxTokens,int maxSourceChars,LanguageLevel level){
        var cursor=new Cursor(source,maxTokens,maxSourceChars);
        List<Token> result=new ArrayList<>();
        for(Token token; (token=cursor.next(level!=LanguageLevel.LEVEL_1,level))!=null;) result.add(token);
        return List.copyOf(result);
    }
    private static final class KnownSpellings {
        static final String[] TABLE=build();
        private static String[] build(){
            var names=Interpreter.registeredNames();
            int capacity=1;
            while(capacity<names.size()*2)capacity<<=1;
            var result=new String[capacity];
            for(String name:names){
                int slot=slot(name.hashCode(),capacity);
                while(result[slot]!=null)slot=(slot+1)&(capacity-1);
                result[slot]=name;
            }
            return result;
        }
        static int slot(int hash,int capacity){return (hash^(hash>>>16))&(capacity-1);}
    }
    /** Incremental scanner with a shared raw input position. */
    public static final class Cursor {
        private final CharSequence source;
        // A Level 1 executable string retains its bytes for parenthesized
        // tokens. File-backed scans always use the normal escape rules.
        private PsString literalSource;
        Cursor literalsFrom(PsString value){literalSource=value;return this;}
        PsString literalSource(Token token){
            return literalSource!=null&&token.kind()==Kind.STRING&&at(token.offset())=='('?literalSource:null;
        }
        private final IntSupplier filtered;
        private final InputStream stream;
        private final int maxSourceChars;
        private int base;
        private byte[] buffer;
        private int buffered;
        private boolean eof;
        // File aliases may outlive a statement. Track validity on the cursor
        // without retaining every completed statement in a job-wide set.
        boolean fileClosed;
        private final int maxTokens;
        private int i,count;
        public Cursor(String source,int maxTokens) {this(source,maxTokens,1_000_000);}
        Cursor(CharSequence source,int maxTokens,int maxSourceChars) {
            this.source=Objects.requireNonNull(source);this.filtered=null;this.stream=null;
            if(maxTokens<=0||maxSourceChars<=0||source.length()>maxSourceChars) throw new IllegalArgumentException("lexical limit");
            this.maxTokens=maxTokens;this.maxSourceChars=maxSourceChars;
        }
        Cursor(IntSupplier filtered,int maxTokens){this(filtered,maxTokens,1_000_000);}
        Cursor(IntSupplier filtered,int maxTokens,int maxSourceChars){
            this.source=null;this.filtered=Objects.requireNonNull(filtered);this.stream=null;
            buffer=new byte[256];
            if(maxTokens<=0||maxSourceChars<=0)throw new IllegalArgumentException("lexical limit");
            this.maxTokens=maxTokens;this.maxSourceChars=maxSourceChars;
        }
        private Cursor(InputStream input,int maxTokens,int maxSourceChars){
            if(maxTokens<=0||maxSourceChars<=0)throw new IllegalArgumentException("lexical limit");
            source=null;
            filtered=null;
            stream=Objects.requireNonNull(input);
            this.maxTokens=maxTokens;
            this.maxSourceChars=maxSourceChars;
            buffer=new byte[8192];
        }
        static Cursor fromStream(InputStream input,int maxTokens,int maxSourceChars){
            return new Cursor(input,maxTokens,maxSourceChars);
        }
        // Read directly into the token window. Filter callbacks must stay demand-driven.
        private void refill(){
            int remaining=maxSourceChars-base-buffered;
            try{
                if(remaining==0){
                    if(stream.read()!=-1)throw new IllegalArgumentException("lexical limit");
                    eof=true;
                    return;
                }
                if(buffered==buffer.length)
                    buffer=java.util.Arrays.copyOf(buffer,(int)Math.min(2L*buffered,maxSourceChars-base));
                int length=Math.min(8192,Math.min(remaining,buffer.length-buffered));
                int n=stream.read(buffer,buffered,length);
                if(n<0)eof=true;
                else if(n==0)throw new IOException("Empty stream read");
                else buffered+=n;
            }catch(IOException e){throw new UncheckedIOException(e);}
        }
        /** Drop consumed input, but never discard the active token or unread lookahead. */
        private void compact(){
            if(source==null&&i-base>=8192){
                buffered-=i-base;
                if(buffered>0)System.arraycopy(buffer,i-base,buffer,0,buffered);
                base=i;
                if(buffer.length>65536&&buffered<8192)buffer=java.util.Arrays.copyOf(buffer,8192);
            }
        }
        private boolean available(int index){
            if(source!=null)return index<source.length();
            int offset=index-base;
            if(offset<buffered)return true;
            return fill(offset);
        }
        private boolean fill(int offset){
            while(buffered<=offset&&!eof){
                if(stream!=null){refill();continue;}
                int b=filtered.getAsInt();
                if(b<0){eof=true;break;}
                if(b>255||buffered>=maxSourceChars-base)throw new IllegalArgumentException("lexical limit");
                if(buffered==buffer.length)
                    buffer=java.util.Arrays.copyOf(buffer,(int)Math.min(2L*buffered,maxSourceChars-base));
                buffer[buffered++]=(byte)b;
            }
            return offset<buffered;
        }
        private char at(int index){return source!=null?source.charAt(index):(char)(buffer[index-base]&255);}
        private String slice(int start,int end){
            return source!=null?source.subSequence(start,end).toString():
                    new String(buffer,start-base,end-start,java.nio.charset.StandardCharsets.ISO_8859_1);
        }
        // Cache only spellings. Dictionary lookup must still observe def, begin and restore.
        private String[] recentNames;
        private String knownWord(int start,int end,int hash){
            var table=KnownSpellings.TABLE;
            int slot=KnownSpellings.slot(hash,table.length);
            for(String candidate;(candidate=table[slot])!=null;slot=(slot+1)&(table.length-1)){
                if(candidate.hashCode()!=hash||candidate.length()!=end-start)continue;
                int p=0;
                while(p<candidate.length()&&candidate.charAt(p)==at(start+p))p++;
                if(p==candidate.length())return candidate;
            }
            char first=at(start);
            if(end-start>32||digit(first)||first=='-'||first=='+'||first=='.')return slice(start,end);
            if(recentNames==null)recentNames=new String[64];
            int index=KnownSpellings.slot(hash,recentNames.length);
            String cached=recentNames[index];
            if(cached!=null&&cached.length()==end-start){
                int j=0;
                while(j<cached.length()&&cached.charAt(j)==at(start+j))j++;
                if(j==cached.length())return cached;
            }
            return recentNames[index]=slice(start,end);
        }
        public int position(){return i;}
        void seek(int position){if(source==null)throw new IllegalArgumentException("invalidaccess");if(position<0||position>source.length())throw new IllegalArgumentException("rangecheck");i=position;}
        void consumeTokenSeparator(){if(available(i)&&space(at(i))){char c=at(i++);if(c==13&&available(i)&&at(i)==10)i++;}}
        int readHexInto(PsString target,Runnable tick){
            int n=0,high=-1;
            while(n<target.length()){
                // Consume adjacent hex pairs directly from the current stream window.
                // Keep both ticks before their respective reads, even on budget exhaustion.
                if(high<0&&stream!=null&&buffered-(i-base)>=2){
                    int offset=i-base;
                    int a=HEX[buffer[offset]&255],b=HEX[buffer[offset+1]&255];
                    if((a|b)>=0){
                        tick.run();i++;
                        tick.run();i++;
                        target.set(n++,(a<<4)|b);
                        continue;
                    }
                }
                tick.run();
                int value;
                if(source!=null){
                    if(i>=source.length())break;
                    value=source.charAt(i);
                    if(value>255)throw new IllegalArgumentException("non-byte input");
                    i++;
                }else{
                    value=readByte();
                    if(value<0)break;
                }
                int digit=Lexer.hexDigit(value);
                if(digit<0)continue;
                if(high<0){high=digit;continue;}
                target.set(n++,(high<<4)|digit);high=-1;
            }
            // readhexstring returns only complete bytes, unlike a hex literal.
            return n;
        }
        int peekByte(){return available(i)?at(i):-1;}
        int bytesAvailable(){return source==null?-1:source.length()-i;}
        public int readByte(){
            if(source!=null){
                if(i>=source.length())return -1;
                int value=source.charAt(i);
                if(value>255)throw new IllegalArgumentException("non-byte input");
                i++;return value;
            }
            if(i-base<buffered)return buffer[i++-base]&255;
            // No pending lookahead. Refill from the start instead of growing the window.
            if(stream!=null){
                if(eof)return -1;
                base=i;
                buffered=0;
                refill();
                if(eof)return -1;
                i++;
                return buffer[0]&255;
            }
            if(eof)return -1;
            int value=filtered.getAsInt();
            if(value<0){eof=true;return -1;}
            if(value>255||i>=maxSourceChars)throw new IllegalArgumentException("lexical limit");
            buffered=0;base=++i;
            if(buffer.length>65536)buffer=new byte[256];
            return value;
        }
        private int binaryByte(int at){if(!available(at)||at(at)>255)throw BinaryTokens.syntax();return at(at);}
        private int binaryInt(int at,int size,boolean little){
            int result=0;
            for(int j=0;j<size;j++)result=(result<<8)|binaryByte(at+(little?size-1-j:j));
            return result;
        }
        // PLRM Tables 3.25–3.26. For token 149 the representation selects both
        // the element width and the byte order of the array length.
        private Token binaryToken(int type,int start){
            long length;
            switch(type){
                case 128,129,130,131 -> {
                    boolean little=(type&1)!=0;
                    int count=binaryByte(start+1);
                    length=count==0?Integer.toUnsignedLong(binaryInt(start+4,4,little)):binaryInt(start+2,2,little);
                    int header=count==0?8:4;
                    if(length<header)throw BinaryTokens.syntax();
                }
                case 132,133,138,139,140 -> length=5;
                case 134,135,145,146,147,148 -> length=type>=145?2:3;
                case 136,141 -> length=2;
                case 137 -> length=2+BinaryTokens.width(binaryByte(start+1),false);
                case 142 -> length=2+binaryByte(start+1);
                case 143,144 -> length=3+binaryInt(start+1,2,type==144);
                case 149 -> {
                    int rep=binaryByte(start+1),size=BinaryTokens.width(rep,true);
                    length=4L+(long)size*binaryInt(start+2,2,(rep&128)!=0);
                }
                default -> throw BinaryTokens.syntax();
            }
            if(length>maxSourceChars||length>Integer.MAX_VALUE-start)throw new IllegalArgumentException("limitcheck: binary token bytes");
            int end=start+(int)length;
            if(!available(end-1))throw BinaryTokens.syntax();
            i=end;return new Token(Kind.BINARY,slice(start,end),start);
        }
        public Token next(){return next(true);}
        Token next(boolean binaryEnabled){return next(binaryEnabled,LanguageLevel.COMPATIBILITY);}
        // The executive uses a host-backed string cursor. Let the ordinary
        // scanner consume comments, strings and binary payloads before
        // interpreting a line break as a statement boundary.
        String statement(boolean binaryEnabled,LanguageLevel level){
            if(source==null)throw new IllegalStateException("statement source");
            int start=i,braces=0;
            for(Token t;(t=next(binaryEnabled,level,braces==0))!=null;){
                if(t.kind()==Kind.DELIMITER){
                    if(t.text().equals("{"))braces++;
                    else if(t.text().equals("}")&&braces>0)braces--;
                }
            }
            return slice(start,i);
        }
        Token next(boolean binaryEnabled,LanguageLevel level){
            return next(binaryEnabled,level,false);
        }
        private Token next(boolean binaryEnabled,LanguageLevel level,boolean stopAtLine){
        compact();
        while (available(i)) {
            char c = at(i);
            if (space(c)) {
                if(stopAtLine&&(c==10||c==13)){
                    consumeTokenSeparator();
                    return null;
                }
                i++;
                compact();
                continue;
            }
            if (c == '%') {
                while (available(i) && at(i) != '\n' && at(i) != '\r') {i++;compact();}
                continue;
            }
            if (count++ >= maxTokens) throw new IllegalArgumentException("token limit");
            int start = i++;
            if(level==LanguageLevel.LEVEL_1&&c=='<'&&available(i)&&(at(i)=='~'||at(i)=='<'))
                throw syntax("Level 2 string or dictionary syntax",start);
            if(level==LanguageLevel.LEVEL_1&&c=='>')throw syntax("unmatched >",start);
            if (binaryEnabled&&BinaryTokens.binary(c))return binaryToken(c,start);
            if (c == '(') {
                int depth = 1;
                StringBuilder value = new StringBuilder();
                while (available(i) && depth > 0) {
                    char ch = at(i++);
                    if (literalSource==null && ch == '\\') {
                        if (!available(i)) throw syntax("unfinished escape", start);
                        char e = at(i++);
                        if (e == '\r' || e == '\n') {
                            if (e == '\r' && available(i) && at(i) == '\n') i++;
                            continue;
                        }
                        if (e >= '0' && e <= '7') {
                            int n = e - '0';
                            for (int j=1; j<3 && available(i) && at(i)>='0' && at(i)<='7'; j++)
                                n = n*8 + at(i++)-'0';
                            value.append((char)(n & 255));
                        } else value.append(switch(e) {
                            case 'n' -> '\n'; case 'r' -> '\r'; case 't' -> '\t';
                            case 'b' -> '\b'; case 'f' -> '\f'; default -> e;
                        });
                    } else if (ch == '(') { depth++; value.append(ch); }
                    else if (ch == ')') { if (--depth > 0) value.append(ch); }
                    else if (literalSource==null && ch == '\r') {
                        if (available(i) && at(i) == '\n') i++;
                        value.append('\n');
                    } else value.append(ch);
                }
                if (depth != 0) throw syntax("unterminated string", start);
                return new Token(Kind.STRING, value.toString(), start);
            } else if (c == '/') {
                boolean immediate=level!=LanguageLevel.LEVEL_1&&available(i)&&at(i)=='/';
                if(immediate)i++;
                while (available(i) && !space(at(i)) && !delimiter(at(i))&&(!binaryEnabled||!BinaryTokens.binary(at(i)))) i++;
                return new Token(immediate?Kind.IMMEDIATE_NAME:Kind.LITERAL_NAME, slice(start+(immediate?2:1),i), start);
            } else if(c=='<'&&available(i)&&at(i)=='~') {
                i++;
                var value=new StringBuilder();
                var decoder=DecodeFilter.Ascii85.literal(()->available(i)?at(i++):-1, start);
                for(int b;(b=decoder.read())>=0;)value.append((char)b);
                return new Token(Kind.STRING,value.toString(),start);
            } else if (c == '<' && (!available(i) || (at(i) != '<' && at(i) != '~'))) {
                StringBuilder value = new StringBuilder();
                int high = -1;
                while (available(i) && at(i) != '>') {
                    char ch = at(i++);
                    if (space(ch)) continue;
                    int digit = hexDigit(ch);
                    if (digit < 0) throw syntax("invalid hex string", start);
                    if (high < 0) high = digit;
                    else { value.append((char)((high << 4) | digit)); high = -1; }
                }
                if (!available(i)) throw syntax("unterminated hex string", start);
                i++;
                if (high >= 0) value.append((char)(high << 4));
                return new Token(Kind.STRING,value.toString(),start);
            } else if (delimiter(c)) {
                if ((c == '<' || c == '>') && available(i) && at(i) == c) i++;
                if (c == ')' || c == '>' && i - start == 1) throw syntax("unmatched " + c, start);
                String spelling=switch(c){
                    case '[' -> "[";
                    case ']' -> "]";
                    case '{' -> "{";
                    case '}' -> "}";
                    case '<' -> i-start==2?"<<":"<";
                    case '>' -> ">>";
                    default -> slice(start,i);
                };
                return new Token(Kind.DELIMITER, spelling, start);
            } else {
                int hash=c;
                while(available(i)){
                    char next=at(i);
                    if(space(next)||delimiter(next)||binaryEnabled&&BinaryTokens.binary(next))break;
                    hash=31*hash+next;
                    i++;
                }
                String word = knownWord(start,i,hash);
                Kind kind = numberWord(word) ? Kind.NUMBER : Kind.NAME;
                return new Token(kind,word,start);
            }
        }
        return null;
        }
    }
}
