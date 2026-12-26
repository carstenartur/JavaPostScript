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
    /** Radix tokens are unsigned magnitudes. Keep exact integer values within the double mantissa. */
    static double parse(String word){
        int hash=word.indexOf('#');
        if(hash<0)return decimal(word);
        int radix=0;
        for(int i=0;i<hash;i++){
            int digit=word.charAt(i)-'0';
            if(digit<0||digit>9)return Double.NaN;
            radix=radix*10+digit;
            if(radix>36)return Double.NaN;
        }
        if(radix<2||hash+1==word.length())return Double.NaN;
        double result=0;
        for(int i=hash+1;i<word.length();i++){
            char ch=word.charAt(i);
            int digit=ch>='0'&&ch<='9'?ch-'0':ch>='a'&&ch<='z'?ch-'a'+10:ch>='A'&&ch<='Z'?ch-'A'+10:36;
            if(digit>=radix)return Double.NaN;
            result=result*radix+digit;
        }
        return result;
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
    static boolean equal(double left, double right) {
        return !Double.isNaN(left) && Double.compare(left + 0.0, right + 0.0) == 0;
    }
    static boolean integral(double value) {
        return Double.isFinite(value) && Double.compare(value, Math.rint(value)) == 0;
    }
}
