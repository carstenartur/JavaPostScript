package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Lexical scanner; does not execute or resolve names. */
public final class Lexer {
    public enum Kind { NUMBER, NAME, LITERAL_NAME, STRING, DELIMITER }
    public record Token(Kind kind, String text, int offset) {}
    private Lexer() {}
    private static boolean space(char c) {
        return c == 0 || c == 9 || c == 10 || c == 12 || c == 13 || c == 32;
    }
    private static boolean delimiter(char c) { return "()<>[]{}/%".indexOf(c) >= 0; }
    public static List<Token> scan(String source, int maxTokens) {
        var cursor=new Cursor(source,maxTokens);
        List<Token> result=new ArrayList<>();
        for(Token token; (token=cursor.next())!=null;) result.add(token);
        return List.copyOf(result);
    }
    /** Incremental scanner with a shared raw input position. */
    public static final class Cursor {
        private final String source;
        private final int maxTokens;
        private int i,count;
        public Cursor(String source,int maxTokens) {
            this.source=Objects.requireNonNull(source);
            if(maxTokens<=0||source.length()>1_000_000) throw new IllegalArgumentException("lexical limit");
            this.maxTokens=maxTokens;
        }
        public int position(){return i;}
        void consumeTokenSeparator(){if(i<source.length()&&space(source.charAt(i))){char c=source.charAt(i++);if(c==13&&i<source.length()&&source.charAt(i)==10)i++;}}
        public int readByte(){if(i==source.length()) return -1;int value=source.charAt(i);if(value>255) throw new IllegalArgumentException("non-byte input");i++;return value;}
        public Token next(){
        while (i < source.length()) {
            char c = source.charAt(i);
            if (space(c)) { i++; continue; }
            if (c == '%') {
                while (i < source.length() && source.charAt(i) != '\n' && source.charAt(i) != '\r') i++;
                continue;
            }
            if (count++ >= maxTokens) throw new IllegalArgumentException("token limit");
            int start = i++;
            if (c == '(') {
                int depth = 1;
                StringBuilder value = new StringBuilder();
                while (i < source.length() && depth > 0) {
                    char ch = source.charAt(i++);
                    if (ch == '\\') {
                        if (i == source.length()) throw new IllegalArgumentException("unfinished escape");
                        char e = source.charAt(i++);
                        if (e == '\r' || e == '\n') {
                            if (e == '\r' && i < source.length() && source.charAt(i) == '\n') i++;
                            continue;
                        }
                        if (e >= '0' && e <= '7') {
                            int n = e - '0';
                            for (int j=1; j<3 && i<source.length() && source.charAt(i)>='0' && source.charAt(i)<='7'; j++)
                                n = n*8 + source.charAt(i++)-'0';
                            value.append((char)(n & 255));
                        } else value.append(switch(e) {
                            case 'n' -> '\n'; case 'r' -> '\r'; case 't' -> '\t';
                            case 'b' -> '\b'; case 'f' -> '\f'; default -> e;
                        });
                    } else if (ch == '(') { depth++; value.append(ch); }
                    else if (ch == ')') { if (--depth > 0) value.append(ch); }
                    else if (ch == '\r') {
                        if (i < source.length() && source.charAt(i) == '\n') i++;
                        value.append('\n');
                    } else value.append(ch);
                }
                if (depth != 0) throw new IllegalArgumentException("unterminated string at " + start);
                return new Token(Kind.STRING, value.toString(), start);
            } else if (c == '/') {
                while (i < source.length() && !space(source.charAt(i)) && !delimiter(source.charAt(i))) i++;
                return new Token(Kind.LITERAL_NAME, source.substring(start+1,i), start);
            } else if (c == '<' && (i == source.length() || (source.charAt(i) != '<' && source.charAt(i) != '~'))) {
                StringBuilder value = new StringBuilder();
                int high = -1;
                while (i < source.length() && source.charAt(i) != '>') {
                    char ch = source.charAt(i++);
                    if (space(ch)) continue;
                    int digit = ch >= '0' && ch <= '9' ? ch-'0' :
                        ch >= 'a' && ch <= 'f' ? ch-'a'+10 :
                        ch >= 'A' && ch <= 'F' ? ch-'A'+10 : -1;
                    if (digit < 0) throw new IllegalArgumentException("invalid hex string at " + start);
                    if (high < 0) high = digit;
                    else { value.append((char)((high << 4) | digit)); high = -1; }
                }
                if (i == source.length()) throw new IllegalArgumentException("unterminated hex string at " + start);
                i++;
                if (high >= 0) value.append((char)(high << 4));
                return new Token(Kind.STRING,value.toString(),start);
            } else if (delimiter(c)) {
                if ((c == '<' || c == '>') && i < source.length() && source.charAt(i) == c) i++;
                return new Token(Kind.DELIMITER, source.substring(start,i), start);
            } else {
                while (i < source.length() && !space(source.charAt(i)) && !delimiter(source.charAt(i))) i++;
                String word = source.substring(start,i);
                Kind kind = word.matches("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?") ? Kind.NUMBER : Kind.NAME;
                return new Token(kind,word,start);
            }
        }
        return null;
        }
    }
}
