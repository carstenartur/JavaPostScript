package io.github.carstenartur.postscript;

/**
 * Type 0 FMapType 6 interval lengths and big-endian source codes.
 *
 * PLRM §5.10.1, Table 5.9 and the SubsVector mapping rules assign each range to a descendant.
 * Subtract preceding range lengths to obtain its character code.
 */
record SubsVector(int selector,int character,int end) {
    static SubsVector decode(String vector,int descendants,String source,int first,int at,Runnable tick){
        if(vector.isEmpty())throw invalid();
        int width=1+vector.charAt(0);
        if(width>4||vector.length()!=1L+(descendants-1L)*width)throw invalid();
        if(source.length()-at<width-1)throw new IllegalArgumentException("rangecheck: truncated composite character");
        long code=first;
        for(int i=1;i<width;i++)code=code*256+source.charAt(at++);
        int selector=0;
        for(int i=1;i<vector.length();i+=width){
            tick.run();
            long count=0;
            for(int j=0;j<width;j++)count=count*256+vector.charAt(i+j);
            if(code<count)break;
            code-=count;
            selector++;
        }
        if(code>255)throw new IllegalArgumentException("rangecheck: composite leaf code");
        return new SubsVector(selector,(int)code,at);
    }
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("invalidfont: SubsVector");}
}
