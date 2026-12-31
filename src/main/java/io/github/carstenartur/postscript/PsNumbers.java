package io.github.carstenartur.postscript;

/** Exact PostScript comparisons. Both signs of zero denote the same number. */
final class PsNumbers {
    private PsNumbers() {}
    // Only whole reals in the integer domain need a tag. Other numeric values
    // are already unambiguous in the primitive stack representation.
    record WholeReal(double value) {}
    static boolean integerRange(double n){
        return n>=Integer.MIN_VALUE&&n<=Integer.MAX_VALUE&&integral(n);
    }
    static Object literal(String token,double n){
        if(integerRange(n)&&token.indexOf('#')<0
                &&(token.indexOf('.')>=0||token.indexOf('E')>=0||token.indexOf('e')>=0))
            return new WholeReal(n);
        return n;
    }
    static boolean numeric(Object item){return item instanceof Double||item instanceof WholeReal;}
    /** A language error, distinct from an exhausted execution or storage budget. */
    static final class LiteralOverflow extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        LiteralOverflow() { super("limitcheck"); }
    }

    private static final long MAX_RADIX_MAGNITUDE = 0xffff_ffffL;

    // PLRM §3.2.2. Decimal integers can be promoted to real. A radix literal
    // specifies the bits of a signed integer in the interpreter's 32-bit domain.
    static double parse(String word) {
        int hash = word.indexOf('#');
        if (hash < 0) {
            double value = decimal(word);
            if (!Double.isFinite(value)) throw new LiteralOverflow();
            return value;
        }
        long magnitude = radixMagnitude(word, hash);
        if (magnitude < 0) return Double.NaN;
        if (magnitude > MAX_RADIX_MAGNITUDE) throw new LiteralOverflow();
        return (int) magnitude;
    }

    static boolean radixWord(String word, int hash) {
        return radixMagnitude(word, hash) >= 0;
    }

    // Negative means a name. Once too large, stop accumulating but still
    // check every digit so that a malformed suffix leaves the whole name intact.
    private static long radixMagnitude(String word, int hash) {
        int radix = 0;
        for (int i = 0; i < hash; i++) {
            int digit = word.charAt(i) - '0';
            if (digit < 0 || digit > 9) return -1;
            radix = radix * 10 + digit;
            if (radix > 36) return -1;
        }
        if (radix < 2 || hash + 1 == word.length()) return -1;
        long value = 0;
        for (int i = hash + 1; i < word.length(); i++) {
            char ch = word.charAt(i);
            int digit = ch >= '0' && ch <= '9' ? ch - '0'
                    : ch >= 'a' && ch <= 'z' ? ch - 'a' + 10
                    : ch >= 'A' && ch <= 'Z' ? ch - 'A' + 10 : 36;
            if (digit >= radix) return -1;
            if (value <= MAX_RADIX_MAGNITUDE) value = value * radix + digit;
        }
        return value;
    }
    // The numerator and denominator of a short fixed-point token are exact
    // doubles. One division gives the same rounding as the general parser.
    private static double decimal(String token){
        int n=token.length();
        if(n==0||n>15)return Double.parseDouble(token);
        boolean negative=token.charAt(0)=='-';
        int i=negative||token.charAt(0)=='+'?1:0;
        long value=0,scale=1;
        boolean dot=false,digit=false;
        for(;i<n;i++){
            char c=token.charAt(i);
            if(c=='.'&&!dot){dot=true;continue;}
            if(c<'0'||c>'9')return Double.parseDouble(token);
            digit=true;
            value=value*10+(c-'0');
            if(dot)scale*=10;
        }
        if(!digit)return Double.parseDouble(token);
        double result=(double)value/scale;
        return negative?-result:result;
    }
    // PLRM §8.2, round. Adding 0.5 before flooring loses bits immediately
    // below a half and can change large values that are already integral.
    static double round(double value) {
        double lower=Math.floor(value);
        return value-lower>=0.5?lower+1:lower;
    }
    static boolean equal(double left, double right) {
        return !Double.isNaN(left) && Double.compare(left + 0.0, right + 0.0) == 0;
    }
    static boolean integral(double value) {
        return Double.isFinite(value) && Double.compare(value, Math.rint(value)) == 0;
    }
}
