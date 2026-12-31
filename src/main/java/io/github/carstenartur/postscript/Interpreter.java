package io.github.carstenartur.postscript;

import java.util.*;
import java.io.InputStream;
import java.util.function.DoubleBinaryOperator;

/** Bounded experimental interpreter. Each execution starts with fresh state. */
public final class Interpreter {
    public record Name(String text) {}
    // PLRM §§3.3.2 and 3.5.5. Most references already encode their execution
    // attribute by class. Only the uncommon opposite form needs an extra tag:
    // a literal operator, or an executable scalar, dictionary or graphics state.
    static final class ExecutionOverride {
        private final Object value;
        ExecutionOverride(Object value){this.value=value;}
        static Object data(Object reference){return reference instanceof ExecutionOverride tag?tag.value:reference;}
        static boolean isExecutableNull(Object reference){return reference instanceof ExecutionOverride tag&&tag.value==NullValue.INSTANCE;}
    }
    private record LiteralString(String text) {}
    private record BinaryLiteral(String bytes,boolean execute) {}
    public static final class Procedure {
        private List<Object> body;
        private Instructions instructions;
        private boolean packed;
        private long compiledRevision;
        private PsArray sharedCells(){
            if(!(body instanceof PsArray))body=new PsArray(body.toArray());
            return (PsArray)body;
        }
        List<Object> binaryBody(){return body;}
        private final String standardHandler;
        public Procedure(List<Object> body) {
            this(body,null);
        }
        private Procedure(List<Object> body,String standardHandler) {
            this.standardHandler=standardHandler;
            this.body=List.copyOf(body);
            // Build instructions on first execution, after materialization or binding.
        }
        public List<Object> body() {return body instanceof PsArray?Collections.unmodifiableList(body):body;}
        private void replaceBody(List<Object> replacement) {
            body=replacement instanceof PsArray?replacement:List.copyOf(replacement);
            instructions=null;
        }
        private Instructions executable(){
            long revision=body instanceof PsArray a?a.revision():0;
            if(instructions==null||compiledRevision!=revision){
                instructions=new Instructions(body);
                compiledRevision=revision;
            }
            return instructions;
        }
        @Override public boolean equals(Object other) {
            return other instanceof Procedure p && body.equals(p.body);
        }
        @Override public int hashCode() {return body.hashCode();}
    }
    enum Opcode {
        FONTSET_STARTDATA("StartData"),
        ADDGLYPH("addglyph"), REMOVEGLYPHS("removeglyphs"), REMOVEALL("removeall"),
        CURRENTTRAPPARAMS("currenttrapparams"), SETTRAPPARAMS("settrapparams"), SETTRAPZONE("settrapzone"),
        ADD("add"), SUB("sub"), MUL("mul"), DIV("div"), NEG("neg"), ABS("abs"), SQRT("sqrt"), EXP("exp"), LN("ln"), LOG("log"), SIN("sin"), COS("cos"), ATAN("atan"), FLOOR("floor"), CEILING("ceiling"), ROUND("round"), TRUNCATE("truncate"), IDIV("idiv"), MOD("mod"), DUP("dup"), COUNT("count"), INDEX("index"), COPY("copy"), ROLL("roll"), EXCH("exch"), POP("pop"), CLEAR("clear"), MARK("mark"), CLEARTOMARK("cleartomark"), COUNTTOMARK("counttomark"), NULL("null"), TRUE("true"), FALSE("false"), TYPE("type"), CVN("cvn"), CVX("cvx"), CVLIT("cvlit"), XCHECK("xcheck"), CVI("cvi"), CVR("cvr"), CVRS("cvrs"), EQ("eq"), NE("ne"), LE("le"), GE("ge"), AND("and"), OR("or"), XOR("xor"), NOT("not"), BITSHIFT("bitshift"), LT("lt"), GT("gt"), DEF("def"), DICT("dict"), BEGIN("begin"), END("end"), CURRENTDICT("currentdict"), COUNTDICTSTACK("countdictstack"), COUNTEXECSTACK("countexecstack"), EXECSTACK("execstack"), DICTSTACK("dictstack"), CLEARDICTSTACK("cleardictstack"), DEFINEFONT("definefont"), FINDFONT("findfont"), SCALEFONT("scalefont"), MAKEFONT("makefont"), SETFONT("setfont"), SELECTFONT("selectfont"), CURRENTFONT("currentfont"), GLYPHSHOW("glyphshow"), STRINGWIDTH("stringwidth"), SHOW("show"), ASHOW("ashow"), WIDTHSHOW("widthshow"), AWIDTHSHOW("awidthshow"), XSHOW("xshow"), YSHOW("yshow"), XYSHOW("xyshow"), KSHOW("kshow"), CSHOW("cshow"), CHARPATH("charpath"), IMAGE("image"), COLORIMAGE("colorimage"), IMAGEMASK("imagemask"), SETCHARWIDTH("setcharwidth"), SETCACHEDEVICE("setcachedevice"), SETCACHEDEVICE2("setcachedevice2"), UNDEFINEFONT("undefinefont"), FONTDIRECTORY("FontDirectory"), SYSTEMDICT("systemdict"), STATUSDICT("statusdict"), ISOLATIN1ENCODING("ISOLatin1Encoding"), USERDICT("userdict"), GLOBALDICT("globaldict"), SETGLOBAL("setglobal"), CURRENTGLOBAL("currentglobal"), FILTER("filter"), CURRENTFILE("currentfile"), READ("read"), READSTRING("readstring"), READHEXSTRING("readhexstring"), EEXEC("eexec"), CLOSEFILE("closefile"), KNOWN("known"), WHERE("where"), UNDEF("undef"), STORE("store"), LOAD("load"), ARRAY_OPEN("["), ARRAY_CLOSE("]"), DICT_OPEN("<<"), DICT_CLOSE(">>"), ARRAY("array"), STRING("string"), ALOAD("aload"), ASTORE("astore"), LENGTH("length"), GET("get"), GETINTERVAL("getinterval"), PUTINTERVAL("putinterval"), PUT("put"), SAVE("save"), RESTORE("restore"), GSAVE("gsave"), GRESTORE("grestore"), GRESTOREALL("grestoreall"), NEWPATH("newpath"), MOVETO("moveto"), RMOVETO("rmoveto"), RLINETO("rlineto"), RCURVETO("rcurveto"), CURRENTPOINT("currentpoint"), PATHBBOX("pathbbox"), PATHFORALL("pathforall"), FLATTENPATH("flattenpath"), REVERSEPATH("reversepath"), SETFLAT("setflat"), CURRENTFLAT("currentflat"), LINETO("lineto"), CURVETO("curveto"), ARC("arc"), ARCN("arcn"), ARCT("arct"), ARCTO("arcto"), CLOSEPATH("closepath"), STROKE("stroke"), STROKEPATH("strokepath"), SHOWPAGE("showpage"), COPYPAGE("copypage"), ERASEPAGE("erasepage"), INITCLIP("initclip"), INITGRAPHICS("initgraphics"), FILL("fill"), EOFILL("eofill"), CLIP("clip"), RECTCLIP("rectclip"), RECTFILL("rectfill"), RECTSTROKE("rectstroke"), EOCLIP("eoclip"), SETLINEWIDTH("setlinewidth"), CURRENTLINEWIDTH("currentlinewidth"), SETMITERLIMIT("setmiterlimit"), CURRENTMITERLIMIT("currentmiterlimit"), SETLINECAP("setlinecap"), CURRENTLINECAP("currentlinecap"), SETLINEJOIN("setlinejoin"), CURRENTLINEJOIN("currentlinejoin"), SETDASH("setdash"), CURRENTDASH("currentdash"), SETCOLORSPACE("setcolorspace"), CURRENTCOLORSPACE("currentcolorspace"), SETCOLOR("setcolor"), CURRENTCOLOR("currentcolor"), SETCMYKCOLOR("setcmykcolor"), CURRENTCMYKCOLOR("currentcmykcolor"), SETGRAY("setgray"), CURRENTGRAY("currentgray"), SETRGBCOLOR("setrgbcolor"), SETHSBCOLOR("sethsbcolor"), CURRENTHSBCOLOR("currenthsbcolor"), CURRENTRGBCOLOR("currentrgbcolor"), MATRIX("matrix"), MAKEPATTERN("makepattern"), CURRENTMATRIX("currentmatrix"), DEFAULTMATRIX("defaultmatrix"), INITMATRIX("initmatrix"), SETMATRIX("setmatrix"), CONCAT("concat"), CONCATMATRIX("concatmatrix"), INVERTMATRIX("invertmatrix"), TRANSFORM("transform"), DTRANSFORM("dtransform"), ITRANSFORM("itransform"), IDTRANSFORM("idtransform"), TRANSLATE("translate"), SCALE("scale"), ROTATE("rotate"), READONLY("readonly"), EXECUTEONLY("executeonly"), NOACCESS("noaccess"), RCHECK("rcheck"), WCHECK("wcheck"), BIND("bind"), EXEC("exec"), IF("if"), IFELSE("ifelse"), REPEAT("repeat"), FOR("for"), FORALL("forall"), LOOP("loop"), EXIT("exit"), STOP("stop"), STOPPED("stopped"), GCHECK("gcheck"), VMSTATUS("vmstatus"), CURRENTPACKING("currentpacking"), SETPACKING("setpacking"), PACKEDARRAY("packedarray"), CVS("cvs"), RAND("rand"), SRAND("srand"), RRAND("rrand"), DEFINERESOURCE("defineresource"), FINDRESOURCE("findresource"), RESOURCESTATUS("resourcestatus"), RESOURCEFORALL("resourceforall"), UNDEFINERESOURCE("undefineresource"), FILE("file"), RUN("run"), BYTESAVAILABLE("bytesavailable"), READLINE("readline"), RESETFILE("resetfile"), FILEPOSITION("fileposition"), SETFILEPOSITION("setfileposition"), STATUS("status"), TOKEN("token"), WRITE("write"), WRITESTRING("writestring"), FLUSHFILE("flushfile"), FLUSH("flush"), PRINT("print"), CLIPPATH("clippath"), CURRENTPAGEDEVICE("currentpagedevice"), SETPAGEDEVICE("setpagedevice"), SETPATTERN("setpattern"), SHFILL("shfill"), PRINT_VALUE("="), PRINT_LITERAL("=="), SEARCH("search"), ANCHORSEARCH("anchorsearch"), MAXLENGTH("maxlength"), WRITEHEXSTRING("writehexstring"), IDENTMATRIX("identmatrix"), PRODUCT("product"), VERSION("version"), REVISION("revision"), SERIALNUMBER("serialnumber"), LANGUAGELEVEL("languagelevel"), REALTIME("realtime"), USERTIME("usertime"), QUIT("quit"), DEFINEUSEROBJECT("defineuserobject"), EXECUSEROBJECT("execuserobject"), UNDEFINEUSEROBJECT("undefineuserobject"), DELETEFILE("deletefile"), RENAMEFILE("renamefile"), FILENAMEFORALL("filenameforall"), STARTJOB("startjob"), GSTATE("gstate"), CURRENTGSTATE("currentgstate"), SETGSTATE("setgstate"), CLIPSAVE("clipsave"), CLIPRESTORE("cliprestore"), NULLDEVICE("nulldevice"), SETBBOX("setbbox"), CURRENTSTROKEADJUST("currentstrokeadjust"), SETSTROKEADJUST("setstrokeadjust"), CURRENTSMOOTHNESS("currentsmoothness"), SETSMOOTHNESS("setsmoothness"), UAPPEND("uappend"), UCACHE("ucache"), UPATH("upath"), UFILL("ufill"), UEOFILL("ueofill"), USTROKE("ustroke"), USTROKEPATH("ustrokepath"), INFILL("infill"), INEOFILL("ineofill"), INSTROKE("instroke"), INUFILL("inufill"), INUEOFILL("inueofill"), INUSTROKE("inustroke"), EXECFORM("execform"), CACHESTATUS("cachestatus"), CURRENTCACHEPARAMS("currentcacheparams"), SETCACHELIMIT("setcachelimit"), SETCACHEPARAMS("setcacheparams"), CURRENTUSERPARAMS("currentuserparams"), SETUSERPARAMS("setuserparams"), CURRENTSYSTEMPARAMS("currentsystemparams"), SETSYSTEMPARAMS("setsystemparams"), GETUSERPARAM("getuserparam"), GETSYSTEMPARAM("getsystemparam"), CURRENTDEVPARAMS("currentdevparams"), SETDEVPARAMS("setdevparams"), SETVMTHRESHOLD("setvmthreshold"), VMRECLAIM("vmreclaim"), FINDENCODING("findencoding"), ROOTFONT("rootfont"), CURRENTTRANSFER("currenttransfer"), SETTRANSFER("settransfer"), CURRENTCOLORTRANSFER("currentcolortransfer"), SETCOLORTRANSFER("setcolortransfer"), CURRENTBLACKGENERATION("currentblackgeneration"), SETBLACKGENERATION("setblackgeneration"), CURRENTUNDERCOLORREMOVAL("currentundercolorremoval"), SETUNDERCOLORREMOVAL("setundercolorremoval"), CURRENTOVERPRINT("currentoverprint"), SETOVERPRINT("setoverprint"), CURRENTOVERPRINTMODE("currentoverprintmode"), SETOVERPRINTMODE("setoverprintmode"), CURRENTSCREEN("currentscreen"), SETSCREEN("setscreen"), CURRENTCOLORSCREEN("currentcolorscreen"), SETCOLORSCREEN("setcolorscreen"), CURRENTHALFTONE("currenthalftone"), SETHALFTONE("sethalftone"), CURRENTCOLORRENDERING("currentcolorrendering"), SETCOLORRENDERING("setcolorrendering"), CURRENTOBJECTFORMAT("currentobjectformat"), SETOBJECTFORMAT("setobjectformat"), PRINTOBJECT("printobject"), WRITEOBJECT("writeobject"), COMPOSEFONT("composefont"), BEGINREARRANGEDFONT("beginrearrangedfont"), ENDREARRANGEDFONT("endrearrangedfont"), BEGINUSEMATRIX("beginusematrix"), ENDUSEMATRIX("endusematrix"), BEGINCMAP("begincmap"), ENDCMAP("endcmap"), BEGINCODESPACERANGE("begincodespacerange"), ENDCODESPACERANGE("endcodespacerange"), BEGINBFCHAR("beginbfchar"), ENDBFCHAR("endbfchar"), BEGINBFRANGE("beginbfrange"), ENDBFRANGE("endbfrange"), BEGINCIDCHAR("begincidchar"), ENDCIDCHAR("endcidchar"), BEGINCIDRANGE("begincidrange"), ENDCIDRANGE("endcidrange"), BEGINNOTDEFCHAR("beginnotdefchar"), ENDNOTDEFCHAR("endnotdefchar"), BEGINNOTDEFRANGE("beginnotdefrange"), ENDNOTDEFRANGE("endnotdefrange"), USECMAP("usecmap"), USEFONT("usefont"), UCACHESTATUS("ucachestatus"), SETUCACHEPARAMS("setucacheparams"), FINDCOLORRENDERING("findcolorrendering"), CURRENTSHARED("currentshared"), SETSHARED("setshared"), STARTDATA("StartData"), DEFINEUSERNAME("defineusername"), SCHECK("scheck"), STACK("stack"), PSTACK("pstack"), START("start"), EXECUTIVE("executive"), ECHO("echo"), PROMPT("prompt"), UNKNOWN("");
        final String text;
        Opcode(String text) { this.text=text; }
        boolean trappingOperator(){
            return this==CURRENTTRAPPARAMS||this==SETTRAPPARAMS||this==SETTRAPZONE;
        }
        boolean bitmapOperator(){return this==ADDGLYPH||this==REMOVEGLYPHS||this==REMOVEALL;}
        boolean procedureSetOperator(){
            return cidOperator()||bitmapOperator()||trappingOperator()||this==FONTSET_STARTDATA;
        }
        boolean cidOperator(){
            return switch(this){
                case BEGINREARRANGEDFONT,ENDREARRANGEDFONT,BEGINUSEMATRIX,ENDUSEMATRIX,
                    BEGINCMAP,ENDCMAP,USEFONT,USECMAP,BEGINBFCHAR,ENDBFCHAR,BEGINBFRANGE,ENDBFRANGE,BEGINCIDCHAR,ENDCIDCHAR,BEGINCIDRANGE,ENDCIDRANGE,
                    BEGINCODESPACERANGE,ENDCODESPACERANGE,BEGINNOTDEFCHAR,ENDNOTDEFCHAR,
                    BEGINNOTDEFRANGE,ENDNOTDEFRANGE,STARTDATA -> true;
                default -> false;
            };
        }
        static final Map<String,Opcode> BY_NAME;
        static {
            var map=new HashMap<String,Opcode>();
            for(var op:values()) if(op!=UNKNOWN&&op!=FONTSET_STARTDATA) map.put(op.text,op);
            BY_NAME=Map.copyOf(map);
        }
    }
    static Set<String> registeredNames() {return Opcode.BY_NAME.keySet();}
    record Command(String text,Opcode opcode) {
        Command(String text) { this(text,Opcode.BY_NAME.getOrDefault(text,Opcode.UNKNOWN)); }
        private static final Map<String,Command> BUILTINS=commands();
        private static Map<String,Command> commands(){
            var result=new HashMap<String,Command>();
            Opcode.BY_NAME.forEach((name,opcode)->result.put(name,new Command(name,opcode)));
            return Map.copyOf(result);
        }
        static Command of(String text){
            var known=BUILTINS.get(text);
            return known!=null?known:new Command(text,Opcode.UNKNOWN);
        }
    }
    private static final class Instructions {
        private static final byte NUMBER=0, OBJECT=1, COMMAND=2, BOUND=3;
        final byte[] kinds;
        final double[] numbers;
        final Object[] operands;
        Instructions(List<Object> body) {
            int n=body.size();
            kinds=new byte[n];
            // Pure numeric and operator-only bodies need just one payload array.
            double[] values=null;
            Object[] items=null;
            for(int i=0;i<n;i++) {
                Object item=body.get(i);
                if(item instanceof Double value) {
                    if(values==null)values=new double[n];
                    kinds[i]=NUMBER;values[i]=value;
                } else {
                    kinds[i]=item instanceof Command?COMMAND:item instanceof Opcode?BOUND:OBJECT;
                    if(items==null)items=new Object[n];
                    items[i]=item;
                }
            }
            numbers=values;
            operands=items;
        }
    }
    /** Immutable parsed program, reusable across independent executions. */
    public static final class Program {
        private final Instructions body;
        private final int tokenCount;
        private final LanguageLevel level;
        private Program(List<Object> body,int tokenCount,LanguageLevel level) {
            this.level=level;
            this.body=new Instructions(body);this.tokenCount=tokenCount;
        }
    }
    static Procedure zeroToneProcedure(){return new Procedure(List.of(Opcode.POP,0d));}
    enum Mark { ARRAY }
    public enum NullValue { INSTANCE }
    // PLRM Tables 3.2 and 5.2. A fontID is an opaque simple object.
    private static final class FontId {}
    /** Job-local positive lookups. A stack change invalidates all names. A
     * dictionary write (including undo) invalidates only its own hash slot. */
    private static final class CommandCache {
        private final String[] names=new String[256];
        private final Object[] values=new Object[256];
        private final byte[] occupied=new byte[256];
        private int size;
        private int slot(String name){
            int hash=name.hashCode();
            return (hash^(hash>>>16))&255;
        }
        void invalidate(Object key){
            if(key instanceof String name)values[slot(name)]=null;
        }
        void remember(int index,String name,Object value){
            if(names[index]==null)occupied[size++]=(byte)index;
            names[index]=name;
            values[index]=value;
        }
        void clear(){
            // Short-lived dictionaries tend to resolve only a handful of names.
            // Release cached composites immediately on end or restore.
            while(size>0){
                int index=occupied[--size]&255;
                names[index]=null;
                values[index]=null;
            }
        }
    }
    // PLRM §3.3.9. Composite keys compare by identity, independently of access
    // and executable attributes. Never hash the content of a mutable or cyclic key.
    private static final class IdentityKey {
        final Object value;
        private final Object storage;
        private final int offset,length;
        IdentityKey(Object value){
            this.value=value;
            value=ExecutionOverride.data(value);
            // Boolean identity keys use the two canonical objects.
            if(value instanceof Boolean b)value=b?Boolean.TRUE:Boolean.FALSE;
            PsArray array=State.arrayCells(value);
            if(array==null){
                storage=value instanceof State.GState g?g.value():FileView.stream(value);
                offset=0;length=-1;
            }else{
                length=array.size();offset=length==0?0:array.storageOffset();
                storage=length==0?PsArray.class:array.storageIdentity();
            }
        }
        @Override public int hashCode(){return (System.identityHashCode(storage)*31+offset)*31+length;}
        @Override public boolean equals(Object other){
            return other instanceof IdentityKey key&&storage==key.storage&&offset==key.offset&&length==key.length;
        }
    }
    // Numerically equal integer and real keys share a slot. Keep the key
    // created on first insertion so forall can return its original type.
    private record NumericKey(Object original) {
        @Override public int hashCode(){return Double.hashCode(number(original)+0d);}
        @Override public boolean equals(Object other){
            return other instanceof NumericKey key&&PsNumbers.equal(number(original),number(key.original));
        }
    }
    private static class Dictionary extends HashMap<Object,Object> {
        private static final long serialVersionUID = 1L;
        private transient CommandCache commands;
        // Analysis metadata for a scaled font, never a PostScript dictionary entry.
        private transient String fontSubstitution;
        private transient boolean registeredFont,cidLeaf;
        private transient Dictionary originalFont;
        private transient GraphicsModel.Matrix fontScale;
        private transient boolean definedBitmapFont;
        private transient BitmapFontCache.Glyph bitmapGlyph;
        // Kept with the CharStrings dictionary so scaled and re-encoded copies
        // share the program without exposing host objects as PostScript values.
        private transient CffOutline cffProgram;
        @Override public Object put(Object key,Object value){
            if(commands!=null)commands.invalidate(key);
            return super.put(key,value);
        }
        @Override public Object remove(Object key){
            if(commands!=null)commands.invalidate(key);
            return super.remove(key);
        }
        boolean fixedCapacity;
        int declaredCapacity;
        Dictionary(){super();declaredCapacity=0;}
        Dictionary(int expectedSize){super(Math.min(4096,(int)Math.ceil(expectedSize/0.75)));declaredCapacity=expectedSize;}
        int maximumLength(){return Math.max(declaredCapacity,size());}
        boolean readOnly;
        void writable() {if(readOnly) throw error("invalidaccess");}
    }
    // PLRM §§3.7.2 and 8.2. A reference to the local FontDirectory must
    // keep seeing changes to both layers, including VM undo operations.
    private static final class FontLayer extends Dictionary {
        private static final long serialVersionUID=1L;
        private final Dictionary visible;
        private final Dictionary local;
        private Dictionary shared;
        FontLayer(Dictionary visible,Dictionary local){
            this.visible=visible;
            this.local=local;
        }
        @Override public Object put(Object key,Object value){
            var old=super.put(key,value);
            if(local==null||!local.containsKey(key))visible.put(key,value);
            return old;
        }
        @Override public Object remove(Object key){
            var old=super.remove(key);
            if(shared!=null&&shared.containsKey(key))visible.put(key,shared.get(key));
            else if(local==null||!local.containsKey(key))visible.remove(key);
            return old;
        }
    }
    private final int limit;
    private final int maxSourceChars,maxImageSamples,maxImagePixels;
    private final FontMetricsProvider fontMetrics;
    private final DctDecoder dctDecoder;
    private final CmykColorTransform cmykTransform;
    private final VirtualFileSystem.Store fileSystem;
    public enum MaskSampling { HONOR_HINT, NEAREST }
    private final MaskSampling maskSampling;
    /** Controls only the fate of page marks after copypage (PLRM §8.2). */
    public enum CopyPageMode { RETAIN_LEVEL_1_2, ERASE_LEVEL_3 }
    private final CopyPageMode copyPageMode;
    private final LanguageLevel languageLevel;
    private final ClipPathResolver clipResolver;
    private final RasterDevice rasterDevice;
    /** Transform between retained page points and a top-down raster. The optional
     * initial translation is discarded by initmatrix and device resets. */
    public record RasterDevice(double x,double y,double pixelsPerPoint,int width,int height){
        public RasterDevice {
            if(!(pixelsPerPoint>0)||width<1||height<1||!Double.isFinite(pixelsPerPoint)
                    ||!Double.isFinite(1/(pixelsPerPoint*pixelsPerPoint))||!Double.isFinite(pixelsPerPoint*pixelsPerPoint)||!Double.isFinite(x)||!Double.isFinite(y)
                    ||!Double.isFinite(x*pixelsPerPoint)||!Double.isFinite(height+y*pixelsPerPoint))
                throw new IllegalArgumentException("Invalid raster device");
        }
        GraphicsModel.Matrix transform(){
            return new GraphicsModel.Matrix(pixelsPerPoint,0,0,-pixelsPerPoint,-x*pixelsPerPoint,height+y*pixelsPerPoint);
        }
    }
    record PatternPaint(Map<?,Object> definition,GraphicsModel.Matrix matrix,boolean uncolored) {}
    public Interpreter(int limit) {this(limit,(name,text)->{throw error("unsupported font metrics: "+name);});}
    public Interpreter(int limit,FontMetricsProvider fontMetrics) {this(limit,fontMetrics,1_000_000,limit,limit);}
    public Interpreter(int limit,FontMetricsProvider fontMetrics,int maxSourceChars,int maxImageSamples,int maxImagePixels) {
        this(limit,fontMetrics,maxSourceChars,maxImageSamples,maxImagePixels,null);
    }
    public Interpreter(int limit,FontMetricsProvider fontMetrics,int maxSourceChars,int maxImageSamples,int maxImagePixels,DctDecoder dctDecoder){
        this(limit,fontMetrics,maxSourceChars,maxImageSamples,maxImagePixels,dctDecoder,null);
    }
    public Interpreter(int limit,FontMetricsProvider fontMetrics,int maxSourceChars,int maxImageSamples,int maxImagePixels,DctDecoder dctDecoder,CmykColorTransform cmykTransform){
        this(limit,fontMetrics,maxSourceChars,maxImageSamples,maxImagePixels,dctDecoder,cmykTransform,null);
    }
    public Interpreter(int limit,FontMetricsProvider fontMetrics,int maxSourceChars,int maxImageSamples,int maxImagePixels,DctDecoder dctDecoder,CmykColorTransform cmykTransform,VirtualFileSystem fileSystem){
        this(limit,fontMetrics,maxSourceChars,maxImageSamples,maxImagePixels,dctDecoder,cmykTransform,fileSystem,null);
    }
    public Interpreter(int limit,FontMetricsProvider fontMetrics,int maxSourceChars,int maxImageSamples,int maxImagePixels,DctDecoder dctDecoder,CmykColorTransform cmykTransform,VirtualFileSystem fileSystem,ClipPathResolver clipResolver){
        this(limit,fontMetrics,maxSourceChars,maxImageSamples,maxImagePixels,dctDecoder,cmykTransform,fileSystem,clipResolver,MaskSampling.HONOR_HINT);
    }
    public Interpreter(int limit,FontMetricsProvider fontMetrics,int maxSourceChars,int maxImageSamples,int maxImagePixels,
                       DctDecoder dctDecoder,CmykColorTransform cmykTransform,VirtualFileSystem fileSystem,
                       ClipPathResolver clipResolver,MaskSampling maskSampling){
        this(limit,fontMetrics,maxSourceChars,maxImageSamples,maxImagePixels,dctDecoder,cmykTransform,fileSystem,clipResolver,maskSampling,null);
    }
    public Interpreter(int limit,FontMetricsProvider fontMetrics,int maxSourceChars,int maxImageSamples,int maxImagePixels,
                       DctDecoder dctDecoder,CmykColorTransform cmykTransform,VirtualFileSystem fileSystem,
                       ClipPathResolver clipResolver,MaskSampling maskSampling,RasterDevice rasterDevice){
        this(limit,fontMetrics,maxSourceChars,maxImageSamples,maxImagePixels,dctDecoder,cmykTransform,
                fileSystem==null?null:fileSystem.store(),clipResolver,maskSampling,rasterDevice,CopyPageMode.RETAIN_LEVEL_1_2,LanguageLevel.COMPATIBILITY);
    }
    private Interpreter(int limit,FontMetricsProvider fontMetrics,int maxSourceChars,int maxImageSamples,int maxImagePixels,
                        DctDecoder dctDecoder,CmykColorTransform cmykTransform,VirtualFileSystem.Store fileSystem,
                        ClipPathResolver clipResolver,MaskSampling maskSampling,RasterDevice rasterDevice,
                        CopyPageMode copyPageMode,LanguageLevel languageLevel){
        this.languageLevel=Objects.requireNonNull(languageLevel);
        this.copyPageMode=Objects.requireNonNull(copyPageMode);
        this.rasterDevice=rasterDevice;
        this.maskSampling=Objects.requireNonNull(maskSampling);
        this.fontMetrics=Objects.requireNonNull(fontMetrics);this.dctDecoder=dctDecoder;this.cmykTransform=cmykTransform;this.fileSystem=fileSystem;this.clipResolver=clipResolver;
        if (limit <= 0||maxSourceChars<=0||maxImageSamples<=0||maxImagePixels<=0) throw new IllegalArgumentException("limit");
        this.limit = limit;
        this.maxSourceChars=maxSourceChars;this.maxImageSamples=maxImageSamples;this.maxImagePixels=maxImagePixels;
    }
    /**
     * Return an interpreter sharing this configuration and its host services.
     * Existing constructors retain marks after copypage. Both modes keep the
     * graphics state. This choice does not restrict the available operators.
     */
    public Interpreter withCopyPageMode(CopyPageMode mode){
        return new Interpreter(limit,fontMetrics,maxSourceChars,maxImageSamples,maxImagePixels,dctDecoder,
                cmykTransform,fileSystem,clipResolver,maskSampling,rasterDevice,mode,languageLevel);
    }

    public LanguageLevel languageLevel(){return languageLevel;}

    /** Select a profile and its standard copypage policy without sharing job state. */
    public Interpreter withLanguageLevel(LanguageLevel level){
        var policy=level==LanguageLevel.LEVEL_3?CopyPageMode.ERASE_LEVEL_3:CopyPageMode.RETAIN_LEVEL_1_2;
        return new Interpreter(limit,fontMetrics,maxSourceChars,maxImageSamples,maxImagePixels,dctDecoder,
                cmykTransform,fileSystem,clipResolver,maskSampling,rasterDevice,policy,level);
    }
    public List<Double> execute(String source) {
        return executeObjects(source).stream().map(Interpreter::number).toList();
    }
    public List<Object> executeObjects(String source) {
        return executeObjects(compile(source));
    }
    public List<Object> executeObjects(Program program) {
        return externalStack(evaluate(program));
    }
    // Expose public values at the Java boundary. PostScript observes reference
    // attributes through xcheck and type before this conversion.
    private static List<Object> externalStack(State state){
        return state.stack.snapshot().stream().map(ExecutionOverride::data).map(v->switch(v){
            case PsString str -> str.toString();
            case PsNumbers.WholeReal real -> Double.valueOf(real.value());
            case Command name -> new Name(name.text());
            default -> v;
        }).toList();
    }
    public List<Double> execute(Program program) {
        return executeObjects(program).stream().map(Interpreter::number).toList();
    }
    public GraphicsModel.Page render(String source) { return render(compile(source)); }
    public GraphicsModel.Page render(Program program) { return evaluate(program).graphics.page(); }
    public List<GraphicsModel.Page> renderPages(String source) {return renderPages(compile(source));}
    public List<GraphicsModel.Page> renderPages(Program program) {return evaluate(program).graphics.pages();}
    public Program compile(String source) {
        var tokens = Lexer.scan(source,limit,maxSourceChars,languageLevel);
        var frames = new ArrayDeque<List<Object>>();
        frames.push(new ArrayList<>());
        for (var token : tokens) {
            parseToken(frames,token);
        }
        if (frames.size() != 1) throw error("syntaxerror: unclosed procedure");
        return new Program(frames.pop(),tokens.size(),languageLevel);
    }
    private record ImmediateName(String text){}
    private static void parseToken(ArrayDeque<List<Object>> frames,Lexer.Token token) {
            switch (token.kind()) {
                case NUMBER -> frames.peek().add(PsNumbers.literal(token.text(),finite(PsNumbers.parse(token.text()))));
                case NAME -> frames.peek().add(Command.of(token.text()));
                case LITERAL_NAME -> frames.peek().add(new Name(token.text()));
                case IMMEDIATE_NAME -> frames.peek().add(new ImmediateName(token.text()));
                case STRING -> frames.peek().add(new LiteralString(token.text()));
                case BINARY -> frames.peek().add(new BinaryLiteral(token.text(),frames.size()==1));
                case DELIMITER -> {
                    if (token.text().equals("{")) {
                        if (frames.size() >= 128) throw error("syntax nesting limit");
                        frames.push(new ArrayList<>());
                    } else if (token.text().equals("}") && frames.size() > 1) {
                        var proc = new Procedure(frames.pop());
                        frames.peek().add(proc);
                    } else if (token.text().equals("[") || token.text().equals("]") || token.text().equals("<<") || token.text().equals(">>")) {
                        frames.peek().add(Command.of(token.text()));
                    } else throw error("syntaxerror: unsupported delimiter: " + token.text());
                }
            }
    }
    /** Execute top-level objects incrementally, preserving a single runtime state. */
    public List<Object> executeStreaming(String source) {return externalStack(evaluateStreaming(source));}
    public GraphicsModel.Page renderStreaming(String source) {return evaluateStreaming(source).graphics.page();}
    /** The caller owns the stream; reading is buffered and raw bytes use Latin-1 semantics. */
    public List<Object> executeStreaming(InputStream source) {return externalStack(evaluateStreaming(streamCursor(source)));}
    public GraphicsModel.Page renderStreaming(InputStream source) {return evaluateStreaming(streamCursor(source)).graphics.page();}
    private static final class SelectedPage extends RuntimeException {
        private static final long serialVersionUID=1L;
        final transient GraphicsModel.Page page;
        SelectedPage(GraphicsModel.Page page){super(null,null,false,false);this.page=page;}
    }
    /** Stop at the first page boundary. Later pages and trailers are not evaluated. */
    public GraphicsModel.Page renderFirstPageStreaming(InputStream source){
        return renderPageStreaming(source,1);
    }
    /** One-based selection. Discard earlier pages and stop at the requested boundary. */
    public GraphicsModel.Page renderPageStreaming(InputStream source,int number){
        if(number<1)throw new IllegalArgumentException("Invalid page");
        int[] remaining={number};
        try{renderPagesStreaming(source,page->{if(--remaining[0]==0)throw new SelectedPage(page);});}
        catch(SelectedPage result){return result.page;}
        throw error("missing page");
    }
    /**
     * Forward-only job, retaining the lexer and interpreter between requests.
     * The caller owns the stream and must dedicate this interpreter to the job.
     * A page boundary inside an operator can only be resumed after that operator
     * returns. Check canAdvance() before asking for another page.
     */
    public PageCursor openPages(InputStream source){
        return new PageCursor(streamCursor(Objects.requireNonNull(source)));
    }

    public final class PageCursor implements AutoCloseable {
        private Lexer.Cursor input;
        private State state;
        private int emitted,requested;
        private GraphicsModel.Page selected;

        private PageCursor(Lexer.Cursor source){
            input=source;
            state=new State(this::accept);
            state.input=source;
        }
        private void accept(GraphicsModel.Page page){
            // A second output in the same operation has no safe continuation.
            // Stop instead of accumulating an unbounded page queue.
            if(selected!=null)throw new SelectedPage(selected);
            if(++emitted==requested)selected=page;
        }
        public boolean canAdvance(){return state!=null;}
        /** Logical PostScript VM units, not resident heap bytes. */
        public long liveVmUnits(){
            if(state==null)throw new IllegalStateException("Closed page cursor");
            return state.allocatedUnits+state.globalUnits;
        }
        public GraphicsModel.Page advanceTo(int number){
            var page=advanceOrNull(number);
            if(page==null)throw error("missing page");
            return page;
        }
        /** Returns null only when execution ended before the requested page. */
        public GraphicsModel.Page advanceOrNull(int number){
            if(state==null)throw new IllegalStateException("Closed page cursor");
            if(number<=emitted)throw new IllegalArgumentException("Expected a later page");
            requested=number;
            boolean resume=false;
            try{
                try{
                    executeCursor(state,input,0,this);
                    if(selected!=null){
                        resume=state.input==input;
                        return selected;
                    }
                }catch(SelectedPage stop){
                    return stop.page;
                }catch(QuitSignal quit){
                    // Finish any unshown page, as in renderPagesStreaming.
                }
                state.finishIo();
                state.graphics.finishPages();
                return selected;
            }finally{
                selected=null;
                if(!resume)close();
            }
        }
        @Override public void close(){
            var active=state;
            state=null;
            input=null;
            if(active!=null)active.closeFilters();
        }
    }

    /** Optional mapped text in paint order. Unknown encodings invalidate extraction for the page. */
    public interface AnalysisSink extends StructuredSink {
        default boolean locateText() { return false; }
        default void runStart(int drawing) {}
        default void font(String name,boolean substitute,int mapped,int missing) {}
        default void paintOrigin(int drawing,int offset) {}
        void resource(String type,String label);
        void erased();
    }

    @FunctionalInterface public interface StructuredSink extends java.util.function.Consumer<GraphicsModel.Page> {
        void page(GraphicsModel.Page page,List<String> runs);
        @Override default void accept(GraphicsModel.Page page){ page(page,List.of()); }
    }

    public List<GraphicsModel.Page> renderPagesStreaming(InputStream source) {return evaluateStreaming(streamCursor(source)).graphics.pages();}
    public List<GraphicsModel.Page> renderPagesStreaming(String source) {return evaluateStreaming(source).graphics.pages();}
    /** Emits completed pages synchronously, without retaining previous pages in the interpreter. */
    public void renderPagesStreaming(InputStream source,java.util.function.Consumer<GraphicsModel.Page> sink){
        evaluateStreaming(streamCursor(source),Objects.requireNonNull(sink)).graphics.finishPages();
    }
    /** Stream text input without first retaining every page in a list. */
    public void renderPagesStreaming(String source,java.util.function.Consumer<GraphicsModel.Page> sink){
        evaluateStreaming(new Lexer.Cursor(source,limit,maxSourceChars),Objects.requireNonNull(sink)).graphics.finishPages();
    }
    private Lexer.Cursor streamCursor(InputStream source){
        return Lexer.Cursor.fromStream(source,limit,maxSourceChars);
    }
    private State evaluateStreaming(String source) {return evaluateStreaming(new Lexer.Cursor(source,limit,maxSourceChars));}
    private State evaluateStreaming(Lexer.Cursor cursor) {return evaluateStreaming(cursor,null);}
    private State evaluateStreaming(Lexer.Cursor cursor,java.util.function.Consumer<GraphicsModel.Page> sink) {
        var state=new State(sink);
        state.input=cursor;
        try {try{executeCursor(state,cursor,0);}catch(QuitSignal ignored){/* isolated job ended */}state.finishIo();}finally{state.closeFilters();}
        if(state.operatorPairs!=null){
            var ops=Opcode.values();
            for(int a=0;a<ops.length;a++)for(int b=0;b<ops.length;b++){
                long count=state.operatorPairs[a*ops.length+b];
                if(count!=0)System.err.println("postscript.pair\t"+ops[a].name()+"\t"+ops[b].name()+"\t"+count);
                long bound=state.boundPairs[a*ops.length+b];
                if(bound!=0)System.err.println("postscript.boundpair\t"+ops[a].name()+"\t"+ops[b].name()+"\t"+bound);
            }
        }
        if(state.operatorCounts!=null){
            for(var opcode:Opcode.values()){
                long count=state.operatorCounts[opcode.ordinal()];
                if(count!=0)System.err.println("postscript.operator\t"+opcode.name()+"\t"+count);
            }
        }
        return state;
    }
    public record DebugCall(String name,int offset,int index,int length) {}
    public record DebugDictionary(String name,List<String> entries) {
        public DebugDictionary { entries=List.copyOf(entries); }
    }

    /** One bounded debug replay. Step zero is before the first instruction.
     * Offsets refer to the original source, or -1 for generated code. */
    public record DebugFrame(GraphicsModel.Page page, int step, int offset, String next,
            int operands, List<String> stack, int dictionaries, List<String> bindings,
            int procedures, int remaining, GraphicsModel.Matrix matrix, double width,
            GraphicsModel.Color color, String failure, List<DebugCall> calls,
            List<DebugDictionary> scopes, boolean hit) {
        public DebugFrame {
            stack=List.copyOf(stack);
            bindings=List.copyOf(bindings);
            calls=List.copyOf(calls);
            scopes=List.copyOf(scopes);
        }
    }

    /** Replay from a fresh job to a step or to the next occurrence of a source
     * offset after that step. No state or mutable PostScript objects escape. */
    public DebugFrame debug(String source, int step, int breakpoint) {
        if(breakpoint < -1)throw error("invalid debug target");
        return breakpoint<0 ? debug(source,step,0,Set.of())
                : debug(source,Integer.MAX_VALUE,step,Set.of(breakpoint));
    }

    /** Stop before the target instruction or the first enabled breakpoint at
     * or after resumeFrom. Repeated visits to an offset are distinct hits. */
    public DebugFrame debug(String source,int step,int resumeFrom,Set<Integer> breakpoints) {
        return replay(new State(),source,step,resumeFrom,breakpoints);
    }

    /** Drawing i describes frame.page().drawings().get(i), including partial previews. */
    public record Inspection(DebugFrame frame,List<DrawingTrace> drawings) {
        public Inspection {
            drawings=List.copyOf(drawings);
            if(frame.page().drawings().size()!=drawings.size())
                throw error("inconsistent drawing trace");
        }
    }

    /** Opt in to source attribution during the same bounded replay that paints the page. */
    public Inspection inspect(String source,int step,int resumeFrom,Set<Integer> breakpoints) {
        var state=new State(null,true);
        var frame=replay(state,source,step,resumeFrom,breakpoints);
        var recorder=Objects.requireNonNull(state.debug.recorder, "Missing inspection recorder");
        return new Inspection(frame,recorder.traces());
    }

    /** Opt-in profiling and conditional stops share the debugger's replay.
     * With trace=false the replay never constructs drawing provenance. */
    public ExecutionProfile profile(String source, int step, int resumeFrom, Set<Integer> breakpoints,
                                    boolean trace, ExecutionProfile.Condition condition) {
        if (source.length() > maxSourceChars) throw error("source limit");
        var state = new State(null, trace);
        var usage = new ResourceUsage(value -> state.noAccessObjects.contains(value)
                || state.executeOnlyObjects.contains(value));
        var profile = new ProfileCollector(source, limit, condition, usage);
        var frame = replay(state, source, step, resumeFrom, breakpoints, profile);
        var recorder = state.debug.recorder;
        return profile.result(frame, recorder == null ? List.of() : recorder.traces());
    }

    private DebugFrame replay(State state,String source,int step,int resumeFrom,Set<Integer> breakpoints) {
        return replay(state, source, step, resumeFrom, breakpoints, null);
    }

    private DebugFrame replay(State state,String source,int step,int resumeFrom,Set<Integer> breakpoints,
                              ProfileCollector profile) {
        if(step<0 || resumeFrom<0)throw error("invalid debug target");
        var cursor=new Lexer.Cursor(source,limit,maxSourceChars);
        state.input=cursor;
        state.debug=new DebugTarget(cursor,step,resumeFrom,Set.copyOf(breakpoints));
        state.debug.profile=profile;
        if(state.graphics instanceof DrawingTrace.Recorder recorder)state.debug.recorder=recorder;
        try {
            try {executeCursor(state,cursor,0);} catch(QuitSignal ignored){/* normal completion */}
            state.finishIo();
            return state.frame(true,null);
        } catch(DebugPause pause) {
            return pause.frame;
        } catch(IllegalArgumentException failure) {
            if(state.debug.fault==DebugTarget.origin(failure)){
                state.debug.calls.clear();
                state.debug.calls.addAll(state.debug.faultCalls);
            }
            return state.frame(false,failure.getMessage());
        } finally {
            state.closeFilters();
        }
    }

    private static final class DebugPause extends RuntimeException {
        private static final long serialVersionUID=1L;
        final transient DebugFrame frame;
        DebugPause(DebugFrame frame){super(null,null,false,false);this.frame=frame;}
    }

    private static final class DebugTarget {
        final Lexer.Cursor source;
        final int target, resumeFrom;
        final Set<Integer> breakpoints;
        final ArrayList<DebugCall> calls=new ArrayList<>();
        DrawingTrace.Recorder recorder;
        ProfileCollector profile;
        Throwable fault;
        static Throwable origin(Throwable ex){
            while(ex.getCause() instanceof IllegalArgumentException cause)ex=cause;
            return ex;
        }
        List<DebugCall> faultCalls;
        boolean hit;
        final IdentityHashMap<Procedure,List<Integer>> positions=new IdentityHashMap<>();
        int count, offset=-1;
        Object instruction;
        DebugTarget(Lexer.Cursor source,int target,int resumeFrom,Set<Integer> breakpoints){
            this.source=source;
            this.target=target;
            this.resumeFrom=resumeFrom;
            this.breakpoints=breakpoints;
        }
    }

    private void executeCursor(State state,Lexer.Cursor cursor,int depth) {
        // A nested file or executable string has its own source coordinate system.
        if(depth>0 && state.debug!=null && state.debug.recorder!=null){
            var recorder=state.debug.recorder;
            recorder.enter(0);
            try {executeCursor(state,cursor,depth,null);}
            finally {recorder.leave();}
        }else executeCursor(state,cursor,depth,null);
    }
    private void executeCursor(State state,Lexer.Cursor cursor,int depth,PageCursor job) {
        var frames=new ArrayDeque<List<Object>>();
        frames.push(new ArrayList<>());
        var debug=state.debug;
        var offsets=debug==null?null:new ArrayDeque<List<Integer>>();
        for(Lexer.Token token;state.input==cursor&&(token=cursor.next(state.objectFormat!=0,languageLevel))!=null;) {
            Object item;
            if(debug!=null){
                int offset=debug.source==cursor?token.offset():-1;
                if(token.kind()==Lexer.Kind.DELIMITER && token.text().equals("{")){
                    if(!offsets.isEmpty())offsets.peek().add(offset);
                    offsets.push(new ArrayList<>());
                } else if(!offsets.isEmpty() && !(token.kind()==Lexer.Kind.DELIMITER && token.text().equals("}"))){
                    offsets.peek().add(offset);
                }
            }
            if(frames.size()==1&&token.kind()==Lexer.Kind.NAME)item=Command.of(token.text());
            else if(frames.size()==1&&token.kind()==Lexer.Kind.NUMBER)
                item=PsNumbers.literal(token.text(),finite(PsNumbers.parse(token.text())));
            else{
                state.readToken(cursor,frames,token);
                if(debug!=null && token.kind()==Lexer.Kind.DELIMITER && token.text().equals("}"))
                    debug.positions.put((Procedure)frames.peek().getLast(),offsets.pop());
                if(frames.size()!=1||frames.peek().isEmpty())continue;
                item=frames.peek().removeLast();
            }
            cursor.consumeTokenSeparator();
            if(debug!=null)state.before(item,debug.source==cursor?token.offset():-1);
            try {
                if (depth==0 && state.graphics.auditing()) state.graphics.sourceOffset=token.offset();
                state.runSingle(item,depth);
                if(job!=null && job.selected!=null)return;
            }
            catch(IllegalArgumentException e){throw new IllegalArgumentException(e.getMessage()+" [source offset "+token.offset()+", token "+token.kind()+"]",e);}
        }
        if(frames.size()!=1) throw error("syntaxerror: unclosed procedure");
    }
    private State evaluate(Program program) {
        Objects.requireNonNull(program);
        if(program.level!=languageLevel)throw error("compiled program has a different language profile");
        if(program.tokenCount>limit) throw error("token limit");
        var state = new State();
        try {try{state.run(program.body,0,null);}catch(QuitSignal ignored){/* isolated job ended */}state.finishIo();}finally{state.closeFilters();}
        return state;
    }
    private static IllegalArgumentException error(String message) { return new IllegalArgumentException(message); }
    private static double finite(double n) {
        if (!Double.isFinite(n)) throw error("undefinedresult");
        return n;
    }
    private static double number(Object o) {
        o=ExecutionOverride.data(o);
        if (o instanceof Double n) return n;
        if (o instanceof PsNumbers.WholeReal r) return r.value();
        throw error("typecheck");
    }
    private static int integer(Object o) {
        if(ExecutionOverride.data(o) instanceof PsNumbers.WholeReal)throw error("typecheck");
        double n=number(o);
        if(!PsNumbers.integral(n)||n<Integer.MIN_VALUE||n>Integer.MAX_VALUE) throw error("typecheck");
        return (int)n;
    }
    private static boolean bool(Object o) {
        if (ExecutionOverride.data(o) instanceof Boolean b) return b;
        throw error("typecheck");
    }
    private static Procedure procedure(Object o) {
        if (o instanceof Procedure p) return p;
        throw error("typecheck");
    }
    private static final class LoopExit extends RuntimeException {
        private static final long serialVersionUID=1L;
        LoopExit() {super(null,null,false,false);}
    }
    private static final class QuitSignal extends RuntimeException {private static final long serialVersionUID=1L;QuitSignal(){super(null,null,false,false);}}
    private static final class StopSignal extends RuntimeException {
        private static final long serialVersionUID=1L;
        StopSignal(){super(null,null,false,false);}
    }
    /** Parameter diagnostics survive unwinding without adding mutable state to a dictionary. */
    private static final class ParameterError extends IllegalArgumentException {
        private static final long serialVersionUID=1L;
        final String key;
        ParameterError(String key,IllegalArgumentException cause){
            super(cause.getMessage(),cause);
            this.key=key;
        }
    }
    private final class State {
        DebugTarget debug;

        private void boundary(ProfileCollector profile, Opcode next, boolean failed) {
            var condition = profile.condition;
            Object binding = condition.trigger() == ExecutionProfile.Trigger.VARIABLE
                    ? lookup(condition.argument()) : null;
            profile.resources.settle(stack, currentFont, failed);
            if (profile.boundary(remaining, allocatedUnits + globalUnits, stack.size(),
                    graphics, next, binding, !failed && debug.count >= debug.resumeFrom))
                debug.hit = true;
        }

        void before(Object item,int offset){
            debug.instruction=item;
            debug.offset=offset;
            debug.hit=offset>=0 && debug.count>=debug.resumeFrom && debug.breakpoints.contains(offset);
            // Read-only lookup distinguishes bound operators from user procedures.
            Opcode op = null;
            var profile = debug.profile;
            if (profile != null || debug.recorder != null) {
                Object resolved = item instanceof Command command ? lookup(command.text()) : item;
                if (resolved instanceof Opcode opcode) op = opcode;
            }
            if (profile != null) boundary(profile, op, false);
            if(debug.count>=debug.target || debug.hit)
                throw new DebugPause(frame(false,null));
            String name=op!=null?op.text:
                    item instanceof Command command?shortText(command.text()):"exec";
            if (profile != null) {
                profile.start(offset, op, name);
                profile.resources.observe(op, offset, stack, currentFont, graphics);
            }
            if(debug.recorder!=null){
                debug.recorder.before(name,offset,debug.count);
            }
            debug.count++;
        }

        DebugFrame frame(boolean done,String failure){
            var profile = debug.profile;
            if (profile != null) {
                // Capture here, before a pause unwinds a nested graphics scope.
                if (done || failure != null) boundary(profile, null, failure != null);
                profile.snapshot(allocatedUnits, globalUnits, hardVm, maxLocalVm, maxGlobalVm,
                        glyphBudget.bytes, cacheMax, userPathBytes, userPathMax, graphics);
            }
            var values=new ArrayList<String>();
            for(int i=0;i<Math.min(16,stack.size());i++)values.add(describe(stack.inspect(i)));
            var scopes=new ArrayList<DebugDictionary>();
            var known=new IdentityHashMap<Dictionary,DebugDictionary>();
            for(var ref:dictionaries){
                var dict=(Dictionary)ExecutionOverride.data(ref);
                var scope=known.get(dict);
                if(scope==null){
                    var entries=new ArrayList<String>();
                    if(noAccessObjects.contains(dict)||executeOnlyObjects.contains(dict)){
                        entries.add("<restricted>");
                    }else{
                        for(var entry:dict.entrySet())
                            entries.add((entry.getKey() instanceof String name?name:describe(keyObject(entry.getKey())))
                                    +" = "+describe(entry.getValue()));
                        Collections.sort(entries);
                    }
                    String name=dict==system?"systemdict":dict==global?"globaldict":dict==user?"userdict":"dict";
                    scope=new DebugDictionary(name,entries);
                    known.put(dict,scope);
                }
                scopes.add(scope);
            }
            return new DebugFrame(graphics.debugPage(),debug.count,done?-1:debug.offset,
                    done?"":describe(debug.instruction),stack.size(),values,
                    dictionaries.size(),scopes.getLast().entries(),debug.calls.size(),remaining,
                    graphics.matrix(),graphics.width(),graphics.color(),failure,debug.calls,scopes,debug.hit);
        }

        private String shortText(String s){
            return s.length()>64?s.substring(0,64)+"…":s;
        }

        private String describe(Object value){
            value=ExecutionOverride.data(value);
            if(noAccessObjects.contains(value)||executeOnlyObjects.contains(value))return "<restricted>";
            return switch(value){
                case null -> "?";
                case Command cmd -> shortText(cmd.text());
                case Opcode op -> op.text;
                case Name name -> "/"+shortText(name.text());
                case LiteralString str -> "("+shortText(str.text())+")";
                case PsString str -> "("+str.prefix(Math.min(64,str.length()))+(str.length()>64?"…":"")+")";
                case Double n -> PsNumbers.integerRange(n)?Integer.toString(n.intValue()):n.toString();
                case PsNumbers.WholeReal n -> Double.toString(n.value());
                case Boolean b -> b.toString();
                case Procedure proc -> "{"+proc.body.size()+" instructions}";
                case List<?> array -> "["+array.size()+" items]";
                case Dictionary dict -> "<<"+dict.size()+" entries>>";
                case Mark ignored -> "mark";
                case NullValue ignored -> "null";
                default -> "<object>";
            };
        }

        Lexer.Cursor input;
        Lexer.Cursor encryptedInput;
        final List<DecodeFilter> filters=new ArrayList<>();
        final List<EncodeFilter> encoders=new ArrayList<>();
        final Map<DecodeFilter,Lexer.Cursor> filterCursors=new IdentityHashMap<>();
        final List<VirtualFile> virtualFiles=new ArrayList<>();
        VirtualFile standardOutput;
        final Set<PsString> executableStrings=Collections.newSetFromMap(new IdentityHashMap<>());
        PsString stringAccess(PsString original,boolean executable){
            if(executableStrings.contains(original)==executable)return original;
            var view=viewOf(original,original.alias());
            if(executable)executableStrings.add(view);return view;
        }
        // Scanner errors belong to the executable input. Commands completed
        // before the malformed token must survive recovery by stopped.
        private void runSource(Lexer.Cursor cursor,int depth){
            try{executeCursor(this,cursor,depth);}
            catch(IllegalArgumentException ex){
                String name;
                if(ex instanceof PsNumbers.LiteralOverflow)name="limitcheck";
                else if(ex.getMessage()!=null&&ex.getMessage().startsWith("syntaxerror"))name="syntaxerror";
                else throw ex;
                if(stoppedDepth==0&&!errorHandlers.custom(name))throw ex;
                // Do not leak data from execute-only strings or files.
                languageError(name,name,depth,null);
            }
        }
        void runString(PsString source,int depth){
            if(depth>=maxExecStack)throw error("limitcheck: executable string");
            if(noAccessObjects.contains(source))throw error("invalidaccess");
            if(source.length()>remaining)throw error("execution limit");
            remaining-=source.length();
            var previous=input;
            Object enclosing=currentFile();
            var cursor=new Lexer.Cursor(source.toString(),limit,maxSourceChars);
            fileOwners.put(cursor,enclosing);
            input=cursor;
            if(languageLevel==LanguageLevel.LEVEL_1)input.literalsFrom(source);
            try{runSource(cursor,depth+1);}
            finally{fileOwners.remove(cursor);resumeInput(previous);}
        }
        final Dictionary binaryNames=new Dictionary();
        String userBinaryName(int index){
            Object name=binaryNames.get(Integer.toString(index));
            if(!(name instanceof Name n))throw error("undefined: binary user name");
            return n.text();
        }
        int objectFormat=languageLevel==LanguageLevel.LEVEL_1?0:2;
        Object binaryValue(String bytes){
            if(objectFormat==0)throw BinaryTokens.syntax();
            int type=bytes.charAt(0);
            return switch(type){
                case 128,129,130,131 -> decodeSequence(bytes);
                case 132,133 -> (double)BinaryTokens.intAt(bytes,1,4,type==133);
                case 134,135 -> (double)(short)BinaryTokens.intAt(bytes,1,2,type==135);
                case 136 -> (double)(byte)bytes.charAt(1);
                case 137 -> BinaryTokens.number(bytes,2,bytes.charAt(1),false);
                case 138,139,140 -> finite(Float.intBitsToFloat(BinaryTokens.intAt(bytes,1,4,type==139||type==140)));
                case 141 -> {int b=bytes.charAt(1);if(b>1)throw BinaryTokens.syntax();yield b!=0;}
                case 142,143,144 -> materializeObject(new LiteralString(bytes.substring(type==142?2:3)),0);
                case 145,146,147,148 -> {String name=type<147?BinaryTokens.name(bytes.charAt(1)):userBinaryName(bytes.charAt(1));yield type==145||type==147?new Name(name):Command.of(name);}
                case 149 -> {
                    int rep=bytes.charAt(1),width=BinaryTokens.width(rep,true),n=BinaryTokens.intAt(bytes,2,2,(rep&128)!=0);
                    if(n>limit||n>remaining)throw error("limitcheck: binary number array");
                    var a=new Object[n];for(int j=0;j<n;j++){tick();a[j]=BinaryTokens.number(bytes,4+j*width,rep,true);}yield allocated(new PsArray(a));
                }
                default -> throw BinaryTokens.syntax();
            };
        }
        Procedure decodeSequence(String bytes){
            return new BinaryObjectReader(bytes,limit,remaining,new BinaryObjectReader.Runtime(){
                @Override public void tick(){State.this.tick();}
                @Override public int remaining(){return State.this.remaining;}
                @Override public String userBinaryName(int index){return State.this.userBinaryName(index);}
                @Override public Object lookup(String key){return State.this.lookup(key);}
                @Override public PsString stringAccess(PsString value,boolean exec){return State.this.stringAccess(value,exec);}
                @Override public PsString view(PsString value,int start,int n){return stringView(value,start,n);}
                @Override public <T> T allocate(T value){return allocated(value);}
                @Override public void complete(Procedure p,List<Object> body){
                    p.replaceBody(body);allocated(p);runtimeProcedures.put(p,p);
                }
            }).decode();
        }
        void runBinary(BinaryLiteral literal,int depth){
            Object value=binaryValue(literal.bytes());
            if(literal.execute()&&(value instanceof Procedure||value instanceof Command))executeValue(value,depth);
            else push(value);
        }
        void outputObject(OutputFile file,Object value,int tag){
            byte[] bytes=BinaryObjectWriter.encode(value,tag,objectFormat,maxSourceChars,this::tick,this::readable,executableStrings);for(byte b:bytes){tick();file.write(b&255);}
        }
        final long started=System.nanoTime();
        final Set<Lexer.Cursor> runInputs=Collections.newSetFromMap(new IdentityHashMap<>());
        void closeFilters(){
            for(var encoder:encoders)encoder.abort();
            for(var filter:filters)filter.close();
            for(var file:virtualFiles)file.abort();
        }
        private void chargeSnapshot(int bytes){
            if(bytes>remaining)throw error("limitcheck: virtual file snapshot");
            remaining-=bytes;
        }
        private void fileSlot(){
            if(virtualFiles.size()>=128)virtualFiles.removeIf(f->!f.isOpen());
            if(virtualFiles.size()>=128)throw error("limitcheck: open files");
        }
        private static boolean unnamedDevice(String name){
            if(!name.startsWith("%"))return false;
            int separator=name.indexOf('%',1);
            return separator<0||separator==name.length()-1;
        }
        private VirtualFile jobFile(String name,String mode){
            if(unnamedDevice(name)&&name.length()>1&&name.endsWith("%"))name=name.substring(0,name.length()-1);
            switch(name){
                case "%stdin","%lineedit","%statementedit" -> {
                    if(!mode.equals("r"))throw error("invalidfileaccess");
                }
                case "%stdout","%stderr" -> {
                    if(!mode.equals("w"))throw error("invalidfileaccess");
                    if(name.equals("%stdout"))return stdout();
                }
                default -> { /* named files use the host policy */ }
            }
            return openFile(name,mode);
        }
        VirtualFile openFile(String name,String mode){
            if(fileSystem==null||!ramMounted&&!name.startsWith("%"))throw error("invalidfileaccess");
            fileSlot();
            var file=new VirtualFile(fileSystem,name,mode,limit,maxSourceChars,
                    languageLevel!=LanguageLevel.COMPATIBILITY,this::chargeSnapshot);
            virtualFiles.add(file);
            if(globalAllocation)globalObjects.add(file);else if(undoLog.active())lifetime.allocated(file);
            return file;
        }
        boolean echo,executiveActive;
        void executive(int depth){
            if(executiveActive)throw error("invalidaccess: recursive executive");
            var file=openFile("%stdin","r");
            var previous=input;
            executiveActive=true;
            try{
                var cursor=new Lexer.Cursor(()->{
                    int b=file.read();
                    if(b>=0&&echo){tick();stdout().write(b);}
                    return b;
                },limit,maxSourceChars);
                input=cursor;
                executeValue(lookup("prompt"),depth+1);
                executeCursor(this,cursor,depth+1);
            }finally{resumeInput(previous);executiveActive=false;file.close();}
        }
        void finishIo(){if(standardOutput!=null)standardOutput.close();}
        VirtualFile stdout(){
            if(standardOutput==null||!standardOutput.isOpen())standardOutput=openFile("%stdout","a");
            return standardOutput;
        }
        int peekFile(Object value){
            Object file=FileView.forReading(value);
            if(file instanceof EncodeFilter)throw error("invalidaccess");
            if(file instanceof VirtualFile v)return v.peek();
            if(file instanceof DecodeFilter f){var cursor=filterCursors.get(f);return cursor==null?f.peekByte():cursor.peekByte();}
            if(file instanceof Lexer.Cursor c)return closedInputs.contains(c)?-1:c.peekByte();
            throw error("typecheck");
        }
        int availableFile(Object value){
            Object file=FileView.forReading(value);
            if(file instanceof EncodeFilter)throw error("invalidaccess");
            if(file instanceof VirtualFile v)return v.available();
            if(file instanceof DecodeFilter)return -1;
            if(file instanceof Lexer.Cursor c)return closedInputs.contains(c)?-1:c.bytesAvailable();
            throw error("typecheck");
        }
        // A restore reverts references but does not restore bytes in surviving strings.
        void writeText(PsString target,int start,String text){
            if(start<0||start>target.length()-text.length())throw error("rangecheck");
            clearNativeFonts();
            for(int i=0;i<text.length();i++){tick();target.set(start+i,text.charAt(i)&255);}
        }
        private void copyString(PsString source,PsString target,int index){
            if(index<0||index>target.length()-source.length())throw error("rangecheck");
            clearNativeFonts();
            if(source.length()>remaining)throw error("execution limit");
            remaining-=source.length();
            source.copyTo(0,(byte[])target.storageIdentity(),target.storageOffset()+index,source.length());
        }
        PsString prefix(PsString s,int n){return stringView(s,0,n);}
        PsString stringView(PsString s,int start,int n){
            var result=s.view(start,n);
            if(result==s)return s;
            if(globalObject(s))globalObjects.add(result);else if(undoLog.active())lifetime.view(result,s);
            if(executableStrings.contains(s))executableStrings.add(result);
            if(!isWritable(s))readOnlyObjects.add(result);
            return result;
        }
        Object stringPart(Object value,int start,int length){
            if(value instanceof PsString str)return stringView(str,start,length);
            if(value instanceof String str)return str.substring(start,start+length);
            throw error("typecheck");
        }
        private int readableStringSize(Object value){
            int length;
            if(value instanceof PsString bytes)length=bytes.length();
            else if(value instanceof String text)length=text.length();
            else throw error("typecheck");
            readable(value);
            return length;
        }
        private static int byteAt(Object value,int index){
            return value instanceof PsString bytes?bytes.get(index):((String)value).charAt(index);
        }
        // PLRM §8.2. Search the actual byte intervals. An anchored miss
        // may only need the first byte even for a very long string.
        private int searchString(Object text,int length,Object pattern,int count,boolean anchor){
            if(count==0)return 0;
            if(count>length)return -1;
            if(anchor){
                for(int i=0;i<count;i++){
                    tick();
                    if(byteAt(text,i)!=byteAt(pattern,i))return -1;
                }
                return 0;
            }
            // The prefix table and at least one comparison cost count ticks.
            if(count>remaining)throw error("execution limit");
            int[] prefix=new int[count];
            for(int i=1,j=0;i<count;i++){
                tick();
                int value=byteAt(pattern,i);
                while(j>0&&value!=byteAt(pattern,j)){tick();j=prefix[j-1];}
                if(value==byteAt(pattern,j))j++;
                prefix[i]=j;
            }
            for(int i=0,j=0;i<length;i++){
                tick();
                int value=byteAt(text,i);
                while(j>0&&value!=byteAt(pattern,j)){tick();j=prefix[j-1];}
                if(value==byteAt(pattern,j))j++;
                if(j==count)return i-j+1;
            }
            return -1;
        }
        void printValue(Object item,boolean literal,int depth){
            item=ExecutionOverride.data(item);
            if(depth>32)throw error("limitcheck: print nesting");tick();readable(item);
            switch(item){
                case PsNumbers.WholeReal r -> printText(Double.toString(r.value()));
                case Double n->{String v=PsNumbers.integral(n)&&n>=Integer.MIN_VALUE&&n<=Integer.MAX_VALUE?Integer.toString(n.intValue()):Double.toString(n);printText(v);}
                case Name name->printText((literal?"/":"")+name.text());
                case Command command->printText(command.text());
                case Opcode op->printText(literal?"--"+op.text+"--":op.text);
                case String str->printString(str,literal);
                case PsString str->printString(str.toString(),literal);
                case Boolean b->printText(b.toString());
                case NullValue ignored->printText("null");
                case Mark ignored->printText("-mark-");
                case Procedure proc->{if(!literal){printText("--nostringval--");break;}printText("{");for(int i=0;i<proc.body.size();i++){if(i>0)printText(" ");printValue(proc.body.get(i),true,depth+1);}printText("}");}
                case List<?> array->{if(!literal){printText("--nostringval--");break;}printText("[");for(int i=0;i<array.size();i++){if(i>0)printText(" ");printValue(array.get(i),true,depth+1);}printText("]");}
                default->printText("--nostringval--");
            }
        }
        void printString(String value,boolean literal){
            if(!literal){printText(value);return;}
            printText("(");for(int i=0;i<value.length();i++){tick();char c=value.charAt(i);if(c=='('||c==')'||c=='\\')printText("\\"+c);else if(c<32||c>126){int v=c&255;printText("\\"+(char)('0'+(v>>6))+(char)('0'+((v>>3)&7))+(char)('0'+(v&7)));}else printText(String.valueOf(c));}printText(")");
        }
        void printText(String text){var file=stdout();for(int i=0;i<text.length();i++){tick();file.write(text.charAt(i)&255);}}
        List<?> userObjects(){
            var value=user.get("UserObjects");if(value==null)return List.of();
            if(!(value instanceof List<?> array))throw error("typecheck");readable(array);return array;
        }
        private void readToken(Lexer.Cursor cursor,ArrayDeque<List<Object>> frames,Lexer.Token token){
            var original=cursor.literalSource(token);
            if(original==null){parseToken(frames,token);return;}
            var view=stringView(original,token.offset()+1,token.text().length());
            executableStrings.remove(view);
            frames.peek().add(view);
        }
        Object tokenObject(Lexer.Cursor cursor,int depth){
            var frames=new ArrayDeque<List<Object>>();frames.push(new ArrayList<>());
            for(Lexer.Token token;(token=cursor.next(objectFormat!=0,languageLevel))!=null;){
                tick();readToken(cursor,frames,token);
                if(frames.size()==1&&!frames.peek().isEmpty()){
                    cursor.consumeTokenSeparator();Object item=frames.peek().getFirst();
                    return materializeObject(item,depth+1);
                }
            }
            if(frames.size()!=1)throw error("syntaxerror");
            return null;
        }
        private final Map<Lexer.Cursor,Object> fileOwners=new IdentityHashMap<>();
        private final Set<Lexer.Cursor> closedInputs=Collections.newSetFromMap(new IdentityHashMap<>());
        private Lexer.Cursor invalidInput;
        boolean isFile(Object file){
            return file instanceof FileView||file instanceof OutputFile||file instanceof DecodeFilter||file instanceof Lexer.Cursor;
        }
        private Object currentFile(){
            if(input!=null)return fileOwners.getOrDefault(input,input);
            if(invalidInput==null){
                invalidInput=new Lexer.Cursor("",limit,maxSourceChars);
                closedInputs.add(invalidInput);
            }
            return invalidInput;
        }
        private void resumeInput(Lexer.Cursor previous){
            input=previous!=null&&closedInputs.contains(previous)?null:previous;
        }
        private Object fileView(Object value,FileView.Access access,boolean executable){
            if(access.ordinal()<FileView.accessOf(value).ordinal())throw error("invalidaccess");
            Object source=FileView.stream(value);
            // PLRM §3.8.2. An output-only stream cannot supply program bytes either.
            if((access==FileView.Access.READ_ONLY||access==FileView.Access.EXECUTE_ONLY)
                    &&!FileView.readable(source))throw error("invalidaccess");
            if(access==FileView.Access.NORMAL&&!executable)return source;
            return lifetime.view(new FileView(source,access,executable),source);
        }
        private void executeFile(FileView reference,int depth){
            if(depth>=maxExecStack)throw error("execution nesting limit");
            Object source=reference.source();
            if(reference.access()==FileView.Access.NONE)throw error("invalidaccess");
            Lexer.Cursor cursor;
            if(source instanceof VirtualFile v){
                if(!v.isOpen())return;
                cursor=v.cursor();
            }else if(source instanceof DecodeFilter f){
                cursor=filterCursors.computeIfAbsent(f,k->new Lexer.Cursor(k::readByte,limit,maxSourceChars));
            }else if(source instanceof Lexer.Cursor c&&closedInputs.contains(c))return;
            else throw error("invalidaccess");
            var previous=input;
            if(previous==cursor||runInputs.contains(cursor))throw error("invalidaccess");
            runInputs.add(cursor);
            fileOwners.put(cursor,fileView(reference,reference.access(),false));
            input=cursor;
            try{
                runSource(cursor,depth+1);
                if(source instanceof VirtualFile v&&cursor.peekByte()<0)v.endOfInput();
            }finally{
                fileOwners.remove(cursor);
                runInputs.remove(cursor);
                closedInputs.remove(cursor);
                resumeInput(previous);
                if(source instanceof DecodeFilter f&&!f.isOpen())filterCursors.remove(f);
            }
        }
        int readFile(Object value){
            Object file=FileView.forReading(value);
            if(file instanceof VirtualFile virtual)return virtual.read();
            if(file instanceof DecodeFilter filter){
                var cursor=filterCursors.isEmpty()?null:filterCursors.get(filter);
                return cursor==null?filter.readByte():cursor.readByte();
            }
            if(file instanceof Lexer.Cursor cursor)return closedInputs.contains(cursor)?-1:cursor.readByte();
            throw error("typecheck");
        }
        private Object filterCallback(Procedure callback){
            if(noAccessObjects.contains(callback))throw error("invalidaccess");
            runProcedure(callback,executionFrames.size()+1);
            Object result=pop();
            if(!(result instanceof PsString||result instanceof String))throw error("typecheck");
            return result;
        }
        // Pull a new readable buffer only when the previous one is exhausted.
        // An empty buffer is permanent EOF, even if another read is attempted.
        private final class ProcedureSource implements java.util.function.IntSupplier {
            private final Procedure callback;
            private java.util.function.IntSupplier bytes;
            private boolean active,ended;
            ProcedureSource(Procedure callback){
                if(noAccessObjects.contains(callback))throw error("invalidaccess");
                this.callback=callback;
            }
            @Override public int getAsInt(){
                if(active)throw error("invalidaccess");
                if(ended)return -1;
                if(bytes!=null){
                    int value=bytes.getAsInt();
                    if(value>=0)return value;
                }
                active=true;
                try{
                    bytes=filterSource(filterCallback(callback));
                    int value=bytes.getAsInt();
                    ended=value<0;
                    return value;
                }finally{active=false;}
            }
        }
        java.util.function.IntSupplier filterSource(Object source){
            if(source instanceof Procedure proc)return new ProcedureSource(proc);
            readable(source);
            if(isFile(source))FileView.forReading(source);
            if(source instanceof DecodeFilter upstream)return ()->{
                var cursor=filterCursors.isEmpty()?null:filterCursors.get(upstream);
                return cursor==null?upstream.readByte():cursor.readByte();
            };
            if(isFile(source))return ()->readFile(source);
            if(source instanceof String||source instanceof PsString){
                int[] offset={0};
                if(source instanceof String str)return ()->offset[0]<str.length()?str.charAt(offset[0]++)&255:-1;
                PsString str=(PsString)source;return ()->offset[0]<str.length()?str.get(offset[0]++):-1;
            }
            throw error("typecheck");
        }
        // PLRM §8.2, filter. Use the VM of the retained operands even if the
        // caller changed allocation mode between creating them and the filter.
        private void trackFilter(Object file,Object endpoint,Object retained){
            if(globalObject(endpoint)&&(retained==null||globalObject(retained)))globalObjects.add(file);
            else if(undoLog.active())lifetime.allocated(file);
        }
        void registerFilter(DecodeFilter filter,Object source,boolean closeSource,Object retained){
            filters.add(filter);
            trackFilter(filter,source,retained);
            if(closeSource){
                source=FileView.stream(source);
                if(source instanceof VirtualFile file){
                    if(!file.isInput())throw error("invalidaccess");
                    filter.closeSourceWithFilter(file::close);
                }else if(source instanceof DecodeFilter upstream){
                    filter.closeSourceWithFilter(()->{filterCursors.remove(upstream);upstream.close();});
                }else if(source instanceof Lexer.Cursor)throw error("invalidaccess: currentfile");
            }
            push(filter);
        }
        private int openFilters(int requested){
            // Image producers often open a fresh filter chain for each scanline.
            // Keep the simultaneous limit while reclaiming exhausted decoders.
            if(filters.size()+encoders.size()+requested>128){
                filters.removeIf(filter->!filter.isOpen());
                encoders.removeIf(filter->!filter.isOpen());
            }
            return filters.size()+encoders.size();
        }
        private FaxCodec.Options faxOptions(Dictionary params,boolean decode){
            if(params==null)params=new Dictionary();
            int width=parameterInt(params.getOrDefault("Columns",1728d),1,65535);
            int maxPixels=Math.min(maxImagePixels,maxImageSamples);
            if(width>maxPixels)throw error("limitcheck: fax width");
            // Uncompressed grants permission to use an optional coding mode.
            bool(params.getOrDefault("Uncompressed",false));
            return new FaxCodec.Options(width,integer(params.getOrDefault("K",0d)),
                    bool(params.getOrDefault("BlackIs1",false)),bool(params.getOrDefault("EndOfLine",false)),
                    bool(params.getOrDefault("EncodedByteAlign",false)),bool(params.getOrDefault("EndOfBlock",true)),
                    decode?parameterInt(params.getOrDefault("Rows",0d),0,Integer.MAX_VALUE):0,
                    decode?parameterInt(params.getOrDefault("DamagedRowsBeforeError",0d),0,Integer.MAX_VALUE):0,
                    maxPixels/width);
        }
        private void chargeFaxRow(int width){
            if(remaining<width)throw error("limitcheck: fax");
            remaining-=width;
        }
        private EncodeFilter.Factory faxEncoder(Dictionary params){
            var options=faxOptions(params,false);
            return output->new FaxCodec.Writer(options,output,this::chargeFaxRow);
        }
        private void faxFilter(Dictionary params,Object source,boolean closeSource){
            if(!(dctDecoder instanceof FaxDecoder fax))throw error("unsupported: fax decoder required");
            if(openFilters(1)>=128)throw error("limitcheck: open filters");
            var options=faxOptions(params,true);
            int width=options.width(),rows=options.rows();
            var input=filterSource(source);
            // Preserve the host strip provider for the established, bounded Group 4 form.
            if(options.k()>=0||rows==0||rows>65535||
                    !(source instanceof DecodeFilter||source instanceof PsString||source instanceof String)||
                    !Set.of("Columns","Rows","K","BlackIs1","CloseSource").containsAll(params.keySet())){
                var bytes=new FaxCodec.Reader(options,()->{tick();return input.getAsInt();},this::chargeFaxRow,maxSourceChars);
                registerFilter(new DecodeFilter(bytes,this::tick,0,""),source,closeSource,null);
                return;
            }
            long pixels=(long)width*rows;
            if(pixels>maxImagePixels||pixels>maxImageSamples||pixels>remaining)throw error("limitcheck: fax");
            remaining-=(int)pixels;
            boolean black=options.blackIsOne();
            // Input starts after the image operator, potentially several tokens later.
            int expected=((width+7)/8)*rows;
            var bytes=new java.util.function.IntSupplier(){
                private java.io.ByteArrayInputStream buffer;
                @Override public int getAsInt(){
                    if(buffer==null){
                        var compressed=new java.io.ByteArrayOutputStream();
                        for(int b;(b=input.getAsInt())>=0;){
                            tick();
                            if(compressed.size()>=maxSourceChars)throw error("limitcheck: fax input");
                            compressed.write(b);
                        }
                        var packed=fax.group4(compressed.toByteArray(),width,rows,black);
                        if(packed.length!=expected)throw error("ioerror: fax length");
                        buffer=new java.io.ByteArrayInputStream(packed);
                    }
                    return buffer.read();
                }
            };
            registerFilter(new DecodeFilter(bytes,this::tick,expected,""),source,closeSource,null);
        }
        private OutputFile outputFile(Object item){
            if(!isFile(item))throw error("typecheck");
            if(!FileView.writable(item)||!(FileView.stream(item) instanceof OutputFile out)||!out.isOpen())
                throw error("invalidaccess");
            return out;
        }
        // PLRM §3.13.1. A procedure supplies the first and all subsequent output
        // buffers. Its final return value must be a string but need not be writable.
        private final class BufferTarget implements OutputFile {
            private final Procedure callback;
            private PsString buffer;
            private int used;
            BufferTarget(Object target){
                if(target instanceof PsString str){
                    writable(str);
                    buffer=str;
                    callback=null;
                }else if(target instanceof Procedure proc){
                    if(noAccessObjects.contains(proc))throw error("invalidaccess");
                    callback=proc;
                }else throw error("typecheck");
            }
            @Override public boolean isOpen(){return true;}
            private void deliver(boolean more){
                push(buffer==null?allocated(new PsString(0)):prefix(buffer,used));
                push(more);
                Object result=filterCallback(callback);
                if(more){
                    if(!(result instanceof PsString next))throw error("invalidaccess");
                    writable(next);
                    if(next.length()==0)throw error("ioerror: empty filter buffer");
                    buffer=next;
                    used=0;
                }
            }
            @Override public void prepareWrite(){if(buffer==null&&!reclaimingFilter)deliver(true);}
            @Override public void write(int value){
                if(callback!=null&&reclaimingFilter)return;
                prepareWrite();
                if(used==buffer.length()){
                    if(callback==null)throw error("ioerror: full filter target");
                    deliver(true);
                }
                writable(buffer);
                clearNativeFonts();
                buffer.set(used++,value);
            }
            @Override public void flush(){if(callback!=null&&used>0)deliver(true);}
            @Override public void close(){if(callback!=null&&!reclaimingFilter)deliver(false);}
        }
        private double[] dctValues(Object sequence,int min,int max,boolean integers){
            readable(sequence);
            int length;
            if(sequence instanceof List<?> list)length=list.size();
            else if(sequence instanceof PsString bytes)length=bytes.length();
            else if(sequence instanceof String text)length=text.length();
            else throw error("typecheck");
            if(length<min||length>max)throw error("rangecheck: DCT table length");
            double[] values=new double[length];
            for(int i=0;i<length;i++){
                tick();
                if(sequence instanceof List<?> list)
                    values[i]=integers?integer(list.get(i)):number(list.get(i));
                else if(sequence instanceof PsString bytes)values[i]=bytes.get(i);
                else values[i]=((String)sequence).charAt(i);
            }
            return values;
        }
        private int[] dctSampling(Dictionary params,String key,int colors){
            int[] factors=new int[colors];
            if(!params.containsKey(key)){
                Arrays.fill(factors,1);
                return factors;
            }
            double[] values=dctValues(params.get(key),colors,colors,true);
            for(int i=0;i<colors;i++){
                if(values[i]<1||values[i]>4)throw error("rangecheck: "+key);
                factors[i]=(int)values[i];
            }
            return factors;
        }
        private int[][] dctQuantization(Dictionary params,int colors){
            double factor=number(params.getOrDefault("QFactor",1d));
            if(factor<0||factor>1_000_000)throw error("rangecheck: QFactor");
            if(!params.containsKey("QuantTables")){
                var table=new int[64];
                Arrays.fill(table,Math.clamp(Math.round(8*factor),1,255));
                return new int[][]{table};
            }
            if(!(params.get("QuantTables") instanceof List<?> tables))throw error("typecheck");
            readable(tables);
            if(tables.size()!=colors)throw error("rangecheck: QuantTables");
            int[][] result=new int[colors][64];
            for(int c=0;c<colors;c++){
                double[] values=dctValues(tables.get(c),64,64,false);
                for(int i=0;i<64;i++)result[c][i]=Math.clamp(Math.round(values[i]*factor),1,255);
            }
            return result;
        }
        private int[][] dctHuffman(Dictionary params,int colors){
            if(!params.containsKey("HuffTables"))return new int[0][];
            if(!(params.get("HuffTables") instanceof List<?> tables))throw error("typecheck");
            readable(tables);
            if(tables.size()<colors*2)throw error("rangecheck: HuffTables");
            int[][] result=new int[2*colors][];
            for(int c=0;c<result.length;c++){
                double[] values=dctValues(tables.get(c),17,272,false);
                result[c]=new int[values.length];
                for(int i=0;i<values.length;i++){
                    if(!PsNumbers.integral(values[i])||values[i]<0||values[i]>255)
                        throw error("rangecheck: HuffTables");
                    result[c][i]=(int)values[i];
                }
            }
            return result;
        }
        private EncodeFilter.Factory dctEncoder(Dictionary params){
            if(params==null)throw error("typecheck: DCTEncode dictionary");
            int width=parameterInt(params.get("Columns"),1,65535);
            int height=parameterInt(params.get("Rows"),1,65535);
            int colors=parameterInt(params.get("Colors"),1,4);
            int transform=parameterInt(params.getOrDefault("ColorTransform",colors==3?1d:0d),0,1);
            long pixels=(long)width*height;
            if(pixels>maxImagePixels||pixels*colors>maxImageSamples)throw error("limitcheck: DCT image");
            int[] h=dctSampling(params,"HSamples",colors),v=dctSampling(params,"VSamples",colors);
            int units=0;
            for(int c=0;c<colors;c++)units+=h[c]*v[c];
            if(units>10)throw error("rangecheck: DCT sampling");
            if(colors==1)h[0]=v[0]=1;
            var quant=dctQuantization(params,colors);
            var codes=dctHuffman(params,colors);
            int band=DctEncoder.bandSize(width,height,v);
            if(band>remaining)throw error("limitcheck: DCT band");
            remaining-=band;
            return output->new DctEncoder(output,this::tick,width,height,transform,h,v,quant,codes);
        }
        private void checkPredictor(int predictor,int bits){
            if(languageLevel==LanguageLevel.LEVEL_2&&predictor>=10)
                throw error("rangecheck: PNG prediction requires Level 3");
            if(languageLevel!=LanguageLevel.COMPATIBILITY&&predictor>1&&bits>8)
                throw error("rangecheck: predictor component size");
        }
        private EncodeFilter.Factory compressionEncoder(String name,Dictionary parameters){
            Dictionary params=parameters==null?new Dictionary():parameters;
            boolean lzw=name.equals("LZWEncode");
            if(lzw&&(integer(params.getOrDefault("UnitLength",8d))!=8||bool(params.getOrDefault("LowBitFirst",false))))
                throw error("rangecheck: LZWEncode requires eight-bit units and high bits first");
            int early=lzw?parameterInt(params.getOrDefault("EarlyChange",1d),0,1):1;
            int effort=lzw?-1:parameterInt(params.getOrDefault("Effort",-1d),-1,9);
            int predictor=integer(params.getOrDefault("Predictor",1d));
            int colors=integer(params.getOrDefault("Colors",1d));
            int bits=parameterInt(params.getOrDefault("BitsPerComponent",8d),1,8);
            int columns=integer(params.getOrDefault("Columns",1d));
            checkPredictor(predictor,bits);
            var options=new DecodeFilter.Options(early,predictor,colors,bits,columns,-1);
            if(predictor!=1){
                long samples=(long)colors*columns;
                if(samples>maxImageSamples||samples*bits>Integer.MAX_VALUE)throw error("limitcheck: predictor row");
                long storage=((samples*bits+7)/8)*(predictor==2?1:2);
                if(storage>remaining)throw error("limitcheck: predictor buffers");
                remaining-=(int)storage;
            }
            return output->CompressionEncoder.create(output,this::tick,lzw,effort,options);
        }
        private void encodingFilter(String name,Object operand){
            if(openFilters(1)>=128)throw error("limitcheck: open filters");
            int recordSize=0;
            if(name.equals("RunLengthEncode")){
                recordSize=parameterInt(operand,0,Integer.MAX_VALUE);
                operand=pop();
            }
            boolean closeTarget=false;
            Dictionary parameters=null;
            if(operand instanceof Dictionary params){
                parameters=params;
                readable(params);
                closeTarget=bool(params.getOrDefault("CloseTarget",false));
                operand=pop();
            }
            OutputFile target;
            if(isFile(operand))target=outputFile(operand);
            else{
                target=new BufferTarget(operand);
                closeTarget=true;
            }
            EncodeFilter.Factory factory=switch(name){
                case "LZWEncode","FlateEncode" -> compressionEncoder(name,parameters);
                case "CCITTFaxEncode" -> faxEncoder(parameters);
                case "DCTEncode" -> dctEncoder(parameters);
                default -> null;
            };
            var filter=new EncodeFilter(name,recordSize,target,closeTarget,this::tick,factory);
            encoders.add(filter);
            trackFilter(filter,operand,name.equals("DCTEncode")?parameters:null);
            push(filter);
        }
        void filter(){
            if(!(pop() instanceof Name name))throw error("typecheck");
            Object source=pop();
            if(!languageLevel.resource("Filter",name.text()))throw error("undefined");
            if(EncodeFilter.supports(name.text())){encodingFilter(name.text(),source);return;}
            boolean closeSource=false;
            if(source instanceof Dictionary parameters){
                readable(parameters);
                closeSource=bool(parameters.getOrDefault("CloseSource",false));
            }
            if(name.text().equals("CCITTFaxDecode")){
                if(source instanceof Dictionary params)faxFilter(params,pop(),closeSource);
                else faxFilter(new Dictionary(),source,false);
                return;
            }
            if(name.text().equals("SubFileDecode")){
                int count;Object markerObject;
                if(source instanceof Dictionary params){
                    readable(params);count=parameterInt(params.getOrDefault("EODCount",0d),0,limit);
                    markerObject=params.get("EODString");source=pop();
                }else{markerObject=source;count=parameterInt(pop(),0,limit);source=pop();}
                String marker=markerObject==null?"":textOperand(markerObject);
                if(marker.length()>Math.min(65535,limit)||openFilters(1)>=128)throw error("limitcheck: SubFileDecode");
                var f=new DecodeFilter(filterSource(source),this::tick,count,marker);registerFilter(f,source,closeSource,markerObject);return;
            }
            if(name.text().equals("ReusableStreamDecode")){
                if(source instanceof Dictionary params){
                    readable(params);
                    for(Object k:params.keySet())if(!k.equals("Filter")&&!k.equals("DecodeParms"))
                        throw error("rangecheck: unsupported reusable stream parameter");
                    source=pop();
                    Object spec=params.get("Filter"),options=params.get("DecodeParms");
                    List<?> chain=spec==null?List.of():spec instanceof List<?> list?list:List.of(spec);
                    readable(chain);
                    List<?> args=options instanceof List<?> list?list:options==null?null:List.of(options);
                    if(args!=null){readable(args);if(args.size()!=chain.size())throw error("rangecheck");}
                    if(chain.size()>128-openFilters(chain.size()))throw error("limitcheck");
                    for(int j=0;j<chain.size();j++){
                        tick();
                        if(!(chain.get(j) instanceof Name stage)||stage.text().equals("ReusableStreamDecode")||EncodeFilter.supports(stage.text()))
                            throw error("rangecheck: invalid reusable filter");
                        Object arg=args==null?null:args.get(j);
                        if(arg instanceof NullValue)arg=null;
                        if(arg!=null&&!(arg instanceof Dictionary))throw error("typecheck");
                        if(stage.text().equals("SubFileDecode")&&arg==null)arg=new Dictionary();
                        if(source instanceof Dictionary)throw error("typecheck");
                        push(source);if(arg!=null)push(arg);push(stage);filter();source=pop();
                    }
                }
                fileSlot();
                var stream=filterSource(source);var buffer=new java.io.ByteArrayOutputStream();
                for(int b;(b=stream.getAsInt())>=0;){tick();if(buffer.size()>=maxSourceChars)throw error("limitcheck: reusable stream");buffer.write(b);}
                var policy=new VirtualFileSystem(Map.of("buffer",buffer.toByteArray()),Set.of(),maxSourceChars);
                var file=new VirtualFile(policy.store(),"buffer","r",limit,maxSourceChars,false,this::chargeSnapshot);
                virtualFiles.add(file);
                trackFilter(file,source,null);
                push(file);return;
            }
            int earlyChange=1,predictor=1,colors=1,bits=8,columns=1,transform=-1,unitLength=8;
            boolean lowBitFirst=false;
            Object retained=null;
            if(source instanceof Dictionary params){
                if(name.text().equals("DCTDecode"))retained=params;
                readable(params);boolean compression=name.text().equals("LZWDecode")||name.text().equals("FlateDecode");
                for(var entry:params.entrySet()){
                    tick();String key=encodedName(entry.getKey());
                    if(key.equals("CloseSource"))continue;
                    if(name.text().equals("LZWDecode")){
                        if(key.equals("UnitLength")){unitLength=integer(entry.getValue());continue;}
                        if(key.equals("LowBitFirst")){lowBitFirst=bool(entry.getValue());continue;}
                    }
                    int value=integer(entry.getValue());
                    switch(key){
                        case "EarlyChange" -> {if(!name.text().equals("LZWDecode"))throw error("unsupported filter parameter: "+key);earlyChange=value;}
                        case "Predictor" -> {if(!compression)throw error("unsupported filter parameter: "+key);predictor=value;}
                        case "Colors" -> {if(!compression)throw error("unsupported filter parameter: "+key);colors=value;}
                        case "BitsPerComponent" -> {if(!compression)throw error("unsupported filter parameter: "+key);bits=value;}
                        case "Columns" -> {if(!compression)throw error("unsupported filter parameter: "+key);columns=value;}
                        case "ColorTransform" -> {if(!name.text().equals("DCTDecode"))throw error("unsupported filter parameter: "+key);transform=value;if(value<0)throw error("rangecheck");}
                        default -> throw error("unsupported filter parameter: "+key);
                    }
                }
                source=pop();
            }
            if(openFilters(1)>=128)throw error("limitcheck");
            checkPredictor(predictor,bits);
            if(languageLevel==LanguageLevel.LEVEL_2&&(unitLength!=8||lowBitFirst))
                throw error("rangecheck: Level 2 LZW packing");
            var options=new DecodeFilter.Options(earlyChange,predictor,colors,bits,columns,transform,unitLength,lowBitFirst);
            var filter=new DecodeFilter(name.text(),filterSource(source),this::tick,options,dctDecoder,maxSourceChars,maxImageSamples,maxImagePixels);
            registerFilter(filter,source,closeSource,retained);
        }
        // PLRM §8.2, exit. A loop outside run or stopped cannot be a
        // destination. Inner loops still consume their own exits.
        private int loopDepth,exitBoundaries;
        private void exitBoundary(Runnable action){
            int outer=loopDepth;
            loopDepth=0;
            exitBoundaries++;
            try{action.run();}
            finally{exitBoundaries--;loopDepth=outer;}
        }
        void looping(Runnable action) {
            loopDepth++;
            try {action.run();} catch(LoopExit ignored) { /* nearest loop */ }
            finally {loopDepth--;}
        }
        final OperandStack stack = new OperandStack(limit);
        // Stack snapshots retain the reference passed to begin.
        private final ArrayList<Object> dictionaries=new ArrayList<>();
        private Dictionary dictionaryAt(int index){return (Dictionary)ExecutionOverride.data(dictionaries.get(index));}
        private Dictionary currentDictionary(){return dictionaryAt(dictionaries.size()-1);}
        private final CommandCache commands=new CommandCache();
        private void enter(Object ref){
            if(!(ExecutionOverride.data(ref) instanceof Dictionary dictionary))throw error("typecheck");
            if(dictionaries.size()>=maxDictStack)throw error("dictstackoverflow");
            readable(dictionary);
            commands.clear();
            dictionary.commands=commands;
            dictionaries.add(ref);
        }
        private void leave(){
            commands.clear();
            dictionaries.removeLast();
        }
        private Object resolve(String name){
            int index=commands.slot(name);
            Object cached=commands.values[index];
            if(cached!=null&&name.equals(commands.names[index]))return cached;
            Object value=lookup(name);
            if(value!=null&&name.length()<=64)commands.remember(index,name,value);
            return value;
        }
        final ArrayList<Procedure> executionFrames=new ArrayList<>(16);
        final Dictionary system=new Dictionary(Opcode.BY_NAME.size()+8),global=new Dictionary(),user=new Dictionary();
        final Dictionary visibleFonts=new Dictionary();
        final FontLayer fonts=new FontLayer(visibleFonts,null);
        final FontLayer globalFonts=new FontLayer(visibleFonts,fonts);
        final Dictionary status=new Dictionary();
        final HandlerDictionary errorHandlers=new HandlerDictionary();
        final Dictionary errorDictionary=new Dictionary(),resources=new Dictionary(),globalResources=new Dictionary();
        private record ParameterDetail(String key,Object value){}
        private ParameterDetail pendingParameter;
        int stoppedDepth;
        boolean packing;
        final PostScriptRandom random=new PostScriptRandom();
        long allocatedUnits,globalUnits;
        final long hardVm=Math.max(4096,64L*limit);
        long maxLocalVm=hardVm,maxGlobalVm=hardVm;
        int maxDictStack=128,maxExecStack=128,vmThreshold=8000000,vmReclaim;
        int cacheMax=Math.min(1000000,limit),cacheLower=Math.min(1000,limit),cacheUpper=Math.min(10000,limit);
        int userPathMax=Math.min(100000,limit),userPathItem=Math.min(10000,limit),userPathBytes;
        record PathCacheKey(List<?> definition,GraphicsModel.Matrix matrix,double flatness){}
        record CachedPath(List<GraphicsModel.Segment> segments,int bytes){}
        final LinkedHashMap<PathCacheKey,CachedPath> userPathCache=new LinkedHashMap<>();
        void clearPathCache(){userPathCache.clear();userPathBytes=0;}
        void trimPathCache(int needed){
            while(!userPathCache.isEmpty()&&(userPathBytes+needed>userPathMax||userPathCache.size()>=256)){
                var entry=userPathCache.entrySet().iterator().next();userPathBytes-=entry.getValue().bytes();userPathCache.remove(entry.getKey());
            }
        }
        PathCacheKey pathCacheKey(Object value){
            List<?> list=value instanceof Procedure p?p.body():value instanceof List<?> a?a:null;
            if(list==null||list.isEmpty())return null;
            List<?> key;
            if(list.size()==2&&list.getFirst() instanceof List<?> nums&&(list.getLast() instanceof String||list.getLast() instanceof PsString)){
                readable(nums);String ops=textOperand(list.getLast());if(8L*nums.size()+2L*ops.length()>userPathItem||ops.isEmpty()||ops.charAt(0)!=11)return null;
                var copy=new ArrayList<Double>();for(Object n:nums){tick();if(!PsNumbers.numeric(n))return null;copy.add(number(n));}key=List.of(List.copyOf(copy),ops);
            }else{
                if(list.getFirst()!=Opcode.UCACHE&&!(list.getFirst() instanceof Command cmd&&cmd.opcode()==Opcode.UCACHE)&&!(list.getFirst() instanceof Name n&&n.text().equals("ucache")))return null;
                if(32L*list.size()>userPathItem)return null;var copy=new ArrayList<Object>();for(Object item:list){tick();if(PsNumbers.numeric(item)||item instanceof Opcode||item instanceof Name||item instanceof Command)copy.add(item);else return null;}key=List.copyOf(copy);
            }
            return new PathCacheKey(key,graphics.matrix(),graphics.flatness());
        }
        String jobName="";
        boolean ramMounted=true;
        Dictionary userParams(){
            var d=new Dictionary();d.put("MaxOpStack",(double)stack.limit());d.put("MaxDictStack",(double)maxDictStack);d.put("MaxExecStack",(double)maxExecStack);
            d.put("MaxLocalVM",(double)maxLocalVm);d.put("MaxGlobalVM",(double)maxGlobalVm);d.put("VMThreshold",(double)vmThreshold);d.put("VMReclaim",(double)vmReclaim);d.put("JobName",jobName);d.put("MaxUPathItem",(double)userPathItem);d.put("MaxPatternItem",0d);return d;
        }
        Dictionary systemParams(){
            var d=new Dictionary();d.put("MaxPatternCache",0d);d.put("MaxFontCache",(double)cacheMax);d.put("CurFontCache",(double)glyphBudget.bytes);d.put("MaxLocalVM",(double)maxLocalVm);d.put("MaxGlobalVM",(double)maxGlobalVm);d.put("LanguageLevel",3.0);d.put("MaxUPathCache",(double)userPathMax);d.put("CurUPathCache",(double)userPathBytes);return d;
        }
        int parameterInt(Object value,int min,int max){int n=integer(value);if(n<min||n>max)throw error("rangecheck");return n;}
        void setUserParameters(Dictionary d){
            readable(d);
            int op=stack.limit(),dict=maxDictStack,exec=maxExecStack,threshold=vmThreshold,reclaim=vmReclaim;
            long local=maxLocalVm,shared=maxGlobalVm;String name=jobName;int pathItem=userPathItem;
            for(var entry:d.entrySet()){
                tick();var value=entry.getValue();
                try{switch(encodedName(entry.getKey())){
                    case "MaxOpStack"->op=parameterInt(value,Math.max(1,stack.size()),limit);
                    case "MaxDictStack"->dict=parameterInt(value,dictionaries.size(),128);
                    case "MaxExecStack"->exec=parameterInt(value,Math.max(1,executionFrames.size()+1),128);
                    case "MaxLocalVM"->{local=integer(value);if(local<allocatedUnits||local>hardVm||local<0)throw error("rangecheck");}
                    case "MaxGlobalVM"->{shared=integer(value);if(shared<globalUnits||shared>hardVm||shared<0)throw error("rangecheck");}
                    case "VMThreshold"->threshold=parameterInt(value,-1,Integer.MAX_VALUE);
                    case "VMReclaim"->reclaim=parameterInt(value,-2,0);
                    case "JobName"->name=textOperand(value);
                    case "MaxPatternItem"->parameterInt(value,0,0);
                    case "MaxUPathItem"->pathItem=parameterInt(value,0,limit);
                    default->throw error("rangecheck: unknown user parameter "+entry.getKey());
                }}catch(IllegalArgumentException ex){throw new ParameterError(encodedName(entry.getKey()),ex);}
            }
            stack.limit(op);maxDictStack=dict;maxExecStack=exec;maxLocalVm=local;maxGlobalVm=shared;vmThreshold=threshold;vmReclaim=reclaim;jobName=name;if(pathItem!=userPathItem){userPathItem=pathItem;clearPathCache();}
        }
        Dictionary deviceParams(String device){
            var d=new Dictionary();
            if(device.equals("%ram%")){d.put("Mounted",ramMounted);d.put("HasNames",true);d.put("Searchable",true);d.put("Writeable",fileSystem!=null);d.put("FileSystem",true);}
            else if(device.equals("%stdin")||device.equals("%stdout")||device.equals("%stderr")){d.put("Mounted",true);d.put("HasNames",false);d.put("Searchable",false);d.put("Writeable",!device.equals("%stdin")&&fileSystem!=null);d.put("FileSystem",false);}
            else throw error("undefinedfilename");
            return d;
        }

        private static final Set<String> CATCHABLE=Set.of("configurationerror","dictfull","typecheck","rangecheck","stackunderflow","stackoverflow","undefined","undefinedresult","invalidaccess","invalidrestore","invalidfont","invalidexit","nocurrentpoint","unmatchedmark","syntaxerror","ioerror","undefinedfilename","invalidfileaccess","undefinedresource","dictstackunderflow","dictstackoverflow");
        // A handler can be obtained from errordict, saved and invoked by a replacement.
        // Keep its identity separate from the revision of the dictionary holding it.
        private static final class HandlerDictionary extends Dictionary {
            private static final long serialVersionUID=1L;
            private boolean dirty=true,defaults;
            @Override public Object put(Object key,Object value){dirty=true;return super.put(key,value);}
            @Override public Object remove(Object key){dirty=true;return super.remove(key);}
            boolean custom(String key) {
                Object value=get(key);
                return value!=null&&(!(value instanceof Procedure p)||!key.equals(p.standardHandler));
            }
            boolean usesDefaults(){
                if(dirty){
                    defaults=true;
                    for(Object item:keySet()){
                        if(item instanceof String key&&!"handleerror".equals(key)&&custom(key)){defaults=false;break;}
                    }
                    dirty=false;
                }
                return defaults;
            }
        }
        private void installErrors(){
            // PLRM §8.1. Reserved errors also have entries. Installation does
            // not make job limits, timeouts, or VM failures recoverable.
            var names=new HashSet<>(CATCHABLE);
            names.addAll(List.of("configurationerror","dictfull","execstackoverflow","handleerror",
                    "interrupt","limitcheck","timeout","unregistered","VMerror"));
            for(String name:names){
                var handler=new Procedure(List.of(),name);
                executeOnlyObjects.add(handler);
                errorHandlers.put(name,handler);
            }
            errorDictionary.put("newerror",false);
            if(languageLevel!=LanguageLevel.LEVEL_1){
                errorDictionary.put("recordstacks",true);
                errorDictionary.put("binary",false);
                errorDictionary.put("errorinfo",NullValue.INSTANCE);
            }
            system.put("$error",errorDictionary);
            system.put("errordict",errorHandlers);
        }
        void protectedOperator(Opcode op,int depth){
            if(stoppedDepth==0&&errorHandlers.usesDefaults()){operatorBody(op,depth);return;}
            for(int j=0;j<stack.size();j++)tick();
            var before=stack.snapshot();
            try{operatorBody(op,depth);}
            catch(IllegalArgumentException ex){
                String message=ex.getMessage();if(message==null)throw ex;
                String name=message.split("[: ]",2)[0];
                if(!(ex instanceof PsNumbers.LiteralOverflow||ex instanceof BitmapFontCache.Full||ex instanceof GraphicsState.PathLimit||ex instanceof GraphicsState.SaveLimit)&&!CATCHABLE.contains(name))throw ex;
                if(stoppedDepth==0&&!errorHandlers.custom(name))throw ex;
                if(name.equals("stackoverflow")){
                    stackOverflow(before,op,depth);
                    return;
                }
                stack.clear();for(Object value:before)push(value);
                if(name.equals("dictstackoverflow")){
                    // PLRM §8.2, dictstackoverflow. The handler runs in the base environment.
                    boolean wasGlobal=globalAllocation;
                    allocationMode(false);
                    try{
                        var snapshot=allocated(new PsArray(dictionaries.toArray()));
                        clearDictionaryStack();
                        if(stack.size()>=stack.limit()){
                            stackOverflow(before,op,depth);
                            return;
                        }
                        push(snapshot);
                    }finally{allocationMode(wasGlobal);}
                }
                ParameterDetail detail=null;
                if(ex instanceof ParameterError fault&&!before.isEmpty()&&before.getLast() instanceof Dictionary params)
                    detail=new ParameterDetail(fault.key,params.getOrDefault(fault.key,NullValue.INSTANCE));
                languageError(name,op,depth,detail);
            }
        }
        // PLRM §8.2, stackoverflow. Only the job-selected operand limit is recoverable.
        private void stackOverflow(List<Object> before,Object command,int depth){
            if(stack.limit()==limit||stack.limit()<2)throw error("stackoverflow");
            boolean wasGlobal=globalAllocation;
            allocationMode(false);
            try{
                var saved=allocated(new PsArray(before.toArray()));
                stack.clear();
                push(saved);
            }finally{allocationMode(wasGlobal);}
            languageError("stackoverflow",command,depth,null);
        }
        private void literalOverflow(Object item,int depth){
            if(stoppedDepth==0&&!errorHandlers.custom("stackoverflow"))throw error("stackoverflow");
            for(int i=0;i<stack.size();i++)tick();
            stackOverflow(stack.snapshot(),item,depth);
        }
        void languageError(String name,Object command,int depth,ParameterDetail parameter){
            if (debug != null && debug.profile != null)
                debug.profile.resources.settle(stack, currentFont, true);
            // Handlers are ordinary procedures. A nested stopped context can
            // recover a second error before delegating the original one.
            if(depth>=maxExecStack)throw error("execution nesting limit");
            var previous=pendingParameter;
            pendingParameter=parameter;
            try{
                if(errorHandlers.custom(name)){
                    push(command);
                    executeValue(errorHandlers.get(name),depth+1);
                }else recordError(name,command);
            }finally{pendingParameter=previous;}
        }
        private void recordError(String name,Object command){
            if(stoppedDepth==0)throw error(name);
            allocationMode(false);
            mutations.put(errorDictionary,"newerror",true);
            mutations.put(errorDictionary,"errorname",new Name(name));
            mutations.put(errorDictionary,"command",command);
            if(languageLevel!=LanguageLevel.LEVEL_1){
                var detail=pendingParameter;
                Object info=detail==null?NullValue.INSTANCE:
                        allocated(new PsArray(new Object[]{keyObject(detail.key),detail.value}));
                mutations.put(errorDictionary,"errorinfo",info);
            }
            if(languageLevel==LanguageLevel.LEVEL_1||Boolean.TRUE.equals(errorDictionary.get("recordstacks"))){
                mutations.put(errorDictionary,"ostack",allocated(new PsArray(stack.snapshot().toArray())));
                mutations.put(errorDictionary,"dstack",allocated(new PsArray(dictionaries.toArray())));
                mutations.put(errorDictionary,"estack",allocated(new PsArray(executionFrames.toArray())));
            }
            throw new StopSignal();
        }
        // PLRM §§3.11.2, 3.14.6. A host may authorize an in-memory stdout.
        // Never serialize the contents of a composite object supplied by the job.
        private void handleError(){
            if(Boolean.TRUE.equals(errorDictionary.get("newerror"))&&fileSystem!=null&&fileSystem.writable("%stdout")){
                Object name=errorDictionary.get("errorname");
                if(!(name instanceof Name))name=new Name("unknownerror");
                Object command=switch(errorDictionary.get("command")){
                    case Opcode op->new Name(op.text);
                    case Command cmd->new Name(cmd.text());
                    case Name n->n;
                    case Double d->d;
                    case Boolean b->b;
                    case null,default->new Name("unknown");
                };
                if(objectFormat!=0&&Boolean.TRUE.equals(errorDictionary.get("binary")))
                    outputObject(stdout(),List.of(new Name("Error"),name,command,false),250);
                else{
                    printText("Error /");
                    printText(valueText(name));
                    printText(" in ");
                    printText(valueText(command));
                    printText("\n");
                }
            }
            mutations.put(errorDictionary,"newerror",false);
            if(languageLevel!=LanguageLevel.LEVEL_1)mutations.put(errorDictionary,"errorinfo",NullValue.INSTANCE);
        }
        private boolean inaccessibleSource(Object value){
            return FileView.accessOf(value)==FileView.Access.NONE
                    ||(value instanceof List<?>||value instanceof Procedure||value instanceof PsString||value instanceof String)
                        &&noAccessObjects.contains(value);
        }
        void executeValue(Object value,int depth){
            if(ExecutionOverride.isExecutableNull(value))return;
            if(value instanceof Opcode||value instanceof Command){
                if(depth>=maxExecStack)throw error("execution nesting limit");
                if(value instanceof Opcode op)operator(op,depth+1);
                else command((Command)value,depth+1);
            }
            else if(value instanceof Procedure p)runProcedure(p,depth+1);
            else if(value instanceof FileView f&&f.executable())executeFile(f,depth);
            else if(value instanceof PsString str&&executableStrings.contains(str))runString(str,depth);
            else push(value);
        }
        Dictionary category(String name,boolean create,boolean globalScope){
            if(name.equals("Font"))return globalScope?globalFonts:fonts;
            var registry=globalScope?globalResources:resources;
            Object old=registry.get(name);
            if(old instanceof Dictionary d)return d;
            if(!create)return null;
            var result=new Dictionary();
            if(globalScope){globalObjects.add(result);registry.put(name,result);}else mutations.put(registry,name,result);
            return result;
        }
        Dictionary resourceCategory(String category,String key){
            var local=globalAllocation?null:category(category,false,false);
            if(local!=null&&local.containsKey(key))return local;
            var shared=category(category,false,true);
            return shared!=null&&shared.containsKey(key)?shared:null;
        }
        String resourceName(Object value){return dictionaryKey(value);}
        boolean matchResource(String pattern,String key){
            // PostScript glob syntax: * and ?, with backslash escaping. Dynamic programming avoids regex backtracking.
            if((long)(pattern.length()+1)*(key.length()+1)>limit)throw error("limitcheck: resource pattern");
            boolean[] previous=new boolean[key.length()+1];previous[0]=true;
            for(int i=0;i<pattern.length();i++){
                char c=pattern.charAt(i);boolean escaped=c=='\\'&&i+1<pattern.length();if(escaped)c=pattern.charAt(++i);
                boolean[] next=new boolean[key.length()+1];
                next[0]=!escaped&&c=='*'&&previous[0];
                for(int j=1;j<=key.length();j++){tick();next[j]=!escaped&&c=='*'?(previous[j]||next[j-1]):previous[j-1]&&(!escaped&&c=='?'||c==key.charAt(j-1));}
                previous=next;
            }
            return previous[key.length()];
        }
        String valueText(Object value){
            if(value instanceof Name n)return n.text();
            if(value instanceof Command c)return c.text();
            if(value instanceof Opcode op)return op.text;
            if(value instanceof String s)return s;
            if(value instanceof PsNumbers.WholeReal r)return Double.toString(r.value());
            if(value instanceof Double d)return PsNumbers.integral(d)&&d>=Integer.MIN_VALUE&&d<=Integer.MAX_VALUE?Integer.toString(d.intValue()):Double.toString(d);
            if(value instanceof Boolean)return value.toString();
            return "--nostringval--";
        }
        Dictionary currentFont,rootFont,initialFont;
        private void finishBuiltInFont(Dictionary font){
            if(languageLevel!=LanguageLevel.COMPATIBILITY){
                font.put("FID",new FontId());
                font.registeredFont=true;
            }
            font.readOnly=true;
        }
        // PLRM §8.2, definefont. A dictionary copy inherits entries but
        // does not inherit the registration of its source.
        private void defineFont(){
            Object value=pop(),key=pop();
            if(!(value instanceof Dictionary font))throw error("typecheck");
            Object name=lookupKey(key);
            boolean explicit=languageLevel!=LanguageLevel.COMPATIBILITY;
            boolean shared=explicit?globalAllocation:globalObject(font);
            if(shared)checkEntry(globalFonts,name,font);
            if(explicit)prepareFont(font);
            else if(!font.containsKey("FontType")||!font.containsKey("FontMatrix"))throw error("invalidfont");
            registerFont(name,font,shared);
            clearNativeFonts();
            makeReadonly(font);
            push(font);
        }
        private void prepareFont(Dictionary font){
            readable(font);
            if(!font.registeredFont)validateFont(font);
            installFontId(font);
            if(Double.valueOf(4).equals(font.get("CIDFontType")))defineBitmapFont(font);
        }
        private void registerFont(Object name,Dictionary font,boolean shared){
            if(shared){
                // PLRM §8.2, defineresource. A new global definition supersedes
                // the local binding. Its removal is itself subject to VM undo.
                if(languageLevel!=LanguageLevel.COMPATIBILITY&&fonts.containsKey(name))
                    mutations.remove(fonts,name);
                globalFonts.put(name,font);
            }else mutations.put(fonts,name,font);
        }
        private static int fontInteger(Object value){
            if(!(value instanceof Double n)||!PsNumbers.integerRange(n))throw error("invalidfont");
            return n.intValue();
        }
        private void fontVector(Object value,int size){
            if(!(value instanceof List<?>||value instanceof Procedure))throw error("invalidfont");
            readable(value);
            var items=arrayItems(value);
            if(items.size()!=size)throw error("invalidfont");
            for(Object item:items)if(!PsNumbers.numeric(item))throw error("invalidfont");
        }
        private void validateFont(Dictionary font){
            int level=languageLevel.number();
            int required=fontInteger(font.getOrDefault("LanguageLevel",1d));
            int mode=fontInteger(font.getOrDefault("WMode",0d));
            if(required<1||required>level||mode<0||mode>1)throw error("invalidfont");
            if(font.containsKey("CIDFontType")){
                registerCidFont(font,level);
                return;
            }
            int type=fontInteger(font.get("FontType"));
            fontVector(font.get("FontMatrix"),6);
            if(!(font.get("Encoding") instanceof List<?> encoding))throw error("invalidfont");
            readable(encoding);
            if(type==0){
                if(level<2)throw error("invalidfont");
                validateComposite(font,encoding);
                return;
            }
            fontVector(font.get("FontBBox"),4);
            switch(type){
                case 3 -> {
                    boolean byCode=font.get("BuildChar") instanceof Procedure;
                    boolean byName=font.get("BuildGlyph") instanceof Procedure;
                    if(!byCode&&(!byName||level==1))throw error("invalidfont");
                    if(font.containsKey("BuildChar")&&!byCode||font.containsKey("BuildGlyph")&&!byName)
                        throw error("invalidfont");
                }
                case 1,2,42 -> {
                    if(type!=1&&level<3||!(font.get("CharStrings") instanceof Dictionary chars))
                        throw error("invalidfont");
                    if(type==42&&!(font.get("sfnts") instanceof List<?>))throw error("invalidfont");
                    if(type==1&&!hostFamilies.containsKey(chars)&&!(font.get("Private") instanceof Dictionary))
                        throw error("invalidfont");
                }
                default -> throw error("invalidfont");
            }
        }
        private void validateComposite(Dictionary font,List<?> encoding){
            int map=fontInteger(font.get("FMapType"));
            if(!(font.get("FDepVector") instanceof List<?> children)||children.isEmpty()||encoding.isEmpty())
                throw error("invalidfont");
            readable(children);
            for(Object item:children){
                tick();
                if(!(item instanceof Dictionary child)||!child.registeredFont&&!child.definedBitmapFont)
                    throw error("invalidfont");
            }
            for(Object item:encoding){
                tick();
                int index=fontInteger(item);
                if(index<0||index>=children.size())throw error("invalidfont");
            }
            switch(map){
                case 2,4,5 -> { /* fixed-width mapping */ }
                case 3 -> fontDefault(font,"EscChar",255);
                case 6 -> {if(!(font.get("SubsVector") instanceof PsString))throw error("invalidfont");}
                case 8 -> {
                    int in=fontByte(font,"ShiftIn",15),out=fontByte(font,"ShiftOut",14);
                    if(in==out)throw error("invalidfont");
                    fontDefault(font,"ShiftIn",in);
                    fontDefault(font,"ShiftOut",out);
                }
                case 9 -> {if(!(font.get("__CMapData") instanceof CMapIndex))throw error("invalidfont");}
                default -> throw error("invalidfont");
            }
        }
        private void fontDefault(Dictionary font,String name,int fallback){
            if(!font.containsKey(name))putDictionary(font,name,(double)fallback);
            else fontByte(font,name,fallback);
        }
        private void registerCidFont(Dictionary font,int level){
            if(level<3)throw error("invalidfont");
            int cid=fontInteger(font.get("CIDFontType"));
            fontVector(font.get("FontBBox"),4);
            if(cid!=0||font.containsKey("FontMatrix"))fontVector(font.get("FontMatrix"),6);
            if(cid!=4&&(!(font.get("CIDFontName") instanceof Name)||!(font.get("CIDSystemInfo") instanceof Dictionary)))
                throw error("invalidfont");
            int type=switch(cid){
                case 0 -> {
                    if(!(font.get("FDArray") instanceof List<?>)||!font.containsKey("GlyphData"))throw error("invalidfont");
                    yield 9;
                }
                case 1 -> {
                    if(!(font.get("BuildGlyph") instanceof Procedure))throw error("invalidfont");
                    yield 10;
                }
                case 2 -> {
                    if(fontInteger(font.get("FontType"))!=42||!(font.get("sfnts") instanceof List<?>)
                            ||!font.containsKey("CIDMap"))throw error("invalidfont");
                    yield 11;
                }
                case 4 -> 32;
                default -> throw error("invalidfont");
            };
            putDictionary(font,"FontType",(double)type);
            if(!font.containsKey("FontMatrix"))putDictionary(font,"FontMatrix",fontArray(1d,0d,0d,1d,0d,0d));
        }
        private void installFontId(Dictionary font){
            if(languageLevel==LanguageLevel.LEVEL_1&&font.containsKey("FID"))throw error("invalidfont");
            if(font.registeredFont)return;
            putDictionary(font,"FID",new FontId());
            if(undoLog.active()&&!globalObject(font))undoLog.record(()->font.registeredFont=false);
            font.registeredFont=true;
        }
        Dictionary activeFont(){
            if(currentFont!=null)return currentFont;
            if(initialFont==null){
                initialFont=new Dictionary();
                initialFont.put("FontType",3d);
                initialFont.put("FontName",systemString(""));
                initialFont.put("PaintType",0d);
                initialFont.put("FontMatrix",List.of(1d,0d,0d,1d,0d,0d));
                initialFont.put("FontBBox",new Procedure(List.of(0d,0d,0d,0d)));
                initialFont.put("Encoding",system.get("StandardEncoding"));
                initialFont.put("BuildChar",new Procedure(List.of(Opcode.POP,Opcode.POP,0d,0d,Opcode.SETCHARWIDTH)));
                for(String key:List.of("FontMatrix","FontBBox","BuildChar"))readOnlyObjects.add(initialFont.get(key));
                finishBuiltInFont(initialFont);
            }
            return initialFont;
        }
        private static final class GlyphMetrics {
            double x,y;
            boolean defined,cacheable;
        }
        GlyphMetrics glyphMetrics;
        // Only cache single stencils declared reusable by setcachedevice. Reapply the
        // caller's color and clip on each hit. Never share entries between jobs.
        record StencilKey(Object code,GraphicsModel.Matrix scale,GraphicsModel.Matrix font){}
        record Stencil(RasterImage mask,double x,double y){}
        final Map<Dictionary,Map<StencilKey,Stencil>> stencils=new IdentityHashMap<>();
        int stencilBytes;
        void clearStencils(){stencils.clear();stencilBytes=0;}
        private void paintSingleGlyph(FontMetricsProvider.Glyph glyph,int depth){
            if(!fontMetrics.individualGlyphs()||graphics.patternSpace()){
                paintTextOutline(glyph.advance(),glyph.path(),depth);
                return;
            }
            var origin=graphics.currentPoint();
            var transform=matrix(currentFont.get("FontMatrix"));
            graphics.paintGlyph(glyph.path(),origin,transform);
            advanceText(origin,transform,glyph.advance());
        }
        private GlyphPath glyphPath;
        private void showGlyphOperand(Object operand,int depth){
            if(currentFont==null)throw error("invalidfont");
            if(!currentFont.containsKey("CIDFontType")||currentFont.cidLeaf){
                if(!(operand instanceof Name name))throw error("typecheck");
                graphics.requireCurrent();
                glyphShow(name,depth);
                return;
            }
            int cid=integer(operand);
            if(cid<0||cid>65535)throw error("rangecheck");
            graphics.requireCurrent();
            var source=currentFont;
            if(integer(source.get("CIDFontType"))==1){
                type3Glyph(procedure(source.get("BuildGlyph")),(double)cid,depth);
                return;
            }
            var parent=new Dictionary();
            parent.put("FontMatrix",List.of(1d,0d,0d,1d,0d,0d));
            parent.put("WMode",source.getOrDefault("WMode",0d));
            var item=cidCharacter(parent,source,missingCid(source,cid)?0:cid,1);
            try{currentFont=item.font();showText(item.text(),depth+1);}
            finally{currentFont=source;}
        }
        void glyphShow(Name name,int depth) {
            if(graphics.collectText())graphics.unknownText();
            if(currentFont==null)throw error("invalidfont");
            auditTextFont();
            var sink=graphics.fontSink();
            if (sink!=null) {
                int missing=HostGlyphs.text(name.text())==null ? 1 : 0;
                inspectFont(sink,1-missing,missing);
            }
            int type=integer(currentFont.get("FontType"));
            if(type==2||type==42){
                paintSingleGlyph(indexedGlyph(name,true),depth);return;
            }
            if(number(currentFont.get("FontType"))==1){
                var glyph=type1NamedGlyph(name,true);
                paintTextOutline(glyph.advance(),glyph.path(),depth);return;
            }
            if(number(currentFont.get("FontType"))!=3) throw error("invalidfont");
            if(glyphMetrics!=null) throw error("limitcheck");
            if(currentFont.get("BuildGlyph") instanceof Procedure builder)type3Glyph(builder,name,depth);
            else{
                var encoding=fontEncoding();
                readable(encoding);
                int code=GlyphPath.lookup(encoding,name,this::tick);
                type3Glyph(procedure(currentFont.get("BuildChar")),(double)code,depth);
            }
        }
        private FontMetricsProvider.Glyph type1NamedGlyph(Name name,boolean outlines){
            var program=nativeFont();
            if(program==null){
                String font=type1Name(1),text=HostGlyphs.text(name.text());
                if(text==null)throw error("undefined: glyph");
                return withMetrics(name,fontMetrics.advance(font,text),outlines?fontMetrics.outline(font,text):List.of());
            }
            var raw=program.glyph(name.text());
            return withMetrics(name,raw.advance(),outlines?raw.path():List.of());
        }
        void type3Glyph(Procedure builder,Object argument,int depth){
            if(glyphMetrics!=null)throw error("limitcheck");
            var origin=graphics.currentPoint();
            var fontMatrix=matrix(currentFont.get("FontMatrix"));
            var ctm=graphics.matrix();
            var key=new StencilKey(argument,new GraphicsModel.Matrix(ctm.a(),ctm.b(),ctm.c(),ctm.d(),0,0),fontMatrix);
            var position=ctm.apply(origin.x(),origin.y());
            var entries=stencils.get(currentFont);
            var cached=entries==null||glyphPath!=null?null:entries.get(key);
            if(cached!=null&&!graphics.patternSpace()&&graphics.colors().transfer.isIdentity()){
                var mask=cached.mask();
                for(int i=0;i<mask.height();i++)tick();
                graphics.image(new RasterImage(mask,position));
                advanceText(origin,fontMatrix,new GraphicsModel.Point(cached.x(),cached.y()));
                return;
            }
            int before=graphics.drawingCount();
            var metrics=new GlyphMetrics();
            var previousFont=currentFont;var previousRoot=rootFont;
            graphics.save();
            glyphMetrics=metrics;
            try {
                // PLRM §8.2, setstrokeadjust. Type 3 builders start with adjustment off.
                graphics.strokeAdjust(false);
                graphics.concat(new GraphicsModel.Matrix(1,0,0,1,origin.x(),origin.y()));
                graphics.concat(fontMatrix);
                graphics.clear();
                push(currentFont);push(argument);
                runProcedure(builder,depth+1);
                if(!metrics.defined) throw error("invalidfont");
            } finally {
                glyphMetrics=null;currentFont=previousFont;rootFont=previousRoot;graphics.restore();
            }
            RasterImage image;
            if(metrics.cacheable&&cached==null&&(image=graphics.markGlyphStencil(before,position))!=null){
                long size=192L+(long)image.width()*image.height();
                if(size<=cacheUpper&&size<=Math.min(1_000_000,cacheMax-bitmapCache.bytes())-stencilBytes){
                    stencils.computeIfAbsent(currentFont,k->new HashMap<>()).put(key,new Stencil(image,metrics.x,metrics.y));
                    stencilBytes+=(int)size;
                }
            }
            advanceText(origin,fontMatrix,new GraphicsModel.Point(metrics.x,metrics.y));
        }
        void glyphWidth(double x,double y) {
            if(glyphMetrics==null||glyphMetrics.defined) throw error("undefined");
            glyphMetrics.x=x;glyphMetrics.y=y;glyphMetrics.defined=true;
        }
        private record FontSelection(Dictionary current,Dictionary root){}
        private FontSelection selection(){return new FontSelection(currentFont,rootFont);}
        private void restoreSelection(FontSelection saved){currentFont=saved.current();rootFont=saved.root();}
        final ArrayList<FontSelection> savedFonts=new ArrayList<>();
        Dictionary font(Object value) {
            if(!(value instanceof Dictionary d)||!d.containsKey("FontType")||!d.containsKey("FontMatrix")) throw error("invalidfont");
            return d;
        }
        private static final Set<String> STANDARD_FONTS=Set.of(
            "Courier","Courier-Bold","Courier-Oblique","Courier-BoldOblique",
            "Helvetica","Helvetica-Bold","Helvetica-Oblique","Helvetica-BoldOblique",
            "Helvetica-Narrow","Helvetica-Narrow-Bold","Helvetica-Narrow-Oblique","Helvetica-Narrow-BoldOblique",
            "Times-Roman","Times-Bold","Times-Italic","Times-BoldItalic",
            "AvantGarde-Book","AvantGarde-BookOblique","AvantGarde-Demi","AvantGarde-DemiOblique",
            "Bookman-Light","Bookman-LightItalic","Bookman-Demi","Bookman-DemiItalic",
            "NewCenturySchlbk-Roman","NewCenturySchlbk-Bold","NewCenturySchlbk-Italic","NewCenturySchlbk-BoldItalic",
            "Palatino-Roman","Palatino-Bold","Palatino-Italic","Palatino-BoldItalic",
            "Symbol","ZapfDingbats","ZapfChancery-MediumItalic");
        private final Map<Dictionary,String> hostFamilies=new IdentityHashMap<>();
        private final Map<String,Dictionary> hostSets=new HashMap<>();
        Dictionary standardFont(String name) {
            var result=allocated(new Dictionary());
            result.put("FontName",new Name(name));
            Object encoding=system.get("StandardEncoding");
            if(name.equals("Symbol")){
                encoding=HostGlyphs.symbol();
                readOnlyObjects.add(encoding);
            }
            result.put("Encoding",encoding);
            var hostCharacters=hostSets.computeIfAbsent(name,family->{
                var glyphs=new Dictionary();
                for(String glyph:HostGlyphs.names())glyphs.put(glyph,NullValue.INSTANCE);
                glyphs.readOnly=true;
                hostFamilies.put(glyphs,family);
                return glyphs;
            });
            result.put("CharStrings",hostCharacters);
            var bbox=allocated(new Procedure(HostGlyphs.bounds(name)));
            readOnlyObjects.add(bbox);
            result.put("FontBBox",bbox);
            result.put("FontType",1.0);
            var matrix=allocated(new PsArray(new Object[]{0.001,0.0,0.0,0.001,0.0,0.0}));
            readOnlyObjects.add(matrix);
            result.put("FontMatrix",matrix);
            finishBuiltInFont(result);
            registerFont(name,result,globalObject(result));
            return result;
        }
        // Aliases and their standard fonts share the same dictionary. Remember
        // only the last lookup per substitute face, and freeze its provenance
        // in each derived font. This preserves findfont identity and VM costs.
        private record Request(Dictionary font,String label) {}
        private Map<String,Request> substitutions;
        private String substitution(Dictionary source) {
            if (source.fontSubstitution != null) return source.fontSubstitution;
            if (substitutions == null || !(source.get("FontName") instanceof Name face)) return null;
            Request request = substitutions.get(face.text());
            return request != null && request.font() == source ? request.label() : null;
        }
        // A mapping gap means no reliable Unicode label, even when a glyph paints.
        private void inspectFont(AnalysisSink sink,int mapped,int missing) {
            if (noAccessObjects.contains(currentFont) || executeOnlyObjects.contains(currentFont)) return;
            String name=currentFont.get("FontName") instanceof Name face ? face.text() : "(unnamed)";
            String label=substitution(currentFont);
            sink.font(label==null ? name : label,label!=null,mapped,missing);
        }
        private void displayedText(int type,String text) {
            boolean collect=graphics.collectText();
            var sink=graphics.fontSink();
            if (!collect && sink==null) return;
            int missing=0;
            if ((type==1 || type==2 || type==42) && !currentFont.containsKey("__CIDGlyph")
                    && currentFont.get("Encoding") instanceof List<?> codes) {
                var mapped=new StringBuilder();
                for (int i=0;i<text.length();i++) {
                    int code=text.charAt(i);
                    String value=code<codes.size() && codes.get(code) instanceof Name key
                            ? HostGlyphs.text(key.text()) : null;
                    if (value==null) {
                        if (collect) graphics.unknownText();
                        if (sink==null) return;
                        missing++;
                        collect=false;
                    } else if (collect) mapped.append(value);
                }
                if (collect) graphics.textRun(mapped.toString());
            } else {
                if (collect) graphics.unknownText();
                missing=text.length();
            }
            if (sink!=null && !text.isEmpty()) inspectFont(sink,text.length()-missing,missing);
        }

        private void auditTextFont() {
            if (!graphics.auditing() || noAccessObjects.contains(currentFont)
                    || executeOnlyObjects.contains(currentFont)) return;
            if (currentFont.get("FontName") instanceof Name face) graphics.resource("font",face.text());
            if (currentFont.get("FontType") instanceof Number kind && kind.intValue()==1
                    && currentFont.get("FontMatrix") instanceof List<?> values && values.size()==6
                    && values.get(2) instanceof Number x && values.get(3) instanceof Number y) {
                var m=graphics.matrix();
                graphics.resource("font-size-pt",Double.toString(1000*Math.hypot(
                        m.a()*x.doubleValue()+m.c()*y.doubleValue(),m.b()*x.doubleValue()+m.d()*y.doubleValue())));
            }
            String label = substitution(currentFont);
            if (label != null) graphics.resource("substitution",label);
        }
        Dictionary findFont(Object key) {
            Object id=lookupKey(key);
            Object value=globalAllocation?globalFonts.get(id):fonts.getOrDefault(id,globalFonts.get(id));
            if(!(id instanceof String name))return font(value);
            if (substitutions != null) substitutions.remove(name);
            if(value==null&&name.endsWith("-ISOLatin1")){
                String family=name.substring(0,name.length()-"-ISOLatin1".length());
                if(STANDARD_FONTS.contains(family)){
                    var copy=allocated(new Dictionary());
                    copy.putAll(findFont(new Name(family)));
                    copy.put("FontName",new Name(name));
                    copy.put("Encoding",system.get("ISOLatin1Encoding"));
                    finishBuiltInFont(copy);
                    registerFont(name,copy,globalObject(copy));
                    return copy;
                }
            }
            if(value==null){
                String substitute=switch(name){
                    case "Times","GaramondNo8-Reg" -> "Times-Roman";
                    case "CourierNewBold-Bold","LetterGothic-Bol" -> "Courier-Bold";
                    case "Fixed" -> "Courier";
                    case "dialog" -> "Helvetica";
                    case "Century" -> "NewCenturySchlbk-Roman";
                    default -> null;
                };
                if(substitute!=null) {
                    var resolved = findFont(new Name(substitute));
                    if (graphics.auditing()) {
                        if (substitutions == null) substitutions = new HashMap<>();
                        substitutions.put(substitute, new Request(resolved, name+" -> "+substitute));
                    }
                    return resolved;
                }
            }
            if(value==null&&STANDARD_FONTS.contains(name)) return standardFont(name);
            if(value==null) throw error("invalidfont: "+name);
            return font(value);
        }
        private Dictionary fontOperand(Object value){
            if(!(value instanceof Dictionary candidate))throw error("typecheck");
            if(languageLevel!=LanguageLevel.COMPATIBILITY&&!candidate.registeredFont)
                throw error("invalidfont");
            readable(candidate);
            return font(candidate);
        }
        private static GraphicsModel.Matrix fontScaling(double scale){
            return new GraphicsModel.Matrix(scale,0,0,scale,0,0);
        }
        private Dictionary selectionSource(Object key,int depth){
            // PLRM §8.2: only a resource miss executes the name findfont.
            Object binding=lookup("findfont");
            if(binding==system.get("findfont")||languageLevel==LanguageLevel.COMPATIBILITY)return findFont(key);
            Object id=lookupKey(key);
            if(globalFonts.containsKey(id)||!globalAllocation&&fonts.containsKey(id))return findFont(key);
            push(key);
            command(Command.of("findfont"),depth+1);
            return fontOperand(pop());
        }
        private static Object mappingVector(Dictionary font){
            // Mapping accumulates the parent matrices itself. Use the original
            // descendants so a propagated transformation is never applied twice.
            return (font.originalFont==null?font:font.originalFont).get("FDepVector");
        }
        private void recordDerivation(Dictionary source,Dictionary result,GraphicsModel.Matrix transform,
                                      GraphicsModel.Matrix combined,int depth){
            result.originalFont=source.originalFont==null?source:source.originalFont;
            result.fontScale=source.fontScale==null?transform:transform.concat(source.fontScale);
            result.put("OrigFont",result.originalFont);
            result.put("ScaleMatrix",fontArray(matrixComponents(result.fontScale)));
            if(!Double.valueOf(0).equals(source.get("FontType"))||!(mappingVector(source) instanceof List<?> vector))return;
            readable(vector);
            Object[] children=new Object[vector.size()];
            for(int i=0;i<children.length;i++){
                tick();
                Object child=vector.get(i);
                if(child instanceof Dictionary d&&Double.valueOf(0).equals(d.get("FontType")))
                    child=transformedFont(d,combined,depth+1);
                children[i]=child;
            }
            result.put("FDepVector",fontArray(children));
        }
        Dictionary transformedFont(Dictionary source,GraphicsModel.Matrix transform) {
            return transformedFont(source,transform,0);
        }
        private Dictionary transformedFont(Dictionary source,GraphicsModel.Matrix transform,int depth){
            if(depth>=16)throw error("limitcheck: composite font depth");
            // The font acts first, then the requested transform (PLRM §8.2, makefont).
            var m=transform.concat(matrix(source.getOrDefault("FontMatrix",List.of(1d,0d,0d,1d,0d,0d))));
            // Derived font dictionaries always live in the source font's VM.
            boolean originalMode=globalAllocation;
            allocationMode(globalObject(source));
            try{
                var result=allocated(new Dictionary());
                if (graphics.auditing()) result.fontSubstitution = substitution(source);
                for(var entry:source.entrySet()) {tick();result.put(entry.getKey(),entry.getValue());}
                result.put("FontMatrix",fontArray(matrixComponents(m)));
                result.bitmapGlyph=source.bitmapGlyph;
                if(languageLevel!=LanguageLevel.COMPATIBILITY)recordDerivation(source,result,transform,m,depth);
                result.registeredFont=source.registeredFont;
                result.cidLeaf=source.cidLeaf;
                result.readOnly=true;
                return result;
            }finally{allocationMode(originalMode);}
        }
        private PsArray fontArray(Object... cells){
            var array=allocated(new PsArray(cells));
            makeReadonly(array);
            return array;
        }
        // Built-in strings have standard string views and live in global VM.
        private PsString systemString(String text){
            var value=new PsString(text.length());
            for(int i=0;i<text.length();i++)value.set(i,text.charAt(i));
            readOnlyObjects.add(value);
            globalObjects.add(value);
            return value;
        }
        State(){this(null);}
        State(java.util.function.Consumer<GraphicsModel.Page> sink) {this(sink,false);}
        State(java.util.function.Consumer<GraphicsModel.Page> sink,boolean inspect) {
            glyphBudget.reset(cacheMax,cacheUpper);
            globalObjects.add(solidDash);
            graphics=inspect?new DrawingTrace.Recorder(this::tick,cmykTransform)
                    :new GraphicsState(this::tick,sink,cmykTransform);
            graphics.profile=languageLevel;
            if(rasterDevice!=null)graphics.rasterDevice(rasterDevice);
            for(var entry:Opcode.BY_NAME.entrySet())if(!entry.getValue().procedureSetOperator())system.put(entry.getKey(),entry.getValue());
            if(languageLevel!=LanguageLevel.COMPATIBILITY)
                system.put("findfont",builtInProcedure(Opcode.FINDFONT));
            system.put("true",Boolean.TRUE);system.put("false",Boolean.FALSE);system.put("null",NullValue.INSTANCE);
            system.put("languagelevel",(double)languageLevel.number());
            system.put("product",systemString("JavaPostScript"));
            system.put("revision",0.0);
            system.put("version",systemString("0.1"));
            system.put("productversion",systemString("0.1.0-alpha.6"));
            status.put("product",system.get("product"));
            status.put("version",system.get("version"));
            // Legacy image prologs query this procedure before selecting RGB planes.
            var processColors=new Procedure(List.of(3d));
            readOnlyObjects.add(processColors);
            status.put("processcolors",processColors);
            fonts.shared=globalFonts;
            visibleFonts.readOnly=true;
            system.put("FontDirectory",visibleFonts);globalFonts.readOnly=true;globalObjects.add(globalFonts);system.put("GlobalFontDirectory",globalFonts);system.put("SharedFontDirectory",globalFonts);
            system.put("statusdict",status);
            installErrors();
            var encoding=Latin1Encoding.create();
            readOnlyObjects.add(encoding);
            system.put("ISOLatin1Encoding",encoding);var standard=StandardEncoding.create();readOnlyObjects.add(standard);system.put("StandardEncoding",standard);
            globalObjects.add(encoding);globalObjects.add(standard);
            for(String paper:List.of("a4","letter")){
                var size=paper.equals("a4")?List.of(595d,842d):List.of(612d,792d);
                var device=new Dictionary();
                device.put("PageSize",size);device.readOnly=true;readOnlyObjects.add(size);
                var select=new Procedure(List.of(device,Opcode.SETPAGEDEVICE));
                readOnlyObjects.add(select);system.put(paper,select);
            }
            // Compatibility probes see only a job-local, read-only dictionary.
            var internals=new Dictionary();
            internals.readOnly=true;
            var compatibility=new Procedure(List.of(Opcode.POP,internals));
            readOnlyObjects.add(compatibility);
            system.put("internaldict",compatibility);
            // Like other procedure-based executive entry points, start must not
            // bind as a primitive in a procedure that later shadows the name.
            var startProcedure=new Procedure(List.of(Opcode.START));
            readOnlyObjects.add(startProcedure);system.put("start",startProcedure);
            system.put("systemdict",system);system.put("globaldict",global);system.put("shareddict",global);
            system.put("userdict",user);
            if(languageLevel!=LanguageLevel.COMPATIBILITY)system.keySet().removeIf(name->!languageLevel.exposes(encodedName(name)));
            system.readOnly=true;
            global.commands=commands;
            user.commands=commands;
            dictionaries.add(system);
            if(languageLevel!=LanguageLevel.LEVEL_1)dictionaries.add(global);
            dictionaries.add(user);
        }
        Dictionary containing(Object name) {
            for(int i=dictionaries.size()-1;i>=0;i--) {
                var dictionary=dictionaryAt(i);
                readable(dictionary);
                if(dictionary.containsKey(name)) return dictionary;
            }
            return null;
        }
        int outputCopies(){
            if(graphics.device().copies()!=0)return graphics.device().copies();
            Object value=lookup("#copies");
            if(!(value instanceof Number n)||n.doubleValue()<1||Double.compare(n.doubleValue(),Math.rint(n.doubleValue()))!=0)return 1;
            return parameterInt(value,1,100);
        }
        Object lookup(String name) {
            if(languageLevel!=LanguageLevel.LEVEL_1&&dictionaries.size()==3){
                Object value=user.isEmpty()?null:user.get(name);
                if(value!=null)return value;
                value=global.isEmpty()?null:global.get(name);
                return value!=null?value:system.get(name);
            }
            for(int i=dictionaries.size()-1;i>=0;i--) {
                Object value=dictionaryAt(i).get(name);
                if(value!=null) return value;
            }
            return null;
        }
        final IdentityHashMap<Procedure,Procedure> runtimeProcedures=new IdentityHashMap<>();
        final IdentityHashMap<Procedure,Procedure> localTemplates=new IdentityHashMap<>();
        private boolean reclaimingFilter;
        void discardObject(Object value){
            if(value instanceof Dictionary font&&font.definedBitmapFont)bitmapCache.discard(font);
            if(value instanceof VirtualFile reusable)reusable.close();
            if(value instanceof DecodeFilter decoder){
                filterCursors.remove(decoder);
                decoder.close();
            }
            if(value instanceof EncodeFilter encoder){
                reclaimingFilter=true;
                try{encoder.close();}
                catch(IllegalArgumentException ex){
                    // PLRM §3.13.2 ignores target errors during implicit reclamation.
                    String message=ex.getMessage();
                    if(message==null||!message.startsWith("ioerror")&&!message.startsWith("invalidaccess"))throw ex;
                }finally{reclaimingFilter=false;}
            }
            if(value instanceof Procedure procedure){
                runtimeProcedures.remove(procedure);
                var template=localTemplates.remove(procedure);
                if(template!=null)runtimeProcedures.remove(template);
            }
        }
        Procedure materialize(Procedure template,int depth) {
            if(depth>=128) throw error("execution nesting limit");
            var existing=runtimeProcedures.get(template);
            if(existing!=null) return existing;
            var body=new ArrayList<Object>(template.body().size());
            for(Object item:template.body()) {
                tick();
                body.add(materializeObject(item,depth+1));
            }
            var result=allocated(new Procedure(body));
            if(debug!=null && debug.positions.containsKey(template))
                debug.positions.put(result,debug.positions.get(template));
            if(globalAllocation)for(Object item:body)checkGlobalReference(result,item);
            result.packed=packing;
            if(undoLog.active()&&!globalAllocation)localTemplates.put(result,template);
            runtimeProcedures.put(template,result);
            runtimeProcedures.put(result,result);
            return result;
        }
        Object materializeObject(Object item,int depth){
            if(item instanceof ImmediateName name){
                Object resolved=lookup(name.text());
                if(resolved==null)throw error("undefined: "+name.text());
                return resolved;
            }
            if(item instanceof Procedure p)return materialize(p,depth);
            if(item instanceof BinaryLiteral binary)return binaryValue(binary.bytes());
            if(item instanceof LiteralString literal){
                String text=literal.text();var value=allocated(new PsString(text.length()));
                for(int j=0;j<text.length();j++)value.set(j,text.charAt(j)&255);return value;
            }
            return item;
        }
        int remaining = limit;
        final GraphicsState graphics;
        void tick() { if (remaining-- <= 0) throw error("execution limit"); }
        void push(Object o) { stack.push(o); }
        void push(double n) { stack.push(n); }
        // Storage and execution transfer the full reference. Ordinary operands
        // consume its data regardless of the executable attribute.
        Object popReference(){return stack.pop();}
        Object pop(){return ExecutionOverride.data(popReference());}
        void binary(DoubleBinaryOperator op,boolean forceReal) {
            if(stack.size()<2)throw error("stackunderflow");
            boolean real=forceReal||stack.realAtDepth(0)||stack.realAtDepth(1);
            double b=stack.popNumber(), a=stack.popNumber();
            double value=finite(op.applyAsDouble(a,b));
            if(real)stack.pushReal(value);else push(value);
        }
        void unary(java.util.function.DoubleUnaryOperator op){
            boolean real=stack.realAtDepth(0);
            double result=finite(op.applyAsDouble(stack.popNumber()));
            if(real)stack.pushReal(result);else push(result);
        }
        /** Execute one parsed top-level object without allocating instruction arrays. */
        void runSingle(Object item,int depth) {
            if(depth>=maxExecStack)throw error("execution nesting limit");
            tick();
            if(item instanceof Double value){
                if(stack.size()==stack.limit())literalOverflow(value,depth);else push(value.doubleValue());
            }
            else if(item instanceof BinaryLiteral binary)runBinary(binary,depth);
            else if(FileView.executable(item))executeValue(item,depth);
            else if(item instanceof Command cmd) {
                try {command(cmd,depth);} catch(IllegalArgumentException e){if(input==null)throw e;throw new IllegalArgumentException(e.getMessage()+" [operator "+cmd.text()+"]",e);}
            } else literal(materializeObject(item,depth+1),depth);
        }
        private void literal(Object value,int depth){
            if(ExecutionOverride.isExecutableNull(value))return;
            if(stack.size()==stack.limit())literalOverflow(value,depth);
            else push(value);
        }
        void runProcedure(Procedure p,int depth){
            if(noAccessObjects.contains(p))throw error("invalidaccess");
            if(p.standardHandler!=null){
                tick();
                if("handleerror".equals(p.standardHandler))handleError();
                else recordError(p.standardHandler,pop());
                return;
            }
            executionFrames.add(p);
            if(debug!=null){
                debug.calls.add(new DebugCall(describe(debug.instruction),debug.offset,0,p.body.size()));
                if (debug.profile != null) debug.profile.enter(remaining, debug.positions.get(p));
                if(debug.recorder!=null)debug.recorder.enter(p.body.size());
            }
            try{run(p.executable(),depth,p);}
            catch(IllegalArgumentException ex){
                if (debug != null && debug.profile != null)
                    debug.profile.resources.settle(stack, currentFont, true);
                // Save the innermost snapshot before the procedure stack unwinds.
                if(debug!=null && debug.fault!=DebugTarget.origin(ex)){
                    debug.fault=DebugTarget.origin(ex);
                    debug.faultCalls=List.copyOf(debug.calls);
                }
                throw ex;
            }finally{
                executionFrames.removeLast();
                if(debug!=null){
                    // Callers such as stopped can push a result before the next instruction.
                    if (debug.profile != null) {
                        debug.profile.leave(remaining);
                        debug.profile.resources.settle(stack, currentFont, false);
                    }
                    debug.calls.removeLast();
                    if(debug.recorder!=null)debug.recorder.leave();
                }
            }
        }
        void run(Instructions body,int depth,Procedure owner) {
            if (depth >= maxExecStack) throw error("execution nesting limit");
            long revision=owner==null?0:owner.compiledRevision;
            for(int i=0;i<body.kinds.length;i++) {
                if(debug!=null){
                    var call=debug.calls.getLast();
                    debug.calls.set(debug.calls.size()-1,new DebugCall(call.name(),call.offset(),i+1,call.length()));
                    if(debug.recorder!=null)debug.recorder.position(i+1);
                    var positions=debug.positions.get(owner);
                    before(owner.body.get(i),positions==null?-1:positions.get(i));
                }
                // A write can change the kind of the next cell. Execute live cells
                // for this frame without recompiling the entire procedure per write.
                if(owner!=null&&owner.body instanceof PsArray cells&&cells.revision()!=revision){
                    Object item=cells.get(i);
                    if(item instanceof Opcode op){tick();operator(op,depth);}
                    else if(item instanceof PsString str&&executableStrings.contains(str)){tick();runString(str,depth);}
                    else runSingle(item,depth);
                    continue;
                }
                tick();
                switch(body.kinds[i]) {
                    case Instructions.NUMBER -> {
                        if(stack.size()==stack.limit())literalOverflow(body.numbers[i],depth);else push(body.numbers[i]);
                    }
                    case Instructions.OBJECT -> {
                        Object item=body.operands[i];
                        if(item instanceof BinaryLiteral binary)runBinary(binary,depth);
                        else if(FileView.executable(item))executeValue(item,depth);
                        else if(item instanceof PsString str&&executableStrings.contains(str))runString(str,depth);
                        else literal(materializeObject(item,depth+1),depth);
                    }
                    case Instructions.COMMAND -> {
                        Command cmd=(Command)body.operands[i];
                        try {command(cmd,depth);} catch(IllegalArgumentException e){if(input==null)throw e;throw new IllegalArgumentException(e.getMessage()+" [operator "+cmd.text()+"]",e);}
                    }
                    case Instructions.BOUND -> {
                        Opcode op=(Opcode)body.operands[i];
                        if(boundPairs!=null&&i>0&&body.kinds[i-1]==Instructions.BOUND){
                            Opcode previous=(Opcode)body.operands[i-1];
                            boundPairs[previous.ordinal()*opcodeCount+op.ordinal()]++;
                        }
                        try {operator(op,depth);} catch(IllegalArgumentException e){if(input==null)throw e;throw new IllegalArgumentException(e.getMessage()+" [operator "+op.text+"]",e);}
                    }
                    default -> throw new AssertionError("Invalid instruction");
                }
            }
        }
        int size(Object o) {
            return checkedSize(integer(o));
        }
        int checkedSize(double n) {
            if (n<0 || !PsNumbers.integral(n) || n>limit) throw error("rangecheck");
            return (int)n;
        }
        @SuppressWarnings("unchecked")
        void setArray(List<?> a,int i,Object value) { writable(a);checkGlobalReference(a,value);clearNativeFonts();if(globalObject(a)) ((List<Object>)a).set(i,value);else mutations.set((List<Object>)a,i,value); }
        private boolean globalAllocation;
        private void allocationMode(boolean shared){
            if(globalAllocation==shared)return;
            globalAllocation=shared;
            system.put("FontDirectory",shared?globalFonts:visibleFonts);
            commands.invalidate("FontDirectory");
        }
        private final Set<Object> globalObjects=Collections.newSetFromMap(new IdentityHashMap<>());
        boolean globalObject(Object o){
            o=FileView.stream(o);
            return o==global||o==system||globalObjects.contains(o);
        }
        private boolean canStoreGlobally(Object value){
            value=ExecutionOverride.data(value);
            return !(composite(value)||isFile(value))||globalObject(value);
        }
        void checkGlobalReference(Object target,Object value){
            if(globalObject(target)&&!canStoreGlobally(value))throw error("invalidaccess");
        }
        String dictionaryKey(Object key){if(key instanceof Name n)return n.text();if(key instanceof String s){readable(s);return s;}if(key instanceof PsString s){readable(s);return s.toString();}throw error("typecheck");}
        private static String encodedName(Object key){
            if(key instanceof String text)return text;
            throw error("typecheck");
        }
        private Object lookupKey(Object key){
            Object original=key;
            key=ExecutionOverride.data(key);
            if(key==NullValue.INSTANCE)throw error("typecheck");
            if(key instanceof Command command)key=new Name(command.text());
            if(key instanceof PsString||key instanceof String){
                readable(key);
                int length=key instanceof PsString str?str.length():((String)key).length();
                if(length>remaining)throw error("execution limit");
                remaining-=length;
            }
            if(PsNumbers.numeric(key))return new NumericKey(original);
            if(key instanceof Name||key instanceof String||key instanceof PsString)return dictionaryKey(key);
            return new IdentityKey(original);
        }
        private Object keyObject(Object key){
            if(key instanceof IdentityKey identity)return identity.value;
            if(key instanceof NumericKey numeric)return numeric.original();
            if(key instanceof String name)return new Name(name);
            return key;
        }
        private void checkEntry(Dictionary target,Object key,Object value){
            if(key instanceof IdentityKey identity)checkGlobalReference(target,identity.value);
            checkGlobalReference(target,value);
        }
        void putDictionary(Dictionary target,Object key,Object value){
            writable(target);
            checkEntry(target,key,value);
            if(target.size()>=target.declaredCapacity&&!target.containsKey(key)){
                if(target.fixedCapacity)throw error("dictfull");
                // Growth survives undef. Restoring a local save restores capacity too.
                int old=target.declaredCapacity;
                int next=target.size()+Math.max(1,target.size()/2);
                reserveVm(16L*(next-old),globalObject(target));
                if(undoLog.active()&&!globalObject(target))undoLog.record(()->target.declaredCapacity=old);
                target.declaredCapacity=next;
            }
            invalidateFontDictionary(target);
            if(globalObject(target))target.put(key,value);else mutations.put(target,key,value);
        }
        void removeDictionary(Dictionary target,Object key){
            writable(target);invalidateFontDictionary(target);
            if(globalObject(target)){target.remove(key);return;}
            if(undoLog.active()&&(key instanceof IdentityKey||key instanceof NumericKey)&&target.containsKey(key)){
                // The caller may have supplied a restricted alias or a different
                // numeric type. Restore the original key for later enumeration.
                for(Object stored:target.keySet()){
                    tick();
                    if(key.equals(stored)){key=stored;break;}
                }
            }
            mutations.remove(target,key);
        }
        private final PsArray solidDash=new PsArray(new Object[0]);
        // The reference carries access attributes. Equality and mutations use the shared value.
        private record GState(GStateValue value) {}
        private final class GStateValue {
            GraphicsState.Saved saved;
            Dictionary font;
            GStateValue(){
                if(globalAllocation&&!canStoreGlobally(graphics.dashSource()))throw error("invalidaccess");
                saved=graphics.snapshot();
                font=currentFont;
            }
            void replace(GraphicsState.Saved state,Dictionary selectedFont){
                if(undoLog.active()){
                    var previous=saved;
                    var oldFont=font;
                    undoLog.record(()->{saved=previous;font=oldFont;});
                }
                saved=state;
                font=selectedFont;
            }
        }
        private record UserLimits(int operands,int dictionaries,int execution,long local,long global,
                                  int threshold,int reclaim,String job,int pathItem,int lower,int upper) {}
        private UserLimits userLimits(){
            return new UserLimits(stack.limit(),maxDictStack,maxExecStack,maxLocalVm,maxGlobalVm,
                    vmThreshold,vmReclaim,jobName,userPathItem,cacheLower,cacheUpper);
        }
        private void restoreLimits(UserLimits saved){
            stack.limit(saved.operands());
            maxDictStack=saved.dictionaries();
            maxExecStack=saved.execution();
            maxLocalVm=saved.local();
            maxGlobalVm=saved.global();
            vmThreshold=saved.threshold();
            vmReclaim=saved.reclaim();
            jobName=saved.job();
            userPathItem=saved.pathItem();
            cacheLower=saved.lower();
            cacheUpper=saved.upper();
        }
        private record VmSave(VmUndoLog.Checkpoint token,long epoch,GraphicsState.Checkpoint graphics,FontSelection font,List<FontSelection> fontStack,long units,boolean packing,boolean global,int format,UserLimits limits) {}
        private final ArrayList<VmSave> vmSaves=new ArrayList<>();
        private void saveVm() {
            var checkpoint=graphics.checkpoint();
            var token=undoLog.save();
            saveCmapState();
            var save=new VmSave(token,lifetime.checkpoint(),checkpoint,selection(),new ArrayList<>(savedFonts),allocatedUnits,packing,globalAllocation,objectFormat,userLimits());
            vmSaves.add(save);
            graphics.enterSavedState();
            push(save);
        }
        private int validateRestore(VmSave save) {
            int index=vmSaves.indexOf(save);
            if(index<0) throw error("invalidrestore");
            if(stack.size()>save.limits().operands()||dictionaries.size()>save.limits().dictionaries())
                throw error("invalidrestore");
            stack.validateLifetime(lifetime,save.epoch(),this::tick);
            lifetime.validate(save.epoch(),dictionaries,this::tick);
            // A callback can invoke restore after read/write has popped its file.
            // Treat in-flight stages as roots before consuming the undo checkpoint.
            lifetime.validate(save.epoch(),fileOwners.values(),this::tick);
            for(var decoder:filters)
                if(decoder.isActive()&&lifetime.newerThan(save.epoch(),decoder))throw error("invalidrestore");
            for(var encoder:encoders)
                if(encoder.isActive()&&lifetime.newerThan(save.epoch(),encoder))throw error("invalidrestore");
            return index;
        }
        private void restoreVm(Object value,int depth) {
            if(!(value instanceof VmSave save))throw error("typecheck");
            int index=validateRestore(save);
            boolean switching=deactivateFor(save.graphics().state(),depth);
            // EndPage can alter the operand and dictionary stacks. Validate
            // all live roots again before discarding any local VM objects.
            if(switching)index=validateRestore(save);
            restoreLimits(save.limits());
            undoLog.restore(save.token());
            commands.clear();
            if(glyphMetrics==null)clearStencils();
            clearNativeFonts();clearPathCache();
            graphics.restoreCheckpoint(save.graphics());
            restoreSelection(save.font());
            savedFonts.clear();savedFonts.addAll(save.fontStack());
            lifetime.discardAfter(save.epoch(),this::discardObject);
            accountPinnedGlyphs();
            allocatedUnits=save.units();
            packing=save.packing();
            allocationMode(save.global());
            objectFormat=save.format();
            vmSaves.subList(index,vmSaves.size()).clear();
            if(switching)reactivatePage(depth);
        }
        private final VmObjectLifetime lifetime=new VmObjectLifetime();
        private void reserveVm(long units,boolean shared){
            if(units>hardVm-allocatedUnits-globalUnits||units>(shared?maxGlobalVm-globalUnits:maxLocalVm-allocatedUnits))
                throw error("limitcheck: logical VM budget");
            if(shared)globalUnits+=units;else allocatedUnits+=units;
        }
        private <T> T allocated(T value) {
            long units=32+(value instanceof PsString str?str.length():value instanceof List<?> list?8L*list.size():value instanceof Procedure p?8L*p.body().size():32);
            // Logical VM accounting uses two eight-unit references per dictionary slot.
            if(value instanceof Dictionary dictionary)units+=16L*dictionary.declaredCapacity;
            reserveVm(units,globalAllocation);
            if(globalAllocation) {
                if(!(value instanceof PsArray||value instanceof PackedArray||value instanceof PsString||value instanceof Dictionary||value instanceof Procedure)) throw error("unsupported: global VM allocation");
                tick();globalObjects.add(value);return value;
            }
            if(undoLog.active()) {tick();return lifetime.allocated(value);}
            return value;
        }
        private final VmUndoLog undoLog=new VmUndoLog(this::tick);
        private final VmMutations mutations=new VmMutations(undoLog);
        void command(Command command,int depth) {
            String name=command.text();
            Object value=resolve(name);
            if (value != null) {
                if((value instanceof Procedure||FileView.executable(value)||executableStrings.contains(value))
                        &&inaccessibleSource(value)){
                    languageError("invalidaccess",command,depth,null);
                    return;
                }
                if (value instanceof Procedure p) runProcedure(p,depth+1);
                else if(FileView.executable(value))executeValue(value,depth);
                else if(value instanceof PsString str&&executableStrings.contains(str))runString(str,depth);
                else if(value instanceof Opcode op) operator(op,depth);
                else if(value instanceof Command cmd) {if(depth>=127)throw error("limitcheck");command(cmd,depth+1);}
                else literal(value,depth);
                return;
            }
            if(command.opcode()==Opcode.UNKNOWN||command.opcode().procedureSetOperator()||!languageLevel.exposes(name)){
                if(stoppedDepth>0||errorHandlers.custom("undefined")){languageError("undefined",command,depth,null);return;}
                throw error("undefined: "+name);
            }
            operator(command.opcode(),depth);
        }
        final Set<Object> noAccessObjects=Collections.newSetFromMap(new IdentityHashMap<>());
        void readable(Object o){if(noAccessObjects.contains(o)||executeOnlyObjects.contains(o))throw error("invalidaccess");}
        final Set<Object> executeOnlyObjects=Collections.newSetFromMap(new IdentityHashMap<>());
        final Set<Object> readOnlyObjects=Collections.newSetFromMap(new IdentityHashMap<>());
        boolean composite(Object o) {return o instanceof Dictionary||o instanceof List<?>||o instanceof Procedure||o instanceof String||o instanceof PsString||o instanceof GState;}
        List<?> arrayView(List<?> source,int start,int end) {
            var view=source.subList(start,end);
            if(globalObject(source)) {tick();globalObjects.add(view);}
            else if(undoLog.active()) {tick();lifetime.view(view,source);}
            if(!isWritable(source)) readOnlyObjects.add(view);
            return view;
        }
        void makeReadonly(Object value) {
            if(value instanceof Dictionary d) {
                if(!d.readOnly&&undoLog.active()&&!globalObject(d)) undoLog.record(()->d.readOnly=false);
                d.readOnly=true;
            } else {
                if(!readOnlyObjects.contains(value)&&undoLog.active()&&!globalObject(value)) undoLog.record(()->readOnlyObjects.remove(value));
                readOnlyObjects.add(value);
            }
        }
        boolean isWritable(Object o) {return composite(o)&&!(o instanceof PackedArray)&&!(o instanceof Procedure p&&p.packed)&&!noAccessObjects.contains(o)&&!executeOnlyObjects.contains(o)&&!readOnlyObjects.contains(o)&&(!(o instanceof Dictionary d)||!d.readOnly);}
        void writable(Object o) {if(!isWritable(o)) throw error("invalidaccess");}
        <T> T viewOf(Object owner,T view){
            if(globalObject(owner))globalObjects.add(view);
            else if(undoLog.active())lifetime.view(view,owner);
            if(noAccessObjects.contains(owner))noAccessObjects.add(view);
            else if(executeOnlyObjects.contains(owner))executeOnlyObjects.add(view);
            else if(!isWritable(owner))readOnlyObjects.add(view);
            return view;
        }
        // PLRM §3.3.2 and §8.2. An array or string reference owns its access
        // attribute. Its cells, allocation epoch and changes are shared.
        private Object accessReference(Object value){
            if(value instanceof PsString str){
                var alias=viewOf(str,str.alias());
                if(executableStrings.contains(str))executableStrings.add(alias);
                return alias;
            }
            if(value instanceof String text){
                var alias=new PsString(text.length());
                for(int n=0;n<text.length();n++){tick();alias.set(n,text.charAt(n)&255);}
                return viewOf(text,alias);
            }
            if(value instanceof GState g)return viewOf(g,new GState(g.value()));
            if(value instanceof Procedure proc)return executableView(proc,proc.sharedCells());
            if(value instanceof List<?> list)return viewOf(list,list.subList(0,list.size()));
            throw error("typecheck");
        }
        static PsArray arrayCells(Object value){
            if(value instanceof Procedure proc)return proc.sharedCells();
            if(value instanceof PackedArray packed)return packed.cells();
            return value instanceof PsArray array?array:null;
        }
        Procedure executableView(Object owner,PsArray cells){
            var p=new Procedure(List.of(),owner instanceof Procedure proc?proc.standardHandler:null);
            if(debug!=null&&owner instanceof Procedure proc&&debug.positions.containsKey(proc))
                debug.positions.put(p,debug.positions.get(proc));
            p.packed=owner instanceof PackedArray||owner instanceof Procedure proc&&proc.packed;
            p.replaceBody(cells);
            runtimeProcedures.put(p,p);
            return viewOf(owner,p);
        }
        void writeProcedure(Procedure p,int index,Object item){
            checkGlobalReference(p,item);
            clearNativeFonts();
            if(globalObject(p))p.sharedCells().set(index,item);
            else mutations.set(p.sharedCells(),index,item);
        }
        Procedure bind(Procedure p,int depth,Set<Procedure> seen) {
            if(seen!=null&&!seen.add(p))return p;
            if(!isWritable(p)&&(!p.packed||noAccessObjects.contains(p)||executeOnlyObjects.contains(p)))return p;
            if(depth>=128)throw error("execution nesting limit");
            // Flat aliases are common in EPS prologues. Only nested procedures
            // need cycle detection. Keep writes after the scan for VM rollback.
            Object[] replacements=null;
            int size=p.body.size();
            for(int i=0;i<size;i++){
                tick();
                Object item=p.body.get(i);
                if(replacements!=null)replacements[i]=item;
                if(item instanceof Command c&&lookup(c.text()) instanceof Opcode op){
                    if(size==1){
                        writeProcedure(p,0,op);
                        return p;
                    }
                    if(replacements==null)replacements=p.body.toArray();
                    replacements[i]=op;
                }else if(item instanceof Procedure nested){
                    if(seen==null){
                        seen=Collections.newSetFromMap(new IdentityHashMap<>());
                        seen.add(p);
                    }
                    // Nested views can alias the enclosing array.
                    if(replacements==null)replacements=p.body.toArray();
                    bind(nested,depth+1,seen);
                }
            }
            if(replacements!=null)for(int i=0;i<size;i++)
                if(replacements[i]!=p.body.get(i))writeProcedure(p,i,replacements[i]);
            return p;
        }
        // PLRM §§3.3 and 4.3.3. A matrix is a six-element array. Treat
        // executable arrays as data and require access through this reference.
        GraphicsModel.Matrix matrix(Object value) {
            var a=arrayItems(value);
            readable(value);
            if(a.size()!=6)throw error("rangecheck");
            return new GraphicsModel.Matrix(number(a.get(0)),number(a.get(1)),number(a.get(2)),
                    number(a.get(3)),number(a.get(4)),number(a.get(5)));
        }
        private Object realComponent(double value){
            // Preserve the plain Double arrays exposed by the legacy object API.
            if(languageLevel==LanguageLevel.COMPATIBILITY)return finite(value);
            return PsNumbers.integerRange(value)?new PsNumbers.WholeReal(value):finite(value);
        }
        private Object[] matrixComponents(GraphicsModel.Matrix m){
            return new Object[]{realComponent(m.a()),realComponent(m.b()),realComponent(m.c()),
                    realComponent(m.d()),realComponent(m.e()),realComponent(m.f())};
        }
        void writeMatrix(Object value,GraphicsModel.Matrix m) {
            var target=arrayItems(value);
            if(value instanceof PackedArray||value instanceof Procedure p&&p.packed)throw error("typecheck");
            writable(value);
            if(target.size()!=6)throw error("rangecheck");
            // Finish all arithmetic before writing through a possibly aliased view.
            Object[] components=matrixComponents(m);
            for(int i=0;i<6;i++){
                if(value instanceof Procedure proc)writeProcedure(proc,i,components[i]);
                else setArray(target,i,components[i]);
            }
            push(value);
        }
        void rasterImage(RasterImage.Format format,int depth){
            Object source=pop();
            if(source instanceof Dictionary dictionary){
                if(languageLevel==LanguageLevel.LEVEL_1)throw error("typecheck");
                dictionaryImage(dictionary,format==RasterImage.Format.MASK8,depth);return;}
            var m=matrix(pop());
            boolean mask=format==RasterImage.Format.MASK8;
            boolean polarity=!mask||bool(pop());
            int bits=mask?1:integer(pop()),height=size(pop()),width=size(pop());
            double[] decode=null;
            if(!polarity)decode=new double[]{1,0};
            rasterImage(format,width,height,bits,m,List.of(source),false,decode,depth,false);
        }
        RasterImage.Format imageFormat(){if(graphics.patternSpace())throw error("unsupported: image in Pattern color space");return switch(graphics.space()){
            case DeviceGray -> RasterImage.Format.GRAY8;
            case DeviceRGB -> RasterImage.Format.RGB8;
            case DeviceCMYK -> RasterImage.Format.CMYK8;
        };}
        ExplicitImageMask explicitMask(Dictionary mask,int interleave,int bits,int width,int height,GraphicsModel.Matrix placement,int depth){
            readable(mask);
            if(integer(mask.get("ImageType"))!=1||integer(mask.get("BitsPerComponent"))!=(interleave==1?bits:1)||
                    bool(mask.getOrDefault("MultipleDataSources",false)))
                throw error("rangecheck: expected an aligned mask");
            var pair=numberArray(mask.get("Decode"),2);
            if(!(pair[0]==0&&pair[1]==1||pair[0]==1&&pair[1]==0))throw error("rangecheck: mask Decode");
            if(mask.containsKey("DataSource")!=(interleave==3))throw error("rangecheck: mask DataSource");
            var result=new ExplicitImageMask(interleave,interleave==3?new ImageInput(mask.get("DataSource"),depth)::next:null,pair[0]==1,
                    size(mask.get("Width")),size(mask.get("Height")),bool(mask.getOrDefault("Interpolate",false))&&maskSampling==MaskSampling.HONOR_HINT);
            result.validate(width,height,placement,matrix(mask.get("ImageMatrix")));
            return result;
        }
        void dictionaryImage(Dictionary dictionary,boolean mask,int depth){
            readable(dictionary);
            int type=integer(dictionary.get("ImageType"));
            if(languageLevel==LanguageLevel.LEVEL_2&&type!=1)throw error("rangecheck");
            Dictionary stencil=null;int interleave=0;
            if(type==3&&!mask){
                interleave=parameterInt(dictionary.get("InterleaveType"),1,3);
                if(!(dictionary.get("DataDict") instanceof Dictionary data)||
                        !(dictionary.get("MaskDict") instanceof Dictionary alpha))throw error("typecheck");
                readable(data);
                if(integer(data.get("ImageType"))!=1)throw error("rangecheck: DataDict");
                dictionary=data;
                stencil=alpha;
                type=1;
            }
            if(type!=1&&(type!=4||mask))throw error("rangecheck: unsupported ImageType");
            ColorDefinition custom=!mask&&graphics.colors().customSpace instanceof ColorDefinition c?c:null;
            var format=mask?RasterImage.Format.MASK8:imageFormat();
            int components=custom==null?format.components():custom.inputs();
            int width=size(dictionary.get("Width")),height=size(dictionary.get("Height")),bits=integer(dictionary.get("BitsPerComponent"));
            if(mask&&bits!=1)throw error("rangecheck");
            boolean interpolate=bool(dictionary.getOrDefault("Interpolate",false));
            boolean multiple=bool(dictionary.getOrDefault("MultipleDataSources",false));
            if(mask&&multiple)throw error("rangecheck");
            if(!(dictionary.get("Decode") instanceof List<?> values)||values.size()!=components*2)throw error("rangecheck");
            readable(values);
            double[] decode=new double[values.size()];
            for(int index=0;index<decode.length;index++)decode[index]=number(values.get(index));
            if(mask){
                if(!((decode[0]==0&&decode[1]==1)||(decode[0]==1&&decode[1]==0)))throw error("rangecheck");
                decode[0]=1-decode[0];decode[1]=1-decode[1];
            }
            Object source=dictionary.get("DataSource");
            List<?> sources;
            if(multiple){if(!(source instanceof List<?> list)||list.size()!=components)throw error("rangecheck");readable(list);sources=list;}
            else {if(source==null)throw error("typecheck");sources=List.of(source);}
            var m=matrix(dictionary.get("ImageMatrix"));
            ImageColorKey key=null;
            if(type==4){
                if(!(dictionary.get("MaskColor") instanceof List<?> entries))throw error("typecheck: MaskColor");
                readable(entries);
                if(entries.size()!=components&&entries.size()!=2*components)throw error("rangecheck: MaskColor");
                int[] keys=new int[entries.size()];
                for(int j=0;j<keys.length;j++)keys[j]=integer(entries.get(j));
                key=new ImageColorKey(components,bits,keys);
            }
            if(stencil!=null&&multiple&&interleave!=3)throw error("rangecheck: interleaved data sources");
            var alpha=stencil==null?null:explicitMask(stencil,interleave,bits,width,height,m,depth);
            if(custom!=null||key!=null||alpha!=null)customImage(custom,format,key,alpha,width,height,bits,m,sources,multiple,decode,depth,interpolate);
            else rasterImage(format,width,height,bits,m,sources,multiple,decode,depth,interpolate);
        }
        void customImage(ColorDefinition custom,RasterImage.Format format,ImageColorKey key,ExplicitImageMask alpha,int width,int height,int bits,GraphicsModel.Matrix m,List<?> sources,boolean multiple,double[] decode,int depth,boolean interpolate){
            String alternate=custom==null?switch(format){
                case GRAY8->"DeviceGray";case RGB8->"DeviceRGB";case CMYK8->"DeviceCMYK";default->throw error("rangecheck");
            }:custom.alternate();
            int components=custom==null?format.components():custom.inputs();
            var inputs=new ArrayList<java.util.function.IntSupplier>();
            for(var source:sources)inputs.add(new ImageInput(source,depth)::next);
            var decoder=new ColorImageDecoder(limit,maxImagePixels,maxImageSamples,cmykTransform,this::tick);
            var previous=imageFunctions;
            imageFunctions=custom!=null&&custom.usesCie()?new IdentityHashMap<>():null;
            try{
                var raster=decoder.decode(components,alternate,key,alpha,width,height,bits,m,graphics.matrix(),inputs,multiple,
                        decode,custom==null?null:values->customAlternate(custom,values),interpolate);
                if(!graphics.colors().noInk)graphics.image(raster);
            }finally{imageFunctions=previous;}
        }
        void colorImage(int depth){
            int components=integer(pop());boolean multiple=bool(pop());
            var format=switch(components){case 1 -> RasterImage.Format.GRAY8;case 3 -> RasterImage.Format.RGB8;case 4 -> RasterImage.Format.CMYK8;default -> throw error("rangecheck");};
            var sources=new ArrayList<Object>();
            for(int i=0;i<(multiple?components:1);i++)sources.addFirst(pop());
            var m=matrix(pop());int bits=integer(pop()),height=size(pop()),width=size(pop());
            rasterImage(format,width,height,bits,m,sources,multiple,null,depth,false);
        }
        void rasterImage(RasterImage.Format format,int width,int height,int bits,GraphicsModel.Matrix m,List<?> sources,boolean multiple,double[] decode,int depth,boolean interpolate){
            int components=format.components();
            ImageSamples.validate(bits);
            boolean identity=ImageSamples.identity(decode);
            if((bits>8||!identity)&&format==RasterImage.Format.CMYK8&&cmykTransform!=null){
                // Apply the host transform before 8-bit output quantization.
                customImage(null,format,null,null,width,height,bits,m,sources,multiple,
                        decode==null?new double[]{0,1,0,1,0,1,0,1}:decode,depth,interpolate);
                return;
            }
            long pixels=(long)width*height;
            if(width==0||height==0||pixels>maxImageSamples/components||pixels>maxImagePixels)throw error("limitcheck");
            long count=pixels*components;
            int perSource=multiple?1:components;
            long rowBytes=((long)width*perSource*bits+7)/8;
            long encodedLength=rowBytes*height*sources.size();
            if(encodedLength>maxImageSamples)throw error("limitcheck");
            var placement=graphics.matrix().concat(m.inverse());
            byte[] samples=new byte[(int)count];
            if(bits==8&&!multiple){
                new ImageInput(sources.getFirst(),depth).copy8(samples);
                if(!identity)ImageSamples.remap(samples,decode,components);
            }else if(bits==8&&multiple&&identity){
                var planes=new ImageInput[components];
                for(int c=0;c<components;c++)planes[c]=new ImageInput(sources.get(c),depth);
                for(int y=0;y<height;y++)for(int c=0;c<components;c++)
                    planes[c].copyPlane(samples,y*width*components+c,width,components);
            }else if(bits==1&&!multiple&&components==1){
                var input=new ImageInput(sources.getFirst(),depth);
                int zero=identity?0:(int)Math.round(Math.clamp(decode[0],0,1)*255);
                int one=identity?255:(int)Math.round(Math.clamp(decode[1],0,1)*255);
                for(int y=0,at=0;y<height;y++){
                    for(int x=0;x<width;){
                        tick();
                        int packed=input.next();
                        int n=Math.min(8,width-x);
                        if(remaining<n-1)throw error("execution limit");
                        remaining-=n-1;
                        for(int j=0;j<n;j++)samples[at++]=(byte)((packed&(128>>j))==0?zero:one);
                        x+=n;
                    }
                }
            }else{
                var inputs=new ArrayList<ImageSamples>(sources.size());
                for(var source:sources)inputs.add(new ImageSamples(new ImageInput(source,depth)::next,bits));
                int max=(1<<bits)-1;
                for(int y=0;y<height;y++){
                    for(int channel=0;channel<inputs.size();channel++){
                        var encoded=inputs.get(channel);encoded.beginRow();
                        for(int x=0;x<width*perSource;x++){
                            tick();
                            int value=encoded.next();
                            int component=multiple?channel:x%components;
                            int index=multiple?(y*width+x)*components+channel:y*width*components+x;
                            if(identity)samples[index]=(byte)((value*255+max/2)/max);
                            else{
                                double fraction=(double)value/max;
                                double adjusted=(1-fraction)*decode[component*2]+fraction*decode[component*2+1];
                                samples[index]=(byte)Math.round(Math.clamp(adjusted,0,1)*255);
                            }
                        }
                    }
                }
            }
            if(format==RasterImage.Format.CMYK8&&cmykTransform!=null){
                byte[] rgb=new byte[(int)pixels*3];
                for(int at=0,to=0;at<samples.length;at+=4,to+=3){
                    tick();
                    var color=CmykColorTransform.convert(cmykTransform,Byte.toUnsignedInt(samples[at])/255.0,
                            Byte.toUnsignedInt(samples[at+1])/255.0,Byte.toUnsignedInt(samples[at+2])/255.0,Byte.toUnsignedInt(samples[at+3])/255.0);
                    rgb[to]=(byte)Math.round(color.red()*255);rgb[to+1]=(byte)Math.round(color.green()*255);rgb[to+2]=(byte)Math.round(color.blue()*255);
                }
                samples=rgb;format=RasterImage.Format.RGB8;
            }
            paintSamples(format,width,height,samples,placement,depth,interpolate);
        }
        private void paintSamples(RasterImage.Format format,int width,int height,byte[] samples,
                                  GraphicsModel.Matrix placement,int depth,boolean interpolate){
            if(format==RasterImage.Format.MASK8&&graphics.patternSpace()){
                var target=new ArrayList<GraphicsModel.Segment>();
                for(int y=0;y<height;y++)for(int x=0;x<width;){
                    tick();if(samples[y*width+x]==0){x++;continue;}
                    int start=x;while(x<width&&samples[y*width+x]!=0){tick();x++;}
                    if(target.size()>Math.min(limit,100000)-5)throw error("limitcheck: pattern mask geometry");
                    target.add(new GraphicsModel.Move(placement.apply(start,y)));
                    target.add(new GraphicsModel.Line(placement.apply(x,y)));
                    target.add(new GraphicsModel.Line(placement.apply(x,y+1)));
                    target.add(new GraphicsModel.Line(placement.apply(start,y+1)));
                    target.add(new GraphicsModel.Close());
                }
                paintPattern(target,GraphicsModel.Paint.FILL,depth);
            }else graphics.image(RasterImage.takeOwnership(width,height,format,samples,placement,maxImagePixels).withInterpolation(interpolate));
        }
        private int readDecoded(DecodeFilter filter,byte[] target,int start,int length){
            int i=0;
            while(i<length){
                // Each additional buffered byte costs a consumer and a decoder step.
                int n=filter.copyBuffered(target,start+i,Math.min(length-i,remaining/2));
                if(n>0){remaining-=2*n;i+=n;continue;}
                tick();
                int value=filter.readByte();
                if(value<0)break;
                target[start+i++]=(byte)value;
            }
            return i;
        }
        final class ImageInput {
            private final Object source;
            private final int depth;
            private Object chunk;
            private int offset,length;
            private boolean used;
            ImageInput(Object source,int depth){this.source=source;this.depth=depth;}
            private void ensureChunk(){
                if(offset==length){
                    Object value=source;
                    if(source instanceof Procedure p){
                        if(noAccessObjects.contains(p))throw error("invalidaccess");
                        tick();runProcedure(p,depth+1);value=pop();
                    }else if(used)throw error("rangecheck");
                    used=true;
                    readable(value);
                    if(value instanceof String s)length=s.length();
                    else if(value instanceof PsString s)length=s.length();
                    else throw error("typecheck");
                    chunk=value;offset=0;
                    if(length==0)throw error("rangecheck");
                }
            }
            int next(){
                if(isFile(source)){tick();int value=readFile(source);if(value<0)throw error("rangecheck");return value;}
                ensureChunk();tick();return chunk instanceof PsString s?s.get(offset++):((String)chunk).charAt(offset++)&255;
            }
            // Keep component procedures in row order. Consume only the
            // available chunk and charge the same two ticks per sample.
            void copyPlane(byte[] target,int at,int count,int stride){
                if(isFile(source)){
                    for(int i=0;i<count;i++,at+=stride){tick();target[at]=(byte)next();}
                    return;
                }
                copyChunks(target,at,count,stride);
            }
            private void copyChunks(byte[] target,int at,int count,int stride){
                while(count>0){
                    tick();ensureChunk();
                    int n=Math.min(length-offset,count);
                    long charge=2L*n-1;
                    if(charge>remaining)throw error("execution limit");
                    remaining-=(int)charge;
                    if(chunk instanceof PsString s){
                        if(stride==1){
                            s.copyTo(offset,target,at,n);
                            at+=n;
                        }else for(int i=0;i<n;i++,at+=stride)target[at]=(byte)s.get(offset+i);
                    }else{
                        String s=(String)chunk;
                        for(int i=0;i<n;i++,at+=stride)target[at]=(byte)s.charAt(offset+i);
                    }
                    offset+=n;count-=n;
                }
            }
            void copy8(byte[] target){
                if(source instanceof DecodeFilter filter&&!filterCursors.containsKey(filter)){
                    if(readDecoded(filter,target,0,target.length)!=target.length)throw error("rangecheck");
                    return;
                }
                if(isFile(source)){for(int i=0;i<target.length;i++)target[i]=(byte)next();return;}
                copyChunks(target,0,target.length,1);
            }
        }
        // PLRM §§3.14.5, 4.6.5 and 5.1.4. Snapshot numeric operands
        // before a glyph builder can change the supplied array.
        private double[] numericSequence(Object source,int group){
            if(source instanceof PsString||source instanceof String)
                return encodedNumbers(textOperand(source),group);
            var items=arrayItems(source);
            readable(source);
            if(items.size()%group!=0)throw error("typecheck");
            double[] values=new double[items.size()];
            for(int i=0;i<values.length;i++){tick();values[i]=number(items.get(i));}
            return values;
        }
        private double[] encodedNumbers(String bytes,int group){
            if(bytes.length()<4||bytes.charAt(0)!=149)throw error("typecheck");
            int rep=bytes.charAt(1),count=BinaryTokens.intAt(bytes,2,2,(rep&128)!=0);
            if(count%group!=0)throw error("typecheck");
            if(count>remaining)throw error("execution limit");
            if((rep&127)>49)throw error("rangecheck");
            int width=BinaryTokens.width(rep,true);
            if(bytes.length()<4+count*width)throw error("rangecheck");
            double[] values=new double[count];
            for(int index=0;index<count;index++){
                tick();
                try{values[index]=BinaryTokens.number(bytes,4+index*width,rep,true);}
                catch(IllegalArgumentException ex){throw error("rangecheck");}
            }
            return values;
        }
        double[] rectangleOperands() {
            Object top=pop();
            if(top instanceof PsString||top instanceof String||top instanceof List<?>||top instanceof Procedure)
                return numericSequence(top,4);
            double h=number(top),w=stack.popNumber(),y=stack.popNumber(),x=stack.popNumber();
            return new double[]{x,y,w,h};
        }
        boolean textual(Object value){
            return value instanceof String||value instanceof PsString||value instanceof Name||value instanceof Command;
        }
        String comparisonText(Object value){
            if(value instanceof Name n)return n.text();
            if(value instanceof Command c)return c.text();
            return textOperand(value);
        }
        String textOperand(Object value) {
            readable(value);return internalText(value);
        }
        String internalText(Object value){
            if(value instanceof String s) return s;
            if(value instanceof PsString s) return s.toString();
            throw error("typecheck");
        }
        final Type1FontProgram.Budget glyphBudget=new Type1FontProgram.Budget();
        final Map<Dictionary,Type1FontProgram> nativeFonts=new IdentityHashMap<>();
        record FaceKey(int index,Map<String,Double> axes){}
        FaceKey faceKey(int index){
            if(!currentFont.containsKey("VariationAxes"))return new FaceKey(index,Map.of());
            if(!(currentFont.get("VariationAxes") instanceof Dictionary axes))throw error("typecheck: VariationAxes");
            readable(axes);if(axes.size()>32)throw error("limitcheck: VariationAxes");
            var values=new HashMap<String,Double>();
            for(var entry:axes.entrySet()){
                tick();if(!(entry.getKey() instanceof String key)||key.length()!=4)throw error("invalidfont: axis tag");
                values.put(key,number(entry.getValue()));
            }
            return new FaceKey(index,Map.copyOf(values));
        }
        final Map<Object,Map<FaceKey,FontMetricsProvider.EmbeddedFont>> trueTypeFonts=new IdentityHashMap<>();
        final Set<Dictionary> fontDependencies=Collections.newSetFromMap(new IdentityHashMap<>());
        void invalidateFontDictionary(Dictionary target){if(fontDependencies.contains(target))clearNativeFonts();}
        final Map<FontMetricsProvider.EmbeddedFont,Map<Long,FontMetricsProvider.Glyph>> outlinesByFace=new IdentityHashMap<>();
        int faceCount;
        private void accountPinnedGlyphs(){
            glyphBudget.bytes=bitmapCache.bytes();
            glyphBudget.entries=bitmapCache.entries();
        }
        void clearNativeFonts(){
            glyphBudget.reset(cacheMax,cacheUpper);
            accountPinnedGlyphs();
            if(!nativeFonts.isEmpty())nativeFonts.clear();
            if(!trueTypeFonts.isEmpty())trueTypeFonts.clear();
            if(!outlinesByFace.isEmpty())outlinesByFace.clear();
            if(!fontDependencies.isEmpty())fontDependencies.clear();
            faceCount=0;
        }
        byte[] fontBytes(Object value){
            if(value instanceof PsString string){
                if(string.length()>remaining)throw error("execution limit");
                remaining-=string.length();
                var result=new byte[string.length()];
                string.copyTo(0,result,0,result.length);
                return result;
            }
            String text=internalText(value);byte[] bytes=new byte[text.length()];
            for(int i=0;i<bytes.length;i++){tick();bytes[i]=(byte)text.charAt(i);}
            return bytes;
        }
        Type1FontProgram nativeFont(){
            if(!(currentFont.get("CharStrings") instanceof Dictionary chars)||hostFamilies.containsKey(chars))return null;
            fontDependencies.add(currentFont);fontDependencies.add(chars);
            if(currentFont.get("Private") instanceof Dictionary priv)fontDependencies.add(priv);
            var cached=nativeFonts.get(chars);if(cached!=null)return cached;
            var glyphs=new HashMap<String,byte[]>();
            for(var entry:chars.entrySet()){tick();glyphs.put(encodedName(entry.getKey()),fontBytes(entry.getValue()));}
            var subrs=new ArrayList<byte[]>();int lenIV=4;
            if(currentFont.get("Private") instanceof Dictionary priv){
                if(priv.get("lenIV") instanceof Double n)lenIV=integer(n);
                if(priv.get("Subrs") instanceof List<?> list)for(Object item:list){tick();subrs.add(item instanceof String||item instanceof PsString?fontBytes(item):new byte[0]);}
            }
            if(nativeFonts.size()+faceCount>=200)clearNativeFonts();
            var program=new Type1FontProgram(glyphs,subrs,lenIV,limit,glyphBudget);nativeFonts.put(chars,program);return program;
        }
        private List<?> fontEncoding(){
            if(!(currentFont.get("Encoding") instanceof List<?> encoding))throw error("invalidfont");
            return encoding;
        }
        private static Name encodedGlyph(List<?> encoding,int code){
            if(code>=encoding.size()||!(encoding.get(code) instanceof Name name))throw error("invalidfont");
            return name;
        }
        private void appendGlyph(List<GraphicsModel.Segment> path,List<GraphicsModel.Segment> outline,
                                 double dx,double dy){
            for(var segment:outline){
                tick();
                path.add(switch(segment){
                    case GraphicsModel.Move(var p)->new GraphicsModel.Move(offsetPoint(p,dx,dy));
                    case GraphicsModel.Line(var p)->new GraphicsModel.Line(offsetPoint(p,dx,dy));
                    case GraphicsModel.Curve(var a,var b,var p)->new GraphicsModel.Curve(
                            offsetPoint(a,dx,dy),offsetPoint(b,dx,dy),offsetPoint(p,dx,dy));
                    case GraphicsModel.Close ignored->segment;
                });
            }
        }
        private static GraphicsModel.Point offsetPoint(GraphicsModel.Point p,double dx,double dy){
            return new GraphicsModel.Point(p.x()+dx,p.y()+dy);
        }
        private FontMetricsProvider.Glyph encodedIndexedText(String text,boolean outlines){
            var encoding=fontEncoding();
            return assembleGlyphs(text,outlines,code->{
                tick();
                return indexedGlyph(encodedGlyph(encoding,code),outlines);
            });
        }
        private FontMetricsProvider.Glyph assembleGlyphs(String text,boolean outlines,
                java.util.function.IntFunction<FontMetricsProvider.Glyph> lookup){
            double x=0,y=0;
            List<GraphicsModel.Segment> path=outlines?new ArrayList<>():List.of();
            for(int i=0;i<text.length();i++){
                var glyph=lookup.apply(text.charAt(i));
                if(outlines)appendGlyph(path,glyph.path(),x,y);
                x+=glyph.advance().x();y+=glyph.advance().y();
            }
            return new FontMetricsProvider.Glyph(new GraphicsModel.Point(x,y),path);
        }
        private void pushCoordinates(GraphicsModel.Point p){
            double x=finite(p.x()),y=finite(p.y());
            if(languageLevel==LanguageLevel.COMPATIBILITY){push(x);push(y);}
            else{stack.pushReal(x);stack.pushReal(y);}
        }
        void pushPoint(GraphicsModel.Matrix transform,GraphicsModel.Point p){pushCoordinates(transform.apply(p.x(),p.y()));}
        // Type 4 CIDFont bitmaps live in the font cache. VM restore discards
        // a font created since save, but leaves edits to older cache entries intact.
        private final BitmapFontCache bitmapCache=new BitmapFontCache();
        private Dictionary bitmapInit;
        private Dictionary bitmapProcSet(){
            if(bitmapInit==null){
                bitmapInit=new Dictionary();
                for(var op:Opcode.values())if(op.bitmapOperator())bitmapInit.put(op.text,op);
                bitmapInit.readOnly=true;
                globalObjects.add(bitmapInit);
            }
            return bitmapInit;
        }
        private void defineBitmapFont(Dictionary font){
            if(font.definedBitmapFont)return;
            if(undoLog.active()&&!globalObject(font))undoLog.record(()->{
                bitmapCache.discard(font);
                font.definedBitmapFont=false;
            });
            makeReadonly(font);
            font.definedBitmapFont=true;
        }
        private void bitmapOperator(Opcode op){
            if(!(pop() instanceof Dictionary font))throw error("typecheck");
            readable(font);
            if(!font.definedBitmapFont)throw error("invalidfont");
            if(op==Opcode.ADDGLYPH){
                int cid=parameterInt(pop(),0,65535);
                String source=textOperand(pop());
                if(!(pop() instanceof List<?> values))throw error("typecheck");
                if(values.size()!=6&&values.size()!=10)throw error("rangecheck");
                double[] metrics=numberArray(values,values.size());
                bitmapCache.add(font,cid,metrics,source,cacheUpper,cacheMax,Math.min(maxImagePixels,maxImageSamples),this::tick);
            }else{
                int last=op==Opcode.REMOVEALL?65535:parameterInt(pop(),0,65535);
                int first=op==Opcode.REMOVEALL?0:parameterInt(pop(),0,last);
                bitmapCache.remove(font,first,last,this::tick);
            }
            // Only ordinary glyphs are evictable under cache pressure.
            clearNativeFonts();
            if(stencilBytes>cacheMax-bitmapCache.bytes())clearStencils();
        }
        private CompositeChar bitmapChar(Dictionary parent,Dictionary cid,int index,int end){
            var glyph=bitmapCache.get(cid,index);
            if(glyph==null)throw error("invalidfont: missing bitmap CID 0");
            var leaf=new Dictionary();
            leaf.put("FontType",32d);
            leaf.put("WMode",parent.getOrDefault("WMode",0d));
            leaf.bitmapGlyph=glyph;
            leaf.cidLeaf=true;
            finishCidFont(leaf,cidMatrix(parent,cid));
            return new CompositeChar(leaf,"A",index,end);
        }
        private void paintBitmapGlyph(int depth){
            var glyph=currentFont.bitmapGlyph;
            var origin=graphics.currentPoint();
            var transform=matrix(currentFont.get("FontMatrix"));
            boolean vertical=integer(currentFont.get("WMode"))==1;
            if(glyph.mask().length!=0){
                var corner=glyph.corner(vertical);
                var placement=graphics.matrix().concat(new GraphicsModel.Matrix(1,0,0,1,origin.x(),origin.y()))
                        .concat(transform).concat(new GraphicsModel.Matrix(1,0,0,1,corner.x(),corner.y()));
                paintSamples(RasterImage.Format.MASK8,glyph.width(),glyph.height(),glyph.mask(),placement,depth,false);
            }
            advanceText(origin,transform,glyph.advance(vertical));
        }
        private Dictionary cidInit;
        private Dictionary cidProcSet(){
            if(cidInit==null){
                cidInit=new Dictionary();
                for(var op:Opcode.values())if(op.cidOperator())cidInit.put(op.text,op);
                cidInit.readOnly=true;
            }
            return cidInit;
        }
        record CMapData(List<CMapIndex.Range> spaces,List<CMapIndex.Range> ranges,Map<Integer,GraphicsModel.Matrix> transforms){
            CMapData(List<CMapIndex.Range> spaces,List<CMapIndex.Range> ranges){this(spaces,ranges,Map.of());}
        }
        // Adobe Technical Note 5014 §§6–7. A rearrangement has a private CMap.
        // Its first component supplies a codespace and all the untouched glyphs.
        private record Rearrangement(Name key,List<Dictionary> children,CMapIndex template){}
        private Rearrangement rearrangement;
        private int pendingMatrix=-1;
        private void saveCmapState(){
            var dictionary=cmapDictionary;
            var recipe=rearrangement;
            var kind=cmapOpcode;
            int index=cmapFontIndex,count=cmapCount,pending=pendingMatrix;
            undoLog.record(()->{
                cmapDictionary=dictionary;rearrangement=recipe;cmapOpcode=kind;
                cmapFontIndex=index;cmapCount=count;pendingMatrix=pending;
            });
        }
        private void beginRearrangedFont(){
            if(cmapDictionary!=null)throw error("syntaxerror");
            Object fontsList=pop(),key=pop();
            if(!(key instanceof Name name)||!(fontsList instanceof List<?> names))throw error("typecheck");
            readable(names);
            if(names.size()<2||names.size()>256)throw error("rangecheck");
            var children=new ArrayList<Dictionary>();
            for(Object entry:names){
                tick();
                if(!(entry instanceof Name component))throw error("typecheck");
                var font=findFont(component);
                readable(font);
                if(globalAllocation&&!globalObject(font))throw error("invalidaccess");
                children.add(font);
            }
            var first=children.getFirst();
            CMapIndex template=null;
            List<CMapIndex.Range> spaces;
            if(integer(first.get("FontType"))==0){
                if(!(first.get("__CMapData") instanceof CMapIndex index))throw error("invalidfont: template CMap");
                template=index;
                spaces=index.spaces();
            }else spaces=List.of(new CMapIndex.Range(1,0,255,-1,0,false));
            if(spaces.size()>5000)throw error("limitcheck: template CMap");
            var defaults=new ArrayList<CMapIndex.Range>();
            for(var space:spaces){
                tick();
                var selector=new CMapIndex.Base(space.first(),space.length(),null);
                defaults.add(new CMapIndex.Range(space.length(),space.first(),space.last(),-1,0,false,selector));
            }
            var local=allocated(new Dictionary());
            local.put("CMapType",1d);
            local.put("CMapName",name);
            local.put("WMode",first.getOrDefault("WMode",0d));
            local.put("__CMapData",new CMapData(spaces,List.copyOf(defaults)));
            cmapDictionary=local;
            rearrangement=new Rearrangement(name,List.copyOf(children),template);
            cmapFontIndex=-1;
        }
        private void endRearrangedFont(){
            if(rearrangement==null||pendingMatrix>=0||cmapCount>=0)throw error("syntaxerror");
            composedFont(rearrangement.key(),cmapDictionary,rearrangement.children());
            makeReadonly(cmapDictionary);
            cmapDictionary=null;
            rearrangement=null;
        }
        private int cmapComponent(boolean matrix){
            if(cmapDictionary==null||cmapCount>=0||pendingMatrix>=0)throw error("syntaxerror");
            if(rearrangement==null)return parameterInt(pop(),0,255);
            return parameterInt(pop(),matrix?1:0,rearrangement.children().size()-1);
        }
        private void endUseMatrix(){
            if(pendingMatrix<0)throw error("syntaxerror");
            Object value=pop();
            readable(value);
            var transform=matrix(value);
            var data=cmapData(cmapDictionary);
            var transforms=new HashMap<>(data.transforms());
            transforms.put(pendingMatrix,transform);
            putDictionary(cmapDictionary,"__CMapData",new CMapData(data.spaces(),data.ranges(),Map.copyOf(transforms)));
            pendingMatrix=-1;
        }
        int cmapFontIndex;
        int cmapCount=-1;
        Dictionary cmapDictionary;
        Opcode cmapOpcode;
        CMapIndex.Range cmapRange(Object first,Object last,int cid,boolean notdef){
            String a=textOperand(first),b=textOperand(last);
            if(a.isEmpty()||a.length()>4||a.length()!=b.length())throw error("rangecheck: CMap code length");
            long x=cmapNumber(a,0,a.length()),y=cmapNumber(b,0,b.length());
            if(y<x||cid>=0&&!notdef&&y-x>Integer.MAX_VALUE-cid)throw error("rangecheck: CMap range");
            return new CMapIndex.Range(a.length(),x,y,cid,cmapFontIndex,notdef);
        }
        long cmapNumber(String text,int start,int length){long n=0;for(int j=0;j<length;j++)n=n*256+(text.charAt(start+j)&255);return n;}
        CMapData cmapData(Dictionary dictionary){
            return dictionary.get("__CMapData") instanceof CMapData data?data:new CMapData(List.of(),List.of());
        }
        void beginCmapRange(Opcode kind){
            if(pendingMatrix>=0)throw error("syntaxerror");
            if(rearrangement!=null&&(cmapFontIndex<0||kind!=Opcode.BEGINBFCHAR&&kind!=Opcode.BEGINBFRANGE))throw error("syntaxerror");
            if(cmapCount>=0||cmapDictionary==null)throw error("invalidaccess: CMap construction");
            cmapCount=size(pop());if(cmapCount>10000){cmapCount=-1;throw error("limitcheck: CMap ranges");}cmapOpcode=kind;
        }
        // PLRM §5.11.4. Store codes as intervals and copy individual names,
        // so later changes to the operand array cannot change the CMap.
        private void baseFontRange(Opcode kind,List<CMapIndex.Range> additions,int capacity){
            Object target=pop(),last=pop(),first=kind==Opcode.BEGINBFCHAR?last:pop();
            var range=cmapRange(first,last,-1,false);
            long count=range.last()-range.first()+1;
            if(rearrangement!=null){
                CMapIndex index=rearrangement.template();
                if(index==null?range.length()!=1:!index.covers(range.length(),range.first(),range.last(),this::tick))
                    throw error("rangecheck: template codespace");
            }
            if(kind==Opcode.BEGINBFRANGE&&target instanceof List<?> names){
                readable(names);
                if(names.size()!=count)throw error("rangecheck: CMap name count");
                if(names.size()>capacity-additions.size())throw error("limitcheck: CMap ranges");
                // Source tuples are popped in reverse order, then reversed together.
                for(int j=names.size()-1;j>=0;j--){
                    tick();
                    if(!(names.get(j) instanceof Name name))throw error("typecheck");
                    long code=range.first()+j;
                    additions.add(new CMapIndex.Range(range.length(),code,code,-1,cmapFontIndex,false,new CMapIndex.Base(name)));
                }
                return;
            }
            if(additions.size()>=capacity)throw error("limitcheck: CMap ranges");
            CMapIndex.Base selector;
            if(kind==Opcode.BEGINBFCHAR&&target instanceof Name name)selector=new CMapIndex.Base(name);
            else{
                String text=textOperand(target);
                if(text.isEmpty()||text.length()>4)throw error("rangecheck: base font code");
                long code=cmapNumber(text,0,text.length());
                if(code+count>(1L<<(text.length()*8)))throw error("rangecheck: base font code");
                selector=new CMapIndex.Base(code,text.length(),null);
            }
            additions.add(new CMapIndex.Range(range.length(),range.first(),range.last(),-1,cmapFontIndex,false,selector));
        }
        void endCmapRange(Opcode kind){
            if(cmapCount<0||cmapDictionary==null||cmapOpcode!=kind)throw error("invalidaccess: CMap construction");
            var data=cmapData(cmapDictionary);var spaces=new ArrayList<>(data.spaces());var ranges=new ArrayList<>(data.ranges());
            if((long)spaces.size()+ranges.size()+cmapCount>10000)throw error("limitcheck: CMap ranges");
            var additions=new ArrayList<CMapIndex.Range>();
            for(int i=0;i<cmapCount;i++){tick();
                if(kind==Opcode.BEGINCODESPACERANGE){Object last=pop();additions.add(cmapRange(pop(),last,-1,false));}
                else if(kind==Opcode.BEGINBFCHAR||kind==Opcode.BEGINBFRANGE)baseFontRange(kind,additions,10000-spaces.size()-ranges.size());
                else{int cid=integer(pop());if(cid<0)throw error("rangecheck");Object last=pop(),first=kind==Opcode.BEGINCIDCHAR||kind==Opcode.BEGINNOTDEFCHAR?last:pop();additions.add(cmapRange(first,last,cid,kind==Opcode.BEGINNOTDEFCHAR||kind==Opcode.BEGINNOTDEFRANGE));}
            }
            Collections.reverse(additions);if(kind==Opcode.BEGINCODESPACERANGE)spaces.addAll(additions);else ranges.addAll(additions);
            putDictionary(cmapDictionary,"__CMapData",new CMapData(List.copyOf(spaces),List.copyOf(ranges),data.transforms()));cmapCount=-1;cmapOpcode=null;
        }
        private final Map<String,Dictionary> identities=new HashMap<>();
        Dictionary cmapResource(String key){
            var category=resourceCategory("CMap",key);
            if(category!=null&&category.get(key) instanceof Dictionary cmap)return cmap;
            if(key.equals("Identity-H")||key.equals("Identity-V")){
                if(identities.containsKey(key))return identities.get(key);
                var cmap=new Dictionary();cmap.put("WMode",key.endsWith("V")?1d:0d);
                cmap.put("CMapName",new Name(key));cmap.put("CMapType",1d);
                cmap.put("__CMapData",new CMapData(List.of(new CMapIndex.Range(2,0,65535,-1,0,false)),List.of(new CMapIndex.Range(2,0,65535,0,0,false))));
                cmap.readOnly=true;
                globalObjects.add(cmap);
                identities.put(key,cmap);
                return cmap;
            }
            throw error("undefinedresource");
        }
        Dictionary composedFont(Object name,Object map,Object children){
            String key=resourceName(name);
            Dictionary cmap=map instanceof Dictionary d?d:cmapResource(resourceName(map));
            readable(cmap);
            if(globalAllocation&&!globalObject(cmap))throw error("invalidaccess");
            int mode=integer(cmap.getOrDefault("WMode",0d));if(mode<0||mode>1)throw error("invalidfont: WMode");
            var data=cmapData(cmap);if(data.spaces().isEmpty()||data.ranges().isEmpty())throw error("invalidfont: CMap ranges");
            if(!(children instanceof List<?> list)||list.isEmpty()||list.size()>256)throw error("invalidfont: CIDFont descendants");
            readable(list);
            for(int index:data.transforms().keySet())if(index>=list.size())throw error("rangecheck: CMap matrix index");
            var resolved=new ArrayList<Dictionary>();
            var encoding=new ArrayList<Double>();
            for(Object desc:list){
                tick();
                if(!(desc instanceof Dictionary)){
                    String childKey=resourceName(desc);
                    var cat=resourceCategory("CIDFont",childKey);
                    if(cat==null)cat=resourceCategory("Font",childKey);
                    if(cat!=null)desc=cat.get(childKey);
                    else if(STANDARD_FONTS.contains(childKey))desc=standardFont(childKey);
                    else throw error("undefinedresource");
                }
                if(!(desc instanceof Dictionary child))throw error("invalidfont");
                readable(child);
                if(globalAllocation&&!globalObject(child))throw error("invalidaccess");
                if(child.containsKey("CIDFontType")){
                    int type=integer(child.get("CIDFontType"));
                    if(type==4){
                        if(!child.definedBitmapFont)throw error("invalidfont: unregistered bitmap CIDFont");
                    }else if(type==2&&!(child.get("sfnts") instanceof List<?>)||type!=0&&type!=2)throw error("unsupported: CIDFontType");
                }else{
                    int type=integer(font(child).get("FontType"));
                    boolean nested=type==0&&child.get("__CMapData") instanceof CMapIndex;
                    if(!nested&&type!=1&&type!=2&&type!=3&&type!=42)throw error("invalidfont: CMap base font");
                }
                var transform=data.transforms().get(resolved.size());
                encoding.add((double)resolved.size());
                resolved.add(transform==null?child:transformedFont(child,transform));
            }
            for(var range:data.ranges()){
                tick();
                if(range.font()>=resolved.size())throw error("invalidfont: CMap font index");
                var child=resolved.get(range.font());
                var target=range.base();
                if((target==null)!=child.containsKey("CIDFontType"))throw error("invalidfont: CMap selector");
                if(target!=null){
                    if(child.get("__CMapData") instanceof CMapIndex nested){
                        if(target.name()!=null||!nested.covers(target.width(),target.code(),target.code()+range.last()-range.first(),this::tick))
                            throw error("rangecheck: composite target");
                    }else if(target.width()>1)throw error("rangecheck: base font code");
                }
            }
            var result=allocated(new Dictionary());result.put("FontType",0d);result.put("FontName",new Name(key));result.put("FMapType",9d);
            result.put("FontMatrix",fontArray(1d,0d,0d,1d,0d,0d));
            result.put("FDepVector",fontArray(resolved.toArray()));
            result.put("Encoding",fontArray(encoding.toArray()));
            result.put("WMode",(double)mode);
            result.put("CMap",cmap);
            result.put("__CMapData",new CMapIndex(data.spaces(),data.ranges(),this::tick));
            finishBuiltInFont(result);
            registerFont(key,result,globalObject(result));
            return result;
        }
        private CompositeChar baseFontChar(Dictionary parent,Dictionary child,CMapIndex.Code code,int depth){
            var leaf=new Dictionary();
            for(var entry:child.entrySet()){tick();leaf.put(entry.getKey(),entry.getValue());}
            leaf.put("WMode",parent.getOrDefault("WMode",0d));
            finishCidFont(leaf,cidMatrix(parent,child));
            var target=code.base();
            if(integer(child.get("FontType"))==0){
                if(target==null||target.name()!=null)throw error("invalidfont: composite target");
                var nested=cmapChar(leaf,target.bytes(),0,depth+1);
                if(nested.end()!=target.width())throw error("rangecheck: composite target");
                return new CompositeChar(nested.font(),nested.text(),nested.code(),code.end(),nested.glyph());
            }
            if(target==null||target.name()!=null){
                Name name=target==null?new Name(".notdef"):target.name();
                return new CompositeChar(leaf,"",-1,code.end(),name);
            }
            return new CompositeChar(leaf,target.bytes(),(int)target.code(),code.end());
        }
        private boolean missingCid(Dictionary font,int cid){
            if(integer(font.get("CIDFontType"))==4)return bitmapCache.get(font,cid)==null;
            int count=integer(font.get("CIDCount"));
            if(count<=0)throw error("invalidfont: CIDCount");
            return cid>=count;
        }
        private CompositeChar cmapChar(Dictionary parent,String source,int start,int depth){
            if(depth>=16)throw error("limitcheck: nested CMap");
            if(!(parent.get("__CMapData") instanceof CMapIndex data)||!(mappingVector(parent) instanceof List<?> descendants) )throw error("invalidfont");
            var code=data.decode(source,start,this::tick);int index=code.cid();if(code.font()>=descendants.size()||!(descendants.get(code.font()) instanceof Dictionary cid))throw error("invalidfont");
            if(!cid.containsKey("CIDFontType"))return baseFontChar(parent,cid,code,depth);
            if(missingCid(cid,index)){
                var replacement=data.fallback(source,start,code.end(),this::tick);
                if(replacement.font()>=descendants.size()||!(descendants.get(replacement.font()) instanceof Dictionary substitute))
                    throw error("invalidfont");
                cid=substitute;
                if(!cid.containsKey("CIDFontType"))return baseFontChar(parent,cid,replacement,depth);
                index=missingCid(cid,replacement.cid())?0:replacement.cid();
            }
            return cidCharacter(parent,cid,index,code.end());
        }
        private CompositeChar cidCharacter(Dictionary parent,Dictionary cid,int index,int end){
            if(integer(cid.get("CIDFontType"))==4)return bitmapChar(parent,cid,index,end);
            if(integer(cid.get("CIDFontType"))==0)return cidType0Char(parent,cid,index,end);
            Object mapping=cid.get("CIDMap");int glyph;
            if(mapping instanceof Double offset){long g=(long)index+integer(offset);if(g<0||g>Integer.MAX_VALUE)throw error("invalidfont");glyph=(int)g;}
            else{
                if(mapping==null)throw error("invalidfont: CIDMap");
                readable(mapping);
                if(mapping instanceof List<?> list&&!list.isEmpty()&&list.getFirst() instanceof Double){
                    if(index>=list.size())throw error("invalidfont: CIDMap");
                    glyph=integer(list.get(index));
                }else glyph=CidGlyphMap.lookup(mapping,index,integer(cid.get("GDBytes")),this::readable,this::tick);
            }
            if(glyph<0)throw error("invalidfont");
            var leaf=new Dictionary();leaf.putAll(cid);leaf.put("FontType",42d);leaf.put("__CIDGlyph",(double)glyph);leaf.put("WMode",parent.getOrDefault("WMode",0d));
            var m=cidMatrix(parent,cid);
            leaf.cidLeaf=true;
            finishCidFont(leaf,m);
            return new CompositeChar(leaf,"A",index,end);
        }
        private static void finishCidFont(Dictionary leaf,GraphicsModel.Matrix m){
            leaf.put("FontMatrix",List.of(m.a(),m.b(),m.c(),m.d(),m.e(),m.f()));
            leaf.registeredFont=true;
            leaf.readOnly=true;
        }
        private GraphicsModel.Matrix cidMatrix(Dictionary parent,Dictionary cid){
            var base=matrix(parent.get("FontMatrix"));
            return base.concat(matrix(cid.getOrDefault("FontMatrix",List.of(1d,0d,0d,1d,0d,0d))));
        }
        private Dictionary fontSetInit;
        private Dictionary fontSetProcSet(){
            if(fontSetInit==null){
                fontSetInit=new Dictionary();
                fontSetInit.put("StartData",Opcode.FONTSET_STARTDATA);
                fontSetInit.readOnly=true;
                globalObjects.add(fontSetInit);
            }
            return fontSetInit;
        }

        // PLRM §§5.8.1 and 8.2. The resource key and the individual font names
        // are independent. Publish nothing until every face has been decoded.
        private void startFontSetData(){
            Object count=pop();
            if(count instanceof Name){
                parameterInt(pop(),0,Math.min(maxSourceChars,limit));
                resourceName(pop());
                throw error("invalidfont: Chameleon font set");
            }
            int length=parameterInt(count,0,Math.min(maxSourceChars,limit));
            String key=resourceName(pop());
            if(input==null||currentDictionary()!=fontSetInit)
                throw error("invalidaccess: StartData needs streaming FontSetInit");
            var payload=allocated(new PsString(length));
            CidData.read(input,payload,"Binary",this::tick);
            byte[] data=new byte[length];
            payload.copyTo(0,data,0,length);
            var set=allocated(new Dictionary());
            makeReadonly(payload);
            set.put("GlyphData",payload);
            var members=new java.util.LinkedHashMap<String,Dictionary>();
            for(var program:CffOutline.fontSet(data,this::tick)){
                var face=program.face();
                var chars=allocated(new Dictionary(face.glyphs().size()));
                chars.cffProgram=program;
                for(int gid=0;gid<face.glyphs().size();gid++){
                    tick();
                    program.type2Glyph(gid,false,this::tick);
                    chars.put(face.glyphs().get(gid),(double)gid);
                }
                chars.readOnly=true;
                var font=allocated(new Dictionary());
                font.put("FontType",2d);
                font.put("PaintType",0d);
                font.put("FontName",new Name(face.name()));
                font.put("CharStrings",chars);
                font.put("FontMatrix",allocated(new PsArray(face.matrix().toArray())));
                font.put("FontBBox",allocated(new PsArray(face.bbox().toArray())));
                font.put("Encoding",allocated(face.encoding()));
                for(String field:List.of("FontMatrix","FontBBox","Encoding"))makeReadonly(font.get(field));
                finishBuiltInFont(font);
                members.put(face.name(),font);
            }
            set.readOnly=true;
            putDictionary(category("FontSet",true,globalAllocation),key,set);
            for(var entry:members.entrySet()){
                registerFont(entry.getKey(),entry.getValue(),globalAllocation);
            }
            clearNativeFonts();
            leave();
        }

        void startCidData(){
            int length=parameterInt(pop(),0,Math.min(maxSourceChars,limit));
            String format=textOperand(pop());
            int depth=dictionaries.size();
            if(input==null || depth<5 || dictionaryAt(depth-2)!=cidInit)
                throw error("invalidaccess: StartData needs streaming CIDInit");
            Dictionary instance=currentDictionary();
            if(integer(instance.get("CIDFontType"))!=0)throw error("invalidfont");
            String name=resourceName(instance.get("CIDFontName"));
            var payload=allocated(new PsString(length));
            CidData.read(input,payload,format,this::tick);
            // Register only once the entire declared payload has been validated.
            putDictionary(instance,"GlyphData",payload);
            putDictionary(category("CIDFont",true,globalAllocation),name,instance);
            leave();
            leave();
        }
        Dictionary cidPrivate(Dictionary priv,String data){
            int count=parameterInt(priv.getOrDefault("SubrCount",0d),0,Math.min(65535,limit));
            if(count==0)return priv;
            int offset=parameterInt(priv.get("SubrMapOffset"),0,data.length());
            int width=parameterInt(priv.get("SDBytes"),1,4);
            var programs=CidData.subroutines(data,offset,width,count,this::tick);
            var local=new Dictionary();
            local.putAll(priv);
            local.put("Subrs",programs);
            return local;
        }
        CompositeChar cidType0Char(Dictionary parent,Dictionary cid,int index,int end){
            boolean vertical=integer(parent.getOrDefault("WMode",0d))==1;
            if(!(cid.get("FDArray") instanceof List<?> dictionaries)||dictionaries.isEmpty())throw error("invalidfont: FDArray");
            String data=textOperand(cid.get("GlyphData"));
            int fd=integer(cid.get("FDBytes")),gd=integer(cid.get("GDBytes")),base=integer(cid.getOrDefault("CIDMapOffset",0d));
            if(fd<0||fd>4||gd<1||gd>4||base<0)throw error("invalidfont: CIDMap");
            int stride=fd+gd;long at=(long)base+(long)index*stride;
            if(at+2L*stride>data.length())throw error("invalidfont: CIDMap");
            int pos=(int)at;long font=cmapNumber(data,pos,fd),first=cmapNumber(data,pos+fd,gd),last=cmapNumber(data,pos+stride+fd,gd);
            if(last<first||last>data.length())throw error("invalidfont: CID glyph bounds");
            if(last==first){if(index==0)throw error("invalidfont: missing CID 0");return cidType0Char(parent,cid,0,end);}
            if(font>=dictionaries.size()||!(dictionaries.get((int)font) instanceof Dictionary definition))throw error("invalidfont: FD index");
            var chars=new Dictionary();chars.put("glyph",data.substring((int)first,(int)last));
            var leaf=new Dictionary();leaf.putAll(definition);if(definition.get("Private") instanceof Dictionary priv)leaf.put("Private",cidPrivate(priv,data));leaf.put("FontType",1d);leaf.put("FontName",new Name("CIDGlyph"));leaf.put("__VerticalCID",vertical);leaf.put("CharStrings",chars);leaf.put("Encoding",List.of(new Name("glyph")));
            var parentMatrix=cidMatrix(parent,cid);
            var m=parentMatrix.concat(matrix(definition.getOrDefault("FontMatrix",List.of(.001,0d,0d,.001,0d,0d))));
            leaf.cidLeaf=true;
            finishCidFont(leaf,m);
            return new CompositeChar(leaf,String.valueOf((char)0),index,end);
        }
        FontMetricsProvider.Glyph indexedGlyph(Name name,boolean outline){
            if(!(currentFont.get("CharStrings") instanceof Dictionary glyphs))throw error("invalidfont");
            Object value=glyphs.get(name.text());if(value==null)value=glyphs.get(".notdef");
            if(value==null)throw error("invalidfont");
            int glyph=integer(value);
            fontDependencies.add(currentFont);fontDependencies.add(glyphs);
            if(integer(currentFont.get("FontType"))==2){
                if(glyphs.cffProgram==null)throw error("invalidfont: missing CFF program");
                var result=glyphs.cffProgram.type2Glyph(glyph,outline,this::tick);
                return withMetrics(name,result.advance(),result.path());
            }
            return embeddedGlyph(glyph,outline);
        }
        FontMetricsProvider.Glyph embeddedGlyph(int glyph,boolean outline){
            if(!(currentFont.get("sfnts") instanceof List<?> sfnts))throw error("invalidfont");
            int faceIndex=currentFont.containsKey("FontIndex")?integer(currentFont.get("FontIndex")):0;
            if(faceIndex<0||faceIndex>=128)throw error("invalidfont: font collection index");
            var faces=trueTypeFonts.computeIfAbsent(sfnts,unused->new HashMap<>());
            var selection=faceKey(faceIndex);
            var face=faces.get(selection);
            if(face==null){
                var data=new java.io.ByteArrayOutputStream();
                for(Object chunk:sfnts){
                    byte[] bytes=fontBytes(chunk);
                    // In Type 42 a split sfnt can carry an extra pad byte per odd string.
                    int length=sfnts.size()>1&&bytes.length%2==1&&bytes[bytes.length-1]==0?bytes.length-1:bytes.length;
                    if(length>maxSourceChars-data.size())throw error("limitcheck: embedded font");
                    data.write(bytes,0,length);
                }
                face=selection.axes().isEmpty()?fontMetrics.embeddedTrueType(data.toByteArray(),faceIndex):
                        new PortableTrueType().instance(data.toByteArray(),faceIndex,selection.axes());
                if(nativeFonts.size()+faceCount>=200){clearNativeFonts();faces=new HashMap<>();trueTypeFonts.put(sfnts,faces);}
                faces.put(selection,face);faceCount++;
            }
            boolean vertical=integer(currentFont.getOrDefault("WMode",0d))==1;
            int ppem=0;
            if(outline&&!vertical&&rasterDevice!=null&&fontMetrics.individualGlyphs()){
                var m=graphics.matrix().concat(matrix(currentFont.get("FontMatrix")));
                double em=m.a()*rasterDevice.pixelsPerPoint();
                if(Math.abs(m.b())+Math.abs(m.c())+Math.abs(m.a()-m.d())<1e-8
                        &&em>=1&&em<=256)ppem=(int)Math.rint(em);
            }
            long key=((long)ppem<<35)|((long)glyph<<2)|(vertical?2:0)|(outline?1:0);
            var cached=outlinesByFace.computeIfAbsent(face,unused->new HashMap<>());
            var result=cached.get(key);
            if(result==null){
                result=vertical?face.verticalGlyph(glyph,outline):ppem>0?face.rasterGlyph(glyph,ppem):face.glyph(glyph,outline);
                if(glyphBudget.reserve(result.path().size()))cached.put(key,result);
            }
            for(int n=result.path().size();n>0;n--)tick();
            return result;
        }
        FontMetricsProvider.Glyph indexedText(String text,boolean outlines){
            if(currentFont.containsKey("__CIDGlyph"))return embeddedGlyph(integer(currentFont.get("__CIDGlyph")),outlines);
            return encodedIndexedText(text,outlines);
        }
        record CompositeChar(Dictionary font,String text,int code,int end,Name glyph) {
            CompositeChar(Dictionary font,String text,int code,int end){this(font,text,code,end,null);}
        }
        int fontByte(Dictionary font,String name,int fallback){
            int value=integer(font.getOrDefault(name,(double)fallback));if(value<0||value>255)throw error("invalidfont");return value;
        }
        List<String> textUnits(String text){
            if(currentFont==null)throw error("invalidfont");
            var units=new ArrayList<String>();boolean composite=number(currentFont.get("FontType"))==0;
            int mapping=composite?integer(currentFont.get("FMapType")):0,selector=0;
            int esc=mapping==3?fontByte(currentFont,"EscChar",255):255,in=mapping==8?fontByte(currentFont,"ShiftIn",15):15,out=mapping==8?fontByte(currentFont,"ShiftOut",14):14;
            if(mapping==8&&in==out)throw error("invalidfont: shift characters");
            for(int i=0;i<text.length();){
                tick();
                if(mapping==3&&text.charAt(i)==esc){
                    if(i+1>=text.length())throw error("rangecheck: truncated composite escape");
                    selector=text.charAt(i+1);if(!(currentFont.get("Encoding") instanceof List<?> indices)||selector>=indices.size())throw error("rangecheck");
                    i+=2;continue;
                }
                if(mapping==8&&(text.charAt(i)==in||text.charAt(i)==out)){selector=text.charAt(i++)==in?0:1;continue;}
                boolean stateful=mapping==3||mapping==8;
                int end=composite?compositeChar(currentFont,text,i,stateful?selector:-1).end():i+1;
                String unit=text.substring(i,end);
                if(mapping==3)unit=String.valueOf((char)esc)+(char)selector+unit;
                else if(mapping==8)unit=String.valueOf((char)(selector==0?in:out))+unit;
                units.add(unit);i=end;
            }
            return units;
        }
        int textCode(String unit){
            int start=0;if(currentFont!=null&&number(currentFont.get("FontType"))==0){
                int type=integer(currentFont.get("FMapType"));if(type==3)start=2;else if(type==8)start=1;
            }
            int code=0;for(int i=start;i<unit.length();i++)code=(code<<8)|unit.charAt(i);return code;
        }
        CompositeChar compositeChar(Dictionary parent,String unit){
            int type=integer(parent.get("FMapType"));
            if(type==3)return compositeChar(parent,unit,2,unit.charAt(1));
            if(type==8)return compositeChar(parent,unit,1,unit.charAt(0)==fontByte(parent,"ShiftIn",15)?0:1);
            return compositeChar(parent,unit,0,-1);
        }
        CompositeChar compositeChar(Dictionary parent,String source,int start,int rootSelector){
            if(integer(parent.get("FMapType"))==9)return cmapChar(parent,source,start,0);
            int at=start+1,character=source.charAt(start);
            var child=parent;var combined=GraphicsModel.Matrix.identity();
            for(int level=0;number(child.get("FontType"))==0;level++){
                tick();if(level>=16)throw error("limitcheck: composite font depth");
                if(!(mappingVector(child) instanceof List<?> descendants)||!(child.get("Encoding") instanceof List<?> encoding))throw error("invalidfont");
                int type=integer(child.get("FMapType")),code=character,selector;
                if(level==0&&rootSelector>=0&&(type==3||type==8))selector=rootSelector;
                else if(type==6){
                    var decoded=SubsVector.decode(textOperand(child.get("SubsVector")),encoding.size(),source,character,at,this::tick);
                    selector=decoded.selector();character=decoded.character();at=decoded.end();
                }else{
                    if(type==2||type==5){if(at>=source.length())throw error("rangecheck: truncated composite character");code=code*256+source.charAt(at++);}
                    else if(type!=4)throw error("unsupported composite font mapping: "+type);
                    selector=type==2?code>>>8:code>>>7;character=type==2?code&255:code&127;
                }
                if(selector>=encoding.size())throw error("rangecheck");
                int index=integer(encoding.get(selector));if(index<0||index>=descendants.size())throw error("rangecheck");
                combined=combined.concat(matrix(child.get("FontMatrix")));
                child=font(descendants.get(index));
            }
            combined=combined.concat(matrix(child.get("FontMatrix")));
            var transformed=new Dictionary();for(var entry:child.entrySet()){tick();transformed.put(entry.getKey(),entry.getValue());}
            transformed.put("FontMatrix",List.of(combined.a(),combined.b(),combined.c(),combined.d(),combined.e(),combined.f()));transformed.readOnly=true;
            transformed.registeredFont=true;
            return new CompositeChar(transformed,String.valueOf((char)character),character,at);
        }
        private void forEachDescendant(String text,java.util.function.Consumer<CompositeChar> action){
            var saved=selection();
            if(rootFont==null)rootFont=currentFont;
            try{
                for(String unit:textUnits(text)){
                    var item=compositeChar(saved.current(),unit);
                    currentFont=item.font();
                    try{action.accept(item);}
                    finally{currentFont=saved.current();}
                }
            }finally{restoreSelection(saved);}
        }
        void showText(String text,int depth) {
                    if(currentFont==null)throw error("invalidfont");
                    int type=integer(currentFont.get("FontType"));
                    if(type==0){
                        forEachDescendant(text,item->{
                            if(item.glyph()!=null)glyphShow(item.glyph(),depth+1);
                            else showText(item.text(),depth+1);
                        });
                        return;
                    }
                    if (!text.isEmpty()) auditTextFont();
                    displayedText(type,text);
                    if(currentFont.bitmapGlyph!=null){paintBitmapGlyph(depth);return;}
                    if(type==1&&fontMetrics.individualGlyphs()&&!graphics.patternSpace()){
                        String family=type1Name(type);
                        var program=nativeFont();
                        var transform=matrix(currentFont.get("FontMatrix"));
                        for(int i=0;i<text.length();i++){
                            tick();
                            var origin=graphics.currentPoint();
                            var glyph=type1Glyph(program,family,text.charAt(i),true);
                            if(program!=null)for(int j=glyph.path().size();j>0;j--)tick();
                            graphics.paintGlyph(glyph.path(),origin,transform);
                            advanceText(origin,transform,glyph.advance());
                        }
                        return;
                    }
                    if(type==2||type==42){
                        if(fontMetrics.individualGlyphs()&&!graphics.patternSpace()&&!currentFont.containsKey("__CIDGlyph")){
                            var encoding=fontEncoding();
                            for(int i=0;i<text.length();i++){
                                tick();
                                paintSingleGlyph(indexedGlyph(encodedGlyph(encoding,text.charAt(i)),true),depth);
                            }
                        }else{
                            var glyph=indexedText(text,true);
                            paintTextOutline(glyph.advance(),glyph.path(),depth);
                        }
                        return;
                    }
                    if(type==3){
                        for(int i=0;i<text.length();i++){
                            tick();int code=text.charAt(i);
                            if(currentFont.get("BuildGlyph") instanceof Procedure builder)type3Glyph(builder,encodedGlyph(fontEncoding(),code),depth);
                            else type3Glyph(procedure(currentFont.get("BuildChar")),(double)code,depth);
                        }
                        return;
                    }
                    var name=type1Name(type);
                    for(int i=0;i<text.length();i++)tick();
                    var glyph=type1Text(name,text,true);
                    paintTextOutline(glyph.advance(),glyph.path(),depth);
                }
        private String type1Name(int type){
            if(type!=1||!currentFont.containsKey("FontName"))throw error("invalidfont");
            String family=hostFamilies.get(currentFont.get("CharStrings"));
            return family==null?dictionaryKey(currentFont.get("FontName")):family;
        }
        private FontMetricsProvider.Glyph withMetrics(Name key,GraphicsModel.Point advance,List<GraphicsModel.Segment> path){
            if(currentFont.get("Metrics") instanceof Dictionary metrics){
                readable(metrics);
                Object entry=metrics.get(key.text());
                if(PsNumbers.numeric(entry))advance=new GraphicsModel.Point(number(entry),0);
                else if(entry instanceof List<?> values){
                    readable(values);
                    if(values.size()!=2&&values.size()!=4)throw error("invalidfont: Metrics");
                    double dx=number(values.getFirst()),dy=values.size()==4?number(values.get(1)):0;
                    advance=values.size()==2?new GraphicsModel.Point(number(values.get(1)),0):
                        new GraphicsModel.Point(number(values.get(2)),number(values.get(3)));
                    var shifted=new ArrayList<GraphicsModel.Segment>(path.size());
                    appendGlyph(shifted,path,dx,dy);path=shifted;
                }else if(entry!=null)throw error("invalidfont: Metrics");
            }
            return new FontMetricsProvider.Glyph(advance,path);
        }
        private FontMetricsProvider.Glyph type1Glyph(Type1FontProgram program,String family,char code,boolean outlines){
            var key=encodedGlyph(fontEncoding(),code);
            if(program!=null){
                tick();
                var glyph=program.glyph(key.text());
                var result=withMetrics(key,glyph.advance(),outlines?glyph.path():List.of());
                if(Boolean.TRUE.equals(currentFont.get("__VerticalCID"))&&result.advance().y()==0&&result.advance().x()!=0)
                    throw error("invalidfont: vertical CID requires an explicit sbw displacement");
                return result;
            }
            String text=HostGlyphs.text(key.text());
            if(text==null)text=String.valueOf(code);
            return withMetrics(key,fontMetrics.advance(family,text),outlines?fontMetrics.outline(family,text):List.of());
        }
        private FontMetricsProvider.Glyph type1Text(String name,String text,boolean outlines){
            var program=nativeFont();
            if(program!=null||currentFont.get("Metrics") instanceof Dictionary){
                return assembleGlyphs(text,outlines,code->type1Glyph(program,name,(char)code,outlines));
            }
            if(currentFont.get("Encoding") instanceof List<?> codes&&hostFamilies.containsKey(currentFont.get("CharStrings"))){
                readable(codes);
                var converted=new StringBuilder(text.length());
                for(int i=0;i<text.length();i++){
                    char ch=text.charAt(i);
                    String mapped=ch<codes.size()&&codes.get(ch) instanceof Name glyph?HostGlyphs.text(glyph.text()):null;
                    if(mapped==null)converted.append(ch);else converted.append(mapped);
                }
                text=converted.toString();
            }
            return new FontMetricsProvider.Glyph(fontMetrics.advance(name,text),
                    outlines?fontMetrics.outline(name,text):List.of());
        }
        GraphicsModel.Point textWidth(String text,int depth){return textWidth(text,null,depth);}
        private GraphicsModel.Point textWidth(String text,Name selector,int depth){
            if(currentFont==null)throw error("invalidfont");
            if(currentFont.bitmapGlyph!=null)return fontAdvance(currentFont.bitmapGlyph.advance(integer(currentFont.get("WMode"))==1));
            int type=integer(currentFont.get("FontType"));
            if(type==2||type==42){
                var glyph=selector==null?indexedText(text,false):indexedGlyph(selector,false);
                return fontAdvance(glyph.advance());
            }
            if(type==0){
                double[] sum={0,0};
                forEachDescendant(text,item->{
                    var width=textWidth(item.text(),item.glyph(),depth+1);
                    sum[0]=finite(sum[0]+width.x());
                    sum[1]=finite(sum[1]+width.y());
                });
                return new GraphicsModel.Point(sum[0],sum[1]);
            }
            if(type==3){
                graphics.save();graphics.beginMeasure();var previous=currentFont;
                try{
                    graphics.move(0,0);
                    if(selector==null)showText(text,depth);else glyphShow(selector,depth);
                    return graphics.currentPoint();
                }finally{currentFont=previous;graphics.endMeasure();graphics.restore();}
            }
            var name=type1Name(type);
            for(int i=0;i<text.length();i++)tick();
            var glyph=selector==null?type1Text(name,text,false):type1NamedGlyph(selector,false);
            return fontAdvance(glyph.advance());
        }
        private GraphicsModel.Point fontAdvance(GraphicsModel.Point advance){
            var m=matrix(currentFont.get("FontMatrix"));
            return new GraphicsModel.Point(finite(m.a()*advance.x()+m.c()*advance.y()),
                    finite(m.b()*advance.x()+m.d()*advance.y()));
        }
        private void charPath(String text,Name selector,boolean expand,int depth){
            if(currentFont==null)throw error("invalidfont");
            if(currentFont.bitmapGlyph!=null)return;
            int type=integer(currentFont.get("FontType"));
            if(type==0){
                forEachDescendant(text,item->charPath(item.text(),item.glyph(),expand,depth+1));
                return;
            }
            if(type==3){
                graphics.requireCurrent();
                if(glyphPath!=null)throw error("limitcheck");
                var path=new GlyphPath(expand,this::strokeOutline,this::tick);
                glyphPath=path;
                graphics.beginMeasure();
                var origin=graphics.currentPoint();
                try{
                    if(selector==null)showText(text,depth);else glyphShow(selector,depth);
                }finally{graphics.endMeasure();glyphPath=null;}
                var end=graphics.currentPoint();
                graphics.move(origin.x(),origin.y());
                path.appendTo(graphics,languageLevel==LanguageLevel.LEVEL_1);
                graphics.move(end.x(),end.y());
                return;
            }
            // Indexed fonts resolve the glyph before checking the current point.
            FontMetricsProvider.Glyph glyph;
            GraphicsModel.Point origin;
            GraphicsModel.Matrix m;
            if(type==2||type==42){
                glyph=selector==null?indexedText(text,true):indexedGlyph(selector,true);
                origin=graphics.currentPoint();
                m=matrix(currentFont.get("FontMatrix"));
            }else{
                var name=type1Name(type);
                origin=graphics.currentPoint();
                m=matrix(currentFont.get("FontMatrix"));
                glyph=selector==null?type1Text(name,text,true):type1NamedGlyph(selector,true);
            }
            boolean restricted=languageLevel==LanguageLevel.LEVEL_1;
            if(languageLevel==LanguageLevel.LEVEL_2||languageLevel==LanguageLevel.LEVEL_3){
                String face=type==1?type1Name(type):currentFont.get("FontName") instanceof Name n?n.text():"";
                restricted=fontMetrics.protectedOutlines(face);
            }
            graphics.appendOutline(glyph.path(),new GraphicsModel.Matrix(1,0,0,1,origin.x(),origin.y()).concat(m),restricted);
            advanceText(origin,m,glyph.advance());
        }
        private void advanceText(GraphicsModel.Point origin,GraphicsModel.Matrix m,GraphicsModel.Point advance){
            graphics.move(origin.x()+m.a()*advance.x()+m.c()*advance.y(),
                    origin.y()+m.b()*advance.x()+m.d()*advance.y());
        }
        // PLRM §8.2. Restore the selected font, but preserve other callback effects.
        private void invokeTextProcedure(Procedure proc,int depth,Dictionary original){
            var previous=rootFont;
            try{runProcedure(proc,depth+1);}
            finally{currentFont=original;rootFont=previous;}
        }
        private void kernText(int depth){
            String text=textOperand(pop());
            var proc=controlProcedure();
            var original=currentFont;
            if(original==null||number(original.get("FontType"))==0||original.cidLeaf)
                throw error("invalidfont");
            graphics.requireCurrent();
            looping(()->{
                for(int i=0;i<text.length();i++){
                    tick();
                    showText(text.substring(i,i+1),depth);
                    if(i+1<text.length()){
                        push((double)text.charAt(i));
                        push((double)text.charAt(i+1));
                        invokeTextProcedure(proc,depth,original);
                    }
                }
            });
        }
        private record CidCallback(Dictionary font,int code,String mapped){}
        private CidCallback cidCallback;
        private String showOperand(Object operand){
            String text=textOperand(operand);
            if(cidCallback==null||currentFont!=cidCallback.font())return text;
            if(text.length()!=1||text.charAt(0)!=cidCallback.code())throw error("rangecheck");
            return cidCallback.mapped();
        }
        private void mapText(int depth){
            Object last=pop(),first=pop();
            String text=textOperand(last instanceof Procedure?first:last);
            var proc=controlProcedure(last instanceof Procedure?last:first);
            var original=currentFont;
            if(original==null)throw error("invalidfont");
            boolean composite=number(original.get("FontType"))==0;
            var outerRoot=rootFont;
            var outerCid=cidCallback;
            if(rootFont==null)rootFont=original;
            try{
                looping(()->{
                    for(String unit:textUnits(text)){
                        tick();
                        var item=composite?compositeChar(original,unit)
                                :new CompositeChar(original,unit,unit.charAt(0),1);
                        currentFont=item.font();
                        int code=item.code();
                        if(currentFont.cidLeaf){
                            code=unit.charAt(unit.length()-1);
                            cidCallback=new CidCallback(currentFont,code,item.text());
                        }
                        var width=textWidth(item.text(),item.glyph(),depth+1);
                        push((double)code);
                        pushCoordinates(width);
                        invokeTextProcedure(proc,depth,original);
                        cidCallback=outerCid;
                    }
                });
            }finally{
                currentFont=original;
                rootFont=outerRoot;
                cidCallback=outerCid;
            }
        }
        private void ensureTextFont(){
            if(currentFont==null&&languageLevel!=LanguageLevel.COMPATIBILITY)currentFont=activeFont();
        }
        private void positionedText(Opcode op,int depth){
            Object target=pop();
            String text=showOperand(pop());
            var displacements=numericSequence(target,1);
            int stride=op==Opcode.XYSHOW?2:1;
            var units=textUnits(text);
            if(units.size()>displacements.length/stride)throw error("rangecheck");
            graphics.requireCurrent();
            int index=0;
            for(String unit:units){
                tick();
                double dx=op==Opcode.YSHOW?0:displacements[index++];
                double dy=op==Opcode.XSHOW?0:displacements[index++];
                var origin=graphics.currentPoint();
                showText(unit,depth);
                graphics.move(origin.x()+dx,origin.y()+dy);
            }
        }
        void spacedText(String text,double ax,double ay,int character,double cx,double cy,int depth){
            graphics.requireCurrent();
            for(String unit:textUnits(text)){
                tick();showText(unit,depth);
                int code=cidCallback!=null&&currentFont==cidCallback.font()?cidCallback.code():textCode(unit);
                graphics.relativeMove(ax+(code==character?cx:0),ay+(code==character?cy:0));
            }
        }
        void paintTextOutline(GraphicsModel.Point advance,List<GraphicsModel.Segment> outline,int depth){
                    var origin=graphics.currentPoint();
                    var m=matrix(currentFont.get("FontMatrix"));
                    graphics.save();
                    try {
                        graphics.concat(new GraphicsModel.Matrix(1,0,0,1,origin.x(),origin.y()));
                        graphics.concat(m);graphics.clear();
                        for(var segment:outline) {
                            tick();
                            switch(segment) {
                                case GraphicsModel.Move(var p) -> graphics.move(p.x(),p.y());
                                case GraphicsModel.Line(var p) -> graphics.line(p.x(),p.y());
                                case GraphicsModel.Curve(var a,var b,var p) -> graphics.curve(a.x(),a.y(),b.x(),b.y(),p.x(),p.y());
                                case GraphicsModel.Close ignored -> graphics.close();
                            }
                        }
                        if(graphics.patternSpace())paintCurrent(GraphicsModel.Paint.FILL,depth);
                        else graphics.paint(GraphicsModel.Paint.FILL,true);
                    } finally {graphics.restore();}
                    advanceText(origin,m,advance);
                }

        final long[] operatorCounts=Boolean.getBoolean("postscript.operatorCounts")?new long[Opcode.values().length]:null;
        final int opcodeCount=Opcode.values().length;
        final long[] operatorPairs=Boolean.getBoolean("postscript.operatorPairs")?new long[opcodeCount*opcodeCount]:null;
        int previousOpcode=-1;
        final long[] boundPairs=operatorPairs==null?null:new long[opcodeCount*opcodeCount];
        boolean paintingPattern;
        boolean uncoloredPattern;
        private void popDeviceColor(GraphicsState.Space space){
            switch(space){
                case DeviceGray -> graphics.gray(stack.popNumber());
                case DeviceRGB -> {double b=stack.popNumber(),g=stack.popNumber(),r=stack.popNumber();graphics.rgb(r,g,b);}
                case DeviceCMYK -> {double k=stack.popNumber(),y=stack.popNumber(),m=stack.popNumber(),c=stack.popNumber();graphics.cmyk(c,m,y,k);}
            }
        }
        void selectPattern(Object value){
            if(paintingPattern)throw error("unsupported: recursive pattern");
            if(!(value instanceof Dictionary d)||!d.containsKey("PatternMatrix"))throw error("typecheck");
            if(integer(d.get("PatternType"))==2){
                graphics.setPatternSpace(null);
                graphics.setPattern(new PatternPaint(d,matrix(d.get("PatternMatrix")),false));
                return;
            }
            int paintType=integer(d.get("PaintType"));var base=graphics.patternBase();
            if(paintType==2){
                if(base==null&&!graphics.patternSpace())base=graphics.space();
                if(base==null)throw error("rangecheck: uncolored pattern requires a base color space");
                popDeviceColor(base);
                graphics.setPatternSpace(base);
            }else if(paintType!=1||base!=null)throw error("rangecheck: pattern paint type");
            graphics.setPattern(new PatternPaint(d,matrix(d.get("PatternMatrix")),paintType==2));
        }
        void checkColorChange(){if(uncoloredPattern)throw error("invalidaccess");}
        void paintPattern(List<GraphicsModel.Segment> target,GraphicsModel.Paint paint,int depth){
            if(paintingPattern)throw error("unsupported: recursive pattern");
            var pattern=graphics.pattern();
            if(pattern==null)throw error("undefinedresult: pattern not selected");
            if(paint==GraphicsModel.Paint.STROKE){
                if(clipResolver==null)throw error("unsupported: pattern stroke requires outline provider");
                var stroke=new GraphicsModel.Drawing(target,paint,graphics.color(),graphics.width(),graphics.matrix(),graphics.miterLimit(),graphics.lineCap(),graphics.lineJoin(),graphics.dash(),graphics.dashOffset());
                target=clipResolver.stroke(stroke,Math.min(limit,100000));paint=GraphicsModel.Paint.FILL;
            }
            if(target.isEmpty())return;
            var d=pattern.definition();
            if(integer(d.get("PatternType"))==2){
                var checkpoint=graphics.checkpoint();
                try{
                    graphics.clipPath(target,paint==GraphicsModel.Paint.EVEN_ODD_FILL);
                    graphics.clearPattern();
                    graphics.setMatrix(pattern.matrix());
                    if(!(d.get("Shading") instanceof Dictionary shading))throw error("typecheck");
                    readable(shading);
                    shade(shading);
                }finally{graphics.restoreCheckpoint(checkpoint);}
                return;
            }
            double[] box=numberArray(d.get("BBox"),4);
            if(box[2]<=box[0]||box[3]<=box[1])throw error("rangecheck");
            double sx=Math.abs(number(d.get("XStep"))),sy=Math.abs(number(d.get("YStep")));
            var saved=graphics.checkpoint();var savedFont=selection();var userFontStack=new ArrayList<>(savedFonts);
            try{
                var bounds=graphics.pageBounds(target);if(!Double.isFinite(bounds[0]))return;
                var clipBounds=graphics.clipBounds();bounds[0]=Math.max(bounds[0],clipBounds[0]);bounds[1]=Math.max(bounds[1],clipBounds[1]);bounds[2]=Math.min(bounds[2],clipBounds[2]);bounds[3]=Math.min(bounds[3],clipBounds[3]);
                if(bounds[0]>=bounds[2]||bounds[1]>=bounds[3])return;
                graphics.clipPath(target,paint==GraphicsModel.Paint.EVEN_ODD_FILL);
                graphics.setMatrix(pattern.matrix());var inv=graphics.inverseMatrix();var cover=ShadingPainter.transformedBounds(bounds,inv);
                double firstX=Math.floor((cover[0]-box[2])/sx)+1,lastX=Math.ceil((cover[2]-box[0])/sx)-1;
                double firstY=Math.floor((cover[1]-box[3])/sy)+1,lastY=Math.ceil((cover[3]-box[1])/sy)-1;
                double nx=lastX-firstX+1,ny=lastY-firstY+1;
                if(nx<=0||ny<=0)return;
                if(!Double.isFinite(nx*ny)||nx*ny>Math.min(limit,4096)||Math.abs(firstX)>1e12||Math.abs(lastX)>1e12||Math.abs(firstY)>1e12||Math.abs(lastY)>1e12)throw error("limitcheck: tiles");
                var tileCheckpoint=graphics.checkpoint();var proc=procedure(d.get("PaintProc"));
                paintingPattern=true;uncoloredPattern=pattern.uncolored();
                for(int y=0;y<(int)ny;y++)for(int x=0;x<(int)nx;x++){
                    tick();graphics.restoreCheckpoint(tileCheckpoint);restoreSelection(savedFont);savedFonts.clear();savedFonts.addAll(userFontStack);
                    graphics.clearPattern();
                    // The saved underlying device space retains all original components.
                    graphics.setMatrix(pattern.matrix().concat(new GraphicsModel.Matrix(1,0,0,1,(firstX+x)*sx,(firstY+y)*sy)));
                    graphics.tileClip(new double[]{box[0],box[1],box[2]-box[0],box[3]-box[1]},uncoloredPattern);
                    push(d);runProcedure(proc,depth+1);
                }
            }finally{paintingPattern=false;uncoloredPattern=false;graphics.restoreCheckpoint(saved);restoreSelection(savedFont);savedFonts.clear();savedFonts.addAll(userFontStack);}
        }
        void paintCurrent(GraphicsModel.Paint paint,int depth){
            if(glyphPath!=null){
                glyphPath.capture(graphics.currentPath(),paint);
                graphics.clear();
            }else if(!graphics.patternSpace())graphics.paint(paint);
            else {paintPattern(graphics.currentPath(),paint,depth);graphics.clear();}
        }
        private void paintRectangles(GraphicsModel.Paint paint,int depth){
            GraphicsModel.Matrix pen=null;
            if(paint==GraphicsModel.Paint.STROKE&&!stack.isEmpty()){
                Object top=ExecutionOverride.data(stack.peek());
                if((top instanceof List<?>||top instanceof Procedure)&&arrayItems(top).size()==6)
                    pen=matrix(pop());
            }
            // PLRM §8.2, rectstroke. Build the path with the original CTM.
            var segments=graphics.rectangles(rectangleOperands());
            var original=graphics.matrix();
            try{
                if(pen!=null)graphics.concat(pen);
                if(glyphPath!=null)glyphPath.capture(segments,paint);
                else if(graphics.patternSpace())paintPattern(segments,paint,depth);
                else graphics.rectPaint(segments,paint);
            }finally{if(pen!=null)graphics.setMatrix(original);}
        }
        private Opcode pathOpcode(Object value){
            Opcode op=value instanceof Opcode o?o:value instanceof Name n?Opcode.BY_NAME.get(n.text()):value instanceof Command c?c.opcode():null;
            if(op==null)throw error("typecheck: user path operator");
            return switch(op){case SETBBOX,MOVETO,RMOVETO,LINETO,RLINETO,CURVETO,RCURVETO,ARC,ARCN,ARCT,CLOSEPATH,UCACHE->op;default->throw error("typecheck: user path operator");};
        }
        private int pathArity(Opcode op){return switch(op){case SETBBOX->4;case MOVETO,RMOVETO,LINETO,RLINETO->2;case CURVETO,RCURVETO->6;case ARC,ARCN,ARCT->5;case CLOSEPATH,UCACHE->0;default->throw error("typecheck");};}
        private void userPathOperator(Opcode op,List<Double> args){
            if(args.size()!=pathArity(op))throw error("typecheck: user path operands");
            switch(op){
                case SETBBOX->graphics.setBounds(args.get(0),args.get(1),args.get(2),args.get(3));
                case MOVETO->graphics.move(args.get(0),args.get(1));
                case RMOVETO->graphics.relativeMove(args.get(0),args.get(1));
                case LINETO->graphics.line(args.get(0),args.get(1));
                case RLINETO->graphics.relativeLine(args.get(0),args.get(1));
                case CURVETO->graphics.curve(args.get(0),args.get(1),args.get(2),args.get(3),args.get(4),args.get(5));
                case RCURVETO->graphics.relativeCurve(args.get(0),args.get(1),args.get(2),args.get(3),args.get(4),args.get(5));
                case ARC,ARCN->graphics.arc(args.get(0),args.get(1),args.get(2),args.get(3),args.get(4),op==Opcode.ARCN,remaining);
                case ARCT->graphics.tangentArc(args.get(0),args.get(1),args.get(2),args.get(3),args.get(4));
                case CLOSEPATH->graphics.close();
                case UCACHE->{/* marker: path is eligible for caching, rendering remains identical */}
                default->throw error("typecheck: user path operator");
            }
        }
        // PLRM §4.6.4: round the translation in device space during construction only.
        // Both callers restore the caller's CTM on exit.
        private void userPathMatrix(){
            var m=toDevice(graphics.matrix());
            double x=Math.floor(m.e()+.5),y=Math.floor(m.f()+.5);
            if(PsNumbers.equal(m.e(),x)&&PsNumbers.equal(m.f(),y))return;
            var rounded=new GraphicsModel.Matrix(m.a(),m.b(),m.c(),m.d(),x,y);
            graphics.setMatrix(rasterDevice==null?rounded:rasterDevice.transform().inverse().concat(rounded));
        }
        private enum PathHeader {
            START, CACHE, BODY;
            PathHeader accept(Opcode op){
                if(this==START&&op==Opcode.UCACHE)return CACHE;
                if(this!=BODY&&op==Opcode.SETBBOX)return BODY;
                if(this==BODY&&op!=Opcode.UCACHE&&op!=Opcode.SETBBOX)return BODY;
                throw error("typecheck: user path header");
            }
        }
        void parseUserPath(Object value){
            userPathMatrix();
            PathHeader header=PathHeader.START;
            readable(value);List<?> list=value instanceof Procedure p?p.body():value instanceof List<?> a?a:null;if(list==null)throw error("typecheck: user path");
            if(list.size()==2&&list.getFirst() instanceof List<?> nums&&(list.getLast() instanceof String||list.getLast() instanceof PsString)){
                readable(nums);String codes=textOperand(list.getLast());
                Opcode[] opcodes={Opcode.SETBBOX,Opcode.MOVETO,Opcode.RMOVETO,Opcode.LINETO,Opcode.RLINETO,Opcode.CURVETO,Opcode.RCURVETO,Opcode.ARC,Opcode.ARCN,Opcode.ARCT,Opcode.CLOSEPATH,Opcode.UCACHE};
                int numeric=0,repeat=0;
                for(int at=0;at<codes.length();at++){
                    tick();int code=codes.charAt(at);if(code>=32){if(repeat!=0||code==32)throw error("typecheck: user path repeat");repeat=code-32;continue;}
                    if(code>=opcodes.length)throw error("typecheck: user path code");var op=opcodes[code];
                    if(repeat==0)repeat=1;
                    for(int i=0;i<repeat;i++){tick();header=header.accept(op);var args=new ArrayList<Double>();for(int j=0;j<pathArity(op);j++){if(numeric>=nums.size())throw error("typecheck: user path numbers");args.add(number(nums.get(numeric++)));}userPathOperator(op,args);}
                    repeat=0;
                }
                if(header!=PathHeader.BODY||numeric!=nums.size()||repeat!=0)throw error("typecheck: user path numbers");return;
            }
            var args=new ArrayList<Double>();for(Object item:list){tick();if(PsNumbers.numeric(item)){if(args.size()>=6)throw error("typecheck: user path operands");args.add(number(item));}
                else {var op=pathOpcode(item);header=header.accept(op);userPathOperator(op,args);args.clear();}}
            if(header!=PathHeader.BODY||!args.isEmpty())throw error("typecheck: user path operands");
        }
        List<GraphicsModel.Segment> userPath(Object value){
            readable(value);var key=pathCacheKey(value);
            if(key!=null){var cached=userPathCache.get(key);if(cached!=null)return cached.segments();}
            var saved=graphics.snapshot();List<GraphicsModel.Segment> path;
            try{graphics.clear();parseUserPath(value);path=graphics.currentPath();}finally{graphics.apply(saved);}
            long bytes=64L+64L*path.size();
            if(key!=null){for(Object item:key.definition()){bytes+=item instanceof List<?> list?32L*list.size():item instanceof String str?2L*str.length():32;}}
            if(key!=null&&bytes<=userPathItem&&bytes<=userPathMax){trimPathCache((int)bytes);userPathCache.put(key,new CachedPath(List.copyOf(path),(int)bytes));userPathBytes+=(int)bytes;}
            return path;
        }
        private static void exportPoint(List<Object> values,GraphicsModel.Matrix matrix,GraphicsModel.Point point){
            var q=matrix.apply(point.x(),point.y());
            values.add(q.x());
            values.add(q.y());
        }
        Object exportUserPath(boolean cache){
            graphics.checkPathAccess();
            var path=graphics.normalizedPath();var bounds=graphics.userPathBounds(path);var m=graphics.inverseMatrix();var values=new ArrayList<Object>();
            if(cache)values.add(Opcode.UCACHE);
            for(double d:bounds)values.add(d);values.add(Opcode.SETBBOX);
            for(var segment:path){tick();switch(segment){
                case GraphicsModel.Move(var p)->{exportPoint(values,m,p);values.add(Opcode.MOVETO);}
                case GraphicsModel.Line(var p)->{exportPoint(values,m,p);values.add(Opcode.LINETO);}
                case GraphicsModel.Curve(var a,var b,var p)->{exportPoint(values,m,a);exportPoint(values,m,b);exportPoint(values,m,p);values.add(Opcode.CURVETO);}
                case GraphicsModel.Close ignored->values.add(Opcode.CLOSEPATH);
            }}
            if(values.size()>limit)throw error("limitcheck: user path export");
            return allocated(new Procedure(values));
        }
        List<GraphicsModel.Segment> strokeOutline(List<GraphicsModel.Segment> path){
            var provider=clipResolver==null?new PortablePathResolver():clipResolver;
            return provider.strokeBoundary(new GraphicsModel.Drawing(path,GraphicsModel.Paint.STROKE,graphics.color(),graphics.width(),graphics.matrix(),graphics.miterLimit(),graphics.lineCap(),graphics.lineJoin(),graphics.dash(),graphics.dashOffset()),Math.min(limit,4096));
        }
        boolean hit(List<GraphicsModel.Segment> path,boolean evenOdd,Object region){
            if(PsNumbers.numeric(region)){
                double y=number(region);
                double x=stack.popNumber();return PathHitTest.contains(path,graphics.matrix().apply(x,y),evenOdd,this::tick);
            }
            var other=userPath(region);if(other.isEmpty()||path.isEmpty())return false;
            var provider=clipResolver==null?new PortablePathResolver():clipResolver;
            // Both paths retain their page-space geometry. The query region is nonzero winding.
            var bounds=graphics.pageBounds(path);if(bounds[0]>=bounds[2]||bounds[1]>=bounds[3])return false;
            var box=List.<GraphicsModel.Segment>of(new GraphicsModel.Move(new GraphicsModel.Point(bounds[0],bounds[1])),new GraphicsModel.Line(new GraphicsModel.Point(bounds[2],bounds[1])),new GraphicsModel.Line(new GraphicsModel.Point(bounds[2],bounds[3])),new GraphicsModel.Line(new GraphicsModel.Point(bounds[0],bounds[3])),new GraphicsModel.Close());
            return !provider.resolve(new GraphicsModel.Clip(path,evenOdd,new GraphicsModel.Clip(other,false,null)),box,Math.min(limit,4096)).isEmpty();
        }
        void executeForm(Dictionary form,int depth){
            if(integer(form.get("FormType"))!=1)throw error("rangecheck: form type");
            var box=numberArray(form.get("BBox"),4);if(box[2]<box[0]||box[3]<box[1])throw error("rangecheck");
            var m=matrix(form.get("Matrix"));var saved=graphics.checkpoint();var font=selection();var fonts=new ArrayList<>(savedFonts);
            boolean previous=paintingPattern;
            try{graphics.concat(m);graphics.rectClip(new double[]{box[0],box[1],box[2]-box[0],box[3]-box[1]});graphics.clear();paintingPattern=true;push(form);runProcedure(procedure(form.get("PaintProc")),depth+1);}
            finally{paintingPattern=previous;graphics.restoreCheckpoint(saved);restoreSelection(font);savedFonts.clear();savedFonts.addAll(fonts);}
        }
        void shade(Dictionary d){
            if(paintingPattern&&uncoloredPattern)throw error("invalidaccess");
            int type=integer(d.get("ShadingType"));
            if(type<1||type>7)throw error("unsupported shading type");
            Object spaceValue=d.get("ColorSpace");
            if(spaceValue instanceof List<?> array&&array.size()==1){readable(array);spaceValue=array.getFirst();}
            if(!(spaceValue instanceof Name name))throw error("typecheck");
            GraphicsState.Space space;try{space=GraphicsState.Space.valueOf(name.text());}catch(IllegalArgumentException ex){throw error("rangecheck: shading color space");}
            int components=switch(space){case DeviceGray->1;case DeviceRGB->3;case DeviceCMYK->4;};
            if(type>=4){
                var fn=d.containsKey("Function")?shadingFunction(d.get("Function"),components,1,0):null;
                int values=fn==null?components:1;
                if(type>=6)patchShade(d,type,space,values,fn);
                else meshShade(d,type,space,values,fn);
                return;
            }
            var function=shadingFunction(d.get("Function"),components,type==1?2:1,0);
            double[] domain=d.containsKey("Domain")?numberArray(d.get("Domain"),type==1?4:2):type==1?new double[]{0,1,0,1}:new double[]{0,1};
            for(int k=0;k<domain.length;k+=2)if(domain[k]>=domain[k+1])throw error("rangecheck");
            boolean[] extend={false,false};
            if(d.containsKey("Extend")){if(!(d.get("Extend") instanceof List<?> list)||list.size()!=2)throw error("typecheck");extend[0]=bool(list.get(0));extend[1]=bool(list.get(1));}
            double[] coords=type==1?new double[0]:numberArray(d.get("Coords"),type==2?4:6);
            var saved=graphics.checkpoint();
            try{
                prepareShading(d);
                var bounds=graphics.clipBounds();
                if(bounds[0]>=bounds[2]||bounds[1]>=bounds[3])return;
                if(type==1){
                    var matrix=d.containsKey("Matrix")?matrix(d.get("Matrix")):GraphicsModel.Matrix.identity();
                    var combined=graphics.matrix().concat(matrix);
                    double det=combined.a()*combined.d()-combined.b()*combined.c();
                    if(det==0||!Double.isFinite(det))throw error("undefinedresult: shading matrix");
                    graphics.shade(new ContinuousShading(type,space.name(),List.of(),boxed(domain),false,false,function,combined,cmykTransform));return;
                }
                if(type==2&&PsNumbers.equal(coords[0],coords[2])&&PsNumbers.equal(coords[1],coords[3])||type==3&&(coords[2]<0||coords[5]<0||PsNumbers.equal(coords[0],coords[3])&&PsNumbers.equal(coords[1],coords[4])&&PsNumbers.equal(coords[2],coords[5])))throw error("rangecheck");
                graphics.shade(new ContinuousShading(type,space.name(),boxed(coords),boxed(domain),extend[0],extend[1],function,graphics.matrix(),cmykTransform));
            }finally{graphics.restoreCheckpoint(saved);}
        }
        private static void validateMeshPrecision(int coordinate,int component,int flag,boolean flagged,String kind){
            if(!validSampleBits(coordinate)&&coordinate!=24&&coordinate!=32||
                    !validSampleBits(component)||flagged&&flag!=2&&flag!=4&&flag!=8)
                throw error("rangecheck: "+kind+" precision");
        }
        private static boolean validSampleBits(int bits){
            return switch(bits){case 1,2,4,8,12,16 -> true;default -> false;};
        }
        private byte[] meshData(Object source,String kind,String sourceLabel){
            int maximum=Math.min(maxImageSamples,limit);
            if(isFile(source)){
                var data=new java.io.ByteArrayOutputStream();
                for(int b;(b=readFile(source))>=0;){
                    tick();
                    if(data.size()>=maximum)throw error("limitcheck: "+kind+" data");
                    data.write(b);
                }
                return data.toByteArray();
            }
            if(!(source instanceof PsString||source instanceof String))throw error("typecheck: "+sourceLabel);
            String text=textOperand(source);
            if(text.length()>maximum)throw error("limitcheck: "+kind+" data");
            byte[] data=new byte[text.length()];
            for(int i=0;i<data.length;i++){tick();data[i]=(byte)text.charAt(i);}
            return data;
        }
        void patchShade(Dictionary d,int type,GraphicsState.Space space,int values,ContinuousShading.Function fn){
            int points=type==6?12:16;
            Object source=d.get("DataSource");List<?> array=source instanceof List<?> list?list:null;
            byte[] binary=null;int bc=0,bv=0,bf=0;double[] decode=null;
            if(array!=null)readable(array);
            else{
                bc=integer(d.get("BitsPerCoordinate"));bv=integer(d.get("BitsPerComponent"));bf=integer(d.get("BitsPerFlag"));
                validateMeshPrecision(bc,bv,bf,true,"patch");
                decode=numberArray(d.get("Decode"),4+2*values);
                binary=meshData(source,"patch","patch source");
            }
            var patches=new ArrayList<PatchShading.Patch>();long at=0, end=array!=null?array.size():(long)binary.length*8;
            while(at<end){
                tick();if(patches.size()>=Math.min(limit,4096))throw error("limitcheck: patch count");
                if(array==null&&end-at<bf)throw error("rangecheck: patch flag");
                int flag=array!=null?integer(array.get((int)at++)):(int)meshBits(binary,at,bf);
                if(array==null)at+=bf;
                if(flag<0||flag>3||flag!=0&&patches.isEmpty())throw error("rangecheck: patch flag");
                var control=new ArrayList<GraphicsModel.Point>();var colors=new ArrayList<List<Double>>();
                if(flag!=0){
                    var last=patches.getLast();
                    for(int i=0;i<4;i++)control.add(last.points().get((flag*3+i)%12));
                    colors.add(last.colors().get(flag));colors.add(last.colors().get((flag+1)%4));
                }
                long needed=array!=null?2L*(points-control.size())+(4L-colors.size())*values:2L*bc*(points-control.size())+(4L-colors.size())*values*bv;
                if(needed>end-at)throw error("rangecheck: incomplete patch");
                while(control.size()<points){
                    tick();double x,y;
                    if(array!=null){x=number(array.get((int)at++));y=number(array.get((int)at++));}
                    else{x=meshDecode(meshBits(binary,at,bc),bc,decode[0],decode[1]);at+=bc;y=meshDecode(meshBits(binary,at,bc),bc,decode[2],decode[3]);at+=bc;}
                    control.add(new GraphicsModel.Point(x,y));
                }
                while(colors.size()<4){
                    var channels=new ArrayList<Double>();for(int j=0;j<values;j++){
                        double v;if(array!=null)v=number(array.get((int)at++));else{v=meshDecode(meshBits(binary,at,bv),bv,decode[4+2*j],decode[5+2*j]);at+=bv;}
                        channels.add(fn==null?Math.clamp(v,0,1):v);
                    }colors.add(channels);
                }
                if(array==null)at=(at+7)&~7L;
                patches.add(new PatchShading.Patch(control,colors));
            }
            if(patches.isEmpty())return;
            var saved=graphics.checkpoint();
            try{
                prepareShading(d);
                graphics.shade(new PatchShading(type,space.name(),patches,fn,graphics.matrix(),cmykTransform));
            }finally{graphics.restoreCheckpoint(saved);}
        }
        private void prepareShading(Dictionary d){
            graphics.clearPattern();
            if(!d.containsKey("BBox"))return;
            double[] b=numberArray(d.get("BBox"),4);
            if(b[2]<b[0]||b[3]<b[1])throw error("rangecheck");
            graphics.rectClip(new double[]{b[0],b[1],b[2]-b[0],b[3]-b[1]});
        }
        record MeshPoint(int flag,MeshShading.Vertex vertex){}
        void meshShade(Dictionary d,int type,GraphicsState.Space space,int values,ContinuousShading.Function fn){
            var input=new ArrayList<MeshPoint>();Object source=d.get("DataSource");
            int max=Math.min(limit,100000);
            if(source instanceof List<?> list){
                readable(list);int stride=(type==4?3:2)+values;
                if(list.size()%stride!=0||list.size()/stride>max)throw error("rangecheck: mesh vertices");
                for(int i=0;i<list.size();){
                    tick();int flag=type==4?integer(list.get(i++)):0;
                    double x=number(list.get(i++)),y=number(list.get(i++));
                    var channels=new ArrayList<Double>();for(int j=0;j<values;j++){double v=number(list.get(i++));channels.add(fn==null?Math.clamp(v,0,1):v);}
                    input.add(new MeshPoint(flag,new MeshShading.Vertex(x,y,channels)));
                }
            }else{
                int bc=integer(d.get("BitsPerCoordinate")),bv=integer(d.get("BitsPerComponent")),bf=type==4?integer(d.get("BitsPerFlag")):0;
                validateMeshPrecision(bc,bv,bf,type==4,"mesh");
                double[] decode=numberArray(d.get("Decode"),4+2*values);
                byte[] bytes=meshData(source,"mesh","mesh data source");
                int stride=(bf+2*bc+values*bv+7)/8;
                if(bytes.length%stride!=0||bytes.length/stride>max)throw error("rangecheck: mesh data length");
                for(int at=0;at<bytes.length;at+=stride){
                    tick();long offset=(long)at*8;int flag=type==4?(int)meshBits(bytes,offset,bf):0;offset+=bf;
                    double x=meshDecode(meshBits(bytes,offset,bc),bc,decode[0],decode[1]);offset+=bc;
                    double y=meshDecode(meshBits(bytes,offset,bc),bc,decode[2],decode[3]);offset+=bc;
                    var channels=new ArrayList<Double>();for(int j=0;j<values;j++){double v=meshDecode(meshBits(bytes,offset,bv),bv,decode[4+2*j],decode[5+2*j]);channels.add(fn==null?Math.clamp(v,0,1):v);offset+=bv;}
                    input.add(new MeshPoint(flag,new MeshShading.Vertex(x,y,channels)));
                }
            }
            var triangles=new ArrayList<MeshShading.Triangle>();
            if(type==4){
                MeshShading.Vertex a=null,b=null,c=null;
                for(int i=0;i<input.size();){
                    tick();var point=input.get(i++);
                    if(point.flag()==0){
                        if(i+1>=input.size())throw error("rangecheck: incomplete mesh triangle");
                        a=point.vertex();b=input.get(i++).vertex();c=input.get(i++).vertex();
                    }else if(a!=null&&point.flag()==1){a=b;b=c;c=point.vertex();}
                    else if(a!=null&&point.flag()==2){b=c;c=point.vertex();}
                    else throw error("rangecheck: mesh flag");
                    triangles.add(new MeshShading.Triangle(a,b,c));
                }
            }else{
                int columns=integer(d.get("VerticesPerRow"));
                if(columns<2||input.size()%columns!=0||input.size()/columns<2)throw error("rangecheck: mesh rows");
                for(int j=0;j<input.size()/columns-1;j++)for(int i=0;i<columns-1;i++){
                    tick();int n=j*columns+i;var a=input.get(n).vertex();var b=input.get(n+1).vertex();var c=input.get(n+columns).vertex();var e=input.get(n+columns+1).vertex();
                    if(triangles.size()>max-2)throw error("limitcheck: mesh triangles");
                    triangles.add(new MeshShading.Triangle(a,b,c));triangles.add(new MeshShading.Triangle(b,c,e));
                }
            }
            if(triangles.isEmpty())return;
            var saved=graphics.checkpoint();
            try{
                prepareShading(d);
                graphics.shade(new MeshShading(space.name(),triangles,fn,graphics.matrix(),cmykTransform));
            }finally{graphics.restoreCheckpoint(saved);}
        }
        long meshBits(byte[] data,long offset,int count){
            long v=0;for(int i=0;i<count;i++){long pos=offset+i;v=(v<<1)|((data[(int)(pos>>>3)]>>>(7-(int)(pos&7)))&1);}return v;
        }
        double meshDecode(long value,int bits,double lo,double hi){return finite(lo+(hi-lo)*value/(double)((1L<<bits)-1));}
        List<Double> boxed(double[] values){var result=new ArrayList<Double>(values.length);for(double v:values)result.add(v);return List.copyOf(result);}
        ContinuousShading.Function shadingFunction(Object value,int components,int inputs,int depth){
            tick();if(depth>8)throw error("limitcheck: shading function nesting");
            if(value instanceof List<?> list){
                if(depth!=0||list.size()!=components)throw error("rangecheck: function channels");
                var channels=new ArrayList<ContinuousShading.Function>();
                for(var entry:list){
                    if(!(entry instanceof Dictionary))throw error("typecheck");
                    var channel=shadingFunction(entry,1,inputs,depth+1);
                    if(!channels.isEmpty()&&!channel.domain().equals(channels.getFirst().domain()))throw error("rangecheck: function channel domains");
                    channels.add(channel);
                }
                return new ContinuousShading.Channels(channels.getFirst().domain(),channels);
            }
            if(!(value instanceof Dictionary d))throw error("typecheck");
            int type=integer(d.get("FunctionType"));
            double[] domain=numberArray(d.get("Domain"),inputs*2);
            for(int i=0;i<domain.length;i+=2)if(domain[i]>=domain[i+1])throw error("rangecheck");
            double[] range=d.containsKey("Range")?numberArray(d.get("Range"),components*2):new double[0];
            for(int i=0;i<range.length;i+=2)if(range[i]>range[i+1])throw error("rangecheck");
            if(type==0){
                if(range.length==0)throw error("rangecheck: sampled function range");
                double[] sizes=numberArray(d.get("Size"),inputs);
                int n=integer(sizes[0]),m=inputs==2?integer(sizes[1]):1,bits=integer(d.get("BitsPerSample"));
                if(n<1||n>65536||m<1||m>65536||!ContinuousShading.samplePrecision(bits))throw error("rangecheck");
                if(integer(d.getOrDefault("Order",1.0))!=1)throw error("unsupported: sampled function order");
                double[] encode=d.containsKey("Encode")?numberArray(d.get("Encode"),inputs*2):inputs==1?new double[]{0,n-1}:new double[]{0,n-1,0,m-1};
                double[] decode=d.containsKey("Decode")?numberArray(d.get("Decode"),components*2):range;
                long length=((long)n*m*components*bits+7)/8;
                if(length>maxImageSamples||length>limit)throw error("limitcheck: function samples");
                Object source=d.get("DataSource");if(!(source instanceof String||source instanceof PsString||isFile(source)))throw error("typecheck: function data source");
                byte[] data=new byte[(int)length];new ImageInput(source,depth).copy8(data);
                return inputs==1?new ContinuousShading.Sampled(boxed(domain),boxed(range),n,bits,boxed(encode),boxed(decode),data):new ContinuousShading.SampledGrid(boxed(domain),boxed(range),n,m,bits,boxed(encode),boxed(decode),data);
            }
            if(type==4){
                if(range.length==0)throw error("rangecheck: calculator range");
                return new CalculatorFunction(boxed(domain),boxed(range),calculatorBlock(procedure(d.get("Function")),0,new int[]{0}));
            }
            if(inputs!=1)throw error("unsupported: multidimensional shading function");
            if(type==2){
                double[] c0=d.containsKey("C0")?numberArray(d.get("C0"),components):new double[]{0};
                double[] c1=d.containsKey("C1")?numberArray(d.get("C1"),components):new double[]{1};
                double n=number(d.get("N"));
                if(c0.length!=components||c1.length!=components||n<=0||domain[0]<0&&!PsNumbers.integral(n)||!Double.isFinite(Math.pow(domain[0],n))||!Double.isFinite(Math.pow(domain[1],n)))throw error("rangecheck");
                return new ContinuousShading.Exponential(boxed(domain),boxed(range),boxed(c0),boxed(c1),n);
            }
            if(type==3){
                if(!(d.get("Functions") instanceof List<?> functions)||functions.isEmpty()||functions.size()>64)throw error("rangecheck");
                double[] bounds=numberArray(d.get("Bounds"),functions.size()-1),encode=numberArray(d.get("Encode"),2*functions.size());
                double previous=domain[0];for(double b:bounds){if(b<=previous||b>=domain[1])throw error("rangecheck");previous=b;}
                var parsed=new ArrayList<ContinuousShading.Function>();for(var child:functions)parsed.add(shadingFunction(child,components,inputs,depth+1));
                return new ContinuousShading.Stitching(boxed(domain),boxed(range),parsed,boxed(bounds),boxed(encode));
            }
            throw error("unsupported shading function: "+type);
        }
        ToneMapping tone(Procedure proc,boolean signed){
            var block=calculatorBlock(proc,0,new int[]{0},false,new HashMap<>());var function=new CalculatorFunction(List.of(0d,1d),List.of(signed?-1d:0d,1d),block);
            var samples=new double[257];for(int i=0;i<samples.length;i++){for(int j=0;j<function.estimate();j++)tick();samples[i]=function.component(i/256.0,0);}
            return new ToneMapping(proc,samples);
        }
        GraphicsState.ColorSetup.Screen screen(Object freq,Object angle,Object spot){
            double f=number(freq),a=number(angle);if(f<=0||!Double.isFinite(a))throw error("rangecheck: screen");
            var p=procedure(spot);readable(p);return new GraphicsState.ColorSetup.Screen(f,a,p);
        }
        private void sampleSpot(GraphicsState.ColorSetup.Screen screen,int depth){
            // Resolve cell boundary ties inside the half-open spot domain. Continuous
            // tone output retains the original spot procedure for currentscreen.
            int side=Math.clamp(Math.round(72*(rasterDevice==null?1:rasterDevice.pixelsPerPoint())/screen.frequency()),1,64);
            for(int y=0;y<side;y++)for(int x=0;x<side;x++){
                tick();int before=stack.size();
                push(2d*x/side-1+0.0005);push(1-2d*y/side-0.001);
                runProcedure(screen.spot(),depth+1);
                if(stack.size()!=before+1)throw error("rangecheck: spot function");
                stack.popNumber();
            }
        }
        List<GraphicsState.ColorSetup.Screen> screens(){
            var values=graphics.colors().screens;if(!values.isEmpty())return values;
            var spot=new Procedure(List.of(Command.of("pop"),Command.of("pop"),0d));
            var screen=new GraphicsState.ColorSetup.Screen(60,0,spot);return List.of(screen,screen,screen,screen);
        }
        Dictionary halftone(){
            Object value=graphics.colors().halftone;if(value instanceof Dictionary d)return d;
            var s=screens().getLast();var d=new Dictionary();d.put("HalftoneType",1d);d.put("Frequency",s.frequency());d.put("Angle",s.angle());d.put("SpotFunction",s.spot());return d;
        }
        void setHalftone(Dictionary d){
            readable(d);int type=integer(d.get("HalftoneType"));
            if(type==1){var s=screen(d.get("Frequency"),d.get("Angle"),d.get("SpotFunction"));graphics.colors().screens=List.of(s,s,s,s);}
            else if(type==3){
                int width=parameterInt(d.get("Width"),1,65535),height=parameterInt(d.get("Height"),1,65535);
                String thresholds=textOperand(d.get("Thresholds"));
                if((long)width*height!=thresholds.length()||thresholds.length()>limit)throw error("rangecheck: threshold dimensions");
                graphics.colors().threshold=new GraphicsModel.Threshold(width,height,thresholds);
                graphics.colors().screens=List.of();
            }
            else if(type==5){
                List<GraphicsState.ColorSetup.Screen> list=new ArrayList<>();Object fallback=d.get("Default");
                for(String name:List.of("Red","Green","Blue","Gray")){
                    Object value=d.getOrDefault(name,fallback);if(!(value instanceof Dictionary channel))throw error("typecheck");
                    readable(channel);if(integer(channel.get("HalftoneType"))!=1)throw error("rangecheck: halftone component");
                    list.add(screen(channel.get("Frequency"),channel.get("Angle"),channel.get("SpotFunction")));
                }graphics.colors().screens=List.copyOf(list);
            }else throw error("rangecheck: unsupported halftone type");
            if(type!=3)graphics.colors().threshold=null;graphics.colors().halftone=d;
        }
        CalculatorFunction.Block calculatorBlock(Procedure procedure,int depth,int[] count){
            return calculatorBlock(procedure,depth,count,false);
        }
        CalculatorFunction.Block calculatorBlock(Procedure procedure,int depth,int[] count,boolean pointAccess){
            return calculatorBlock(procedure,depth,count,pointAccess,null);
        }
        CalculatorFunction.Block calculatorBlock(Procedure procedure,int depth,int[] count,boolean pointAccess,
                                                  Map<String,CalculatorFunction.Table> tables){
            if(depth>8)throw error("limitcheck: calculator nesting");
            readable(procedure);var instructions=new ArrayList<CalculatorFunction.Instruction>();
            for(Object item:procedure.body()){
                tick();if(++count[0]>(tables==null?128:256))throw error("limitcheck: calculator instructions");
                if(PsNumbers.numeric(item))instructions.add(new CalculatorFunction.Literal(number(item)));
                else if(item instanceof Procedure p&&tables!=null&&p.body().size()>64&&p.body().size()<=4096
                        &&p.body().stream().allMatch(Double.class::isInstance)){
                    readable(p);
                    var samples=new ArrayList<Double>();
                    for(Object value:p.body()){tick();samples.add(number(value));}
                    instructions.add(new CalculatorFunction.Table(samples));
                }
                else if(item instanceof Procedure p)instructions.add(calculatorBlock(p,depth+1,count,pointAccess,tables));
                else if(pointAccess&&(item==Opcode.GET||item instanceof Command c&&c.text().equals("get")))
                    instructions.add(CalculatorFunction.PointAccess.GET);
                else if(tables!=null&&(item instanceof Command||item instanceof Opcode)){
                    String name=item instanceof Command command?command.text():((Opcode)item).text;
                    switch(name){
                        case "exec" -> {
                            if(instructions.isEmpty()||!(instructions.getLast() instanceof CalculatorFunction.Block nested))
                                throw error("unsupported: indirect calculator exec");
                            instructions.removeLast();
                            instructions.addAll(nested.instructions());
                        }
                        case "array" -> instructions.add(CalculatorFunction.ArrayOp.ARRAY);
                        case "get" -> instructions.add(CalculatorFunction.ArrayOp.GET);
                        case "put" -> instructions.add(CalculatorFunction.ArrayOp.PUT);
                        default -> {
                            if(item instanceof Command&&lookup(name) instanceof List<?> list){
                                readable(list);
                                var table=tables.get(name);
                                if(table==null){
                                    if(list.size()>4096||tables.size()>=4)throw error("limitcheck: tint tables");
                                    var samples=new ArrayList<Double>();
                                    for(Object value:list){tick();samples.add(number(value));}
                                    table=new CalculatorFunction.Table(samples);
                                    tables.put(name,table);
                                }
                                instructions.add(table);
                            }else instructions.add(CalculatorFunction.Operator.named(name));
                        }
                    }
                }
                else if(item instanceof Command command)instructions.add(CalculatorFunction.Operator.named(command.text()));
                else if(item instanceof Opcode op)instructions.add(CalculatorFunction.Operator.named(op.text));
                else throw error("typecheck: calculator token");
            }
            return new CalculatorFunction.Block(instructions);
        }
        double[] numberArray(Object value,int length){if(!(value instanceof List<?> list)||list.size()!=length)throw error("typecheck");readable(list);double[] result=new double[length];for(int j=0;j<length;j++)result[j]=number(list.get(j));return result;}
        record Tint(List<String> inks,CalculatorFunction function){}
        record ColorDefinition(List<?> source,String type,String alternate,int inputs,int high,double[] lookup,
                               Tint tint,Dictionary cie,ColorDefinition base){
            boolean usesCie(){return cie!=null||base!=null&&base.usesCie();}
            boolean deviceEquivalent(){
                if(base!=null)return base.deviceEquivalent();
                return cie==null&&(tint==null||!tint.inks().contains("All")&&!tint.inks().contains("None"));
            }
        }
        int colorComponents(String name){return switch(name){case "DeviceGray"->1;case "DeviceRGB"->3;case "DeviceCMYK"->4;default->throw error("rangecheck: alternate color space");};}
        String colorName(Object value){if(!(value instanceof Name n))throw error("typecheck: color space");return n.text();}
        String deviceName(Object value){
            if(value instanceof List<?> array&&array.size()==1){readable(array);value=array.getFirst();}
            return colorName(value);
        }
        // PLRM §4.8.4. A nested space is either an Indexed base or a tint's
        // alternative. Validate the family before descending so even a cyclic
        // PostScript array cannot recurse beyond Indexed -> tint -> CIE.
        private ColorDefinition nestedColor(Object value,boolean indexed){
            if(!(value instanceof List<?> array))return null;
            readable(array);
            if(array.size()<=1)return null;
            String name=colorName(array.getFirst());
            if(indexed&&(name.equals("Separation")||name.equals("DeviceN"))){
                if(languageLevel==LanguageLevel.LEVEL_2)throw error("undefined: Indexed base");
            }else if(!CIE_SPACES.contains(name))throw error("rangecheck: nested color space");
            return customColor(array);
        }
        private static final Set<String> CIE_SPACES=Set.of("CIEBasedA","CIEBasedABC","CIEBasedDEF","CIEBasedDEFG");

        private double[] indexedPalette(Object lookup,int high,int components,boolean cie){
            int length=(high+1)*components;
            if(lookup instanceof Procedure proc){
                readable(proc);
                int depth=executionFrames.size()+1;
                var palette=new double[length];
                for(int index=0;index<=high;index++){
                    tick();int before=stack.size();
                    push((double)index);runProcedure(proc,depth);
                    if(stack.size()!=before+components)throw error("rangecheck: palette components");
                    for(int i=components-1;i>=0;i--){
                        double value=stack.popNumber();
                        // CIE coordinates can be signed or larger than one.
                        palette[index*components+i]=cie?value:Math.clamp(value,0,1);
                    }
                }
                return palette;
            }
            String bytes=textOperand(lookup);
            if(bytes.length()<length||languageLevel!=LanguageLevel.COMPATIBILITY&&bytes.length()!=length)
                throw error("rangecheck: color lookup");
            var palette=new double[length];
            for(int i=0;i<length;i++){tick();palette[i]=(bytes.charAt(i)&255)/255d;}
            return palette;
        }

        private ColorDefinition tintSpace(List<?> a,String type){
            boolean separation=type.equals("Separation");
            if(a.size()!=4&&(separation||a.size()!=5))throw error("rangecheck");
            List<?> names;
            if(separation)names=List.of(a.get(1));
            else if(a.get(1) instanceof List<?> list){readable(list);names=list;}
            else throw error("typecheck: colorant names");
            if(names.isEmpty()||names.size()>32)throw error("rangecheck: colorant count");
            var inks=new ArrayList<String>();
            for(Object entry:names){
                var name=dictionaryKey(entry);
                if(inks.contains(name))throw error("rangecheck: duplicate colorant");
                if(!separation&&languageLevel!=LanguageLevel.COMPATIBILITY&&(name.equals("All")||name.equals("None")))
                    throw error("rangecheck: DeviceN colorant");
                inks.add(name);
            }
            CalculatorFunction.Block block;
            String alternate;
            ColorDefinition base=null;
            if(separation&&(inks.contains("All")||inks.contains("None"))){
                // Registration marks use the complement of the tint on a
                // composite display. Neither special name uses the caller's
                // alternate or executes the supplied tint procedure.
                alternate="DeviceGray";
                block=new CalculatorFunction.Block(List.of(new CalculatorFunction.Literal(1),
                        CalculatorFunction.Operator.EXCH,CalculatorFunction.Operator.SUB));
            }else{
                base=nestedColor(a.get(2),false);
                alternate=base==null?deviceName(a.get(2)):base.alternate();
                block=calculatorBlock(procedure(a.get(3)),0,new int[]{0},false,new HashMap<>());
            }
            int outputs=base==null?colorComponents(alternate):base.inputs();
            var domain=new ArrayList<Double>();
            var range=new ArrayList<Double>();
            for(int j=0;j<names.size();j++){domain.add(0d);domain.add(1d);}
            for(int j=0;j<outputs;j++){
                // The selected CIE space applies its own RangeA/ABC/DEF/DEFG.
                range.add(base==null?0d:-Double.MAX_VALUE);
                range.add(base==null?1d:Double.MAX_VALUE);
            }
            var tint=new Tint(List.copyOf(inks),new CalculatorFunction(domain,range,block));
            return new ColorDefinition(List.copyOf(a),type,alternate,names.size(),0,null,tint,null,base);
        }
        ColorDefinition customColor(List<?> a){
            String type=colorName(a.getFirst());
            if(!languageLevel.resource("ColorSpaceFamily",type))throw error("rangecheck");
            if(type.equals("Indexed")){
                if(a.size()!=4)throw error("rangecheck");
                var base=nestedColor(a.get(1),true);
                String alt=base==null?deviceName(a.get(1)):base.alternate();
                int n=base==null?colorComponents(alt):base.inputs();
                int high=parameterInt(a.get(2),0,4095);
                var lookup=indexedPalette(a.get(3),high,n,base!=null&&base.cie()!=null);
                return new ColorDefinition(List.copyOf(a),type,alt,1,high,lookup,null,null,base);
            }
            if(type.equals("Separation")||type.equals("DeviceN"))return tintSpace(a,type);
            if(CIE_SPACES.contains(type)){
                if(a.size()!=2||!(a.get(1) instanceof Dictionary d))throw error("typecheck: CIE color");
                readable(d);
                if(d.containsKey("BlackPoint"))blackPoint(d);
                int count=type.equals("CIEBasedA")?1:type.equals("CIEBasedDEFG")?4:3;
                return new ColorDefinition(List.copyOf(a),type,"DeviceRGB",count,0,null,null,d,null);
            }
            throw error("rangecheck: unsupported color space");
        }
        void alternateColor(String space,double[] components){
            switch(space){case "DeviceGray"->graphics.gray(components[0]);case "DeviceRGB"->graphics.rgb(components[0],components[1],components[2]);case "DeviceCMYK"->graphics.cmyk(components[0],components[1],components[2],components[3]);default->throw error("rangecheck");}
        }
        private IdentityHashMap<Procedure,SampleCache> imageFunctions;
        private final class SampleCache {
            final CalculatorFunction function;
            final double[] samples=new double[256];
            final boolean[] known=new boolean[256];
            SampleCache(Procedure procedure,double low,double high){
                function=new CalculatorFunction(List.of(low,high),List.of(-1e9,1e9),
                        calculatorBlock(procedure,0,new int[]{0},false,new HashMap<>()));
            }
            double decode(double x){
                int index=(int)Math.round(x*255);
                boolean exact=index>=0&&index<256&&Double.compare(x,index/255d)==0;
                if(exact&&known[index])return samples[index];
                for(int n=function.estimate();n>0;n--)tick();
                double result=function.component(x,0);
                if(exact){samples[index]=result;known[index]=true;}
                return result;
            }
        }
        double[] decodeCie(double[] value,Dictionary d,String rangeKey,String decodeKey){
            var range=d.containsKey(rangeKey)?numberArray(d.get(rangeKey),value.length*2):java.util.stream.IntStream.range(0,value.length*2).mapToDouble(j->j%2).toArray();
            Object raw=d.get(decodeKey);List<?> procedures=raw==null?List.of():raw instanceof Procedure p?List.of(p):raw instanceof List<?> list?list:List.of();
            if(raw!=null&&procedures.size()!=value.length)throw error("rangecheck: CIE decode");
            var out=new double[value.length];
            for(int j=0;j<out.length;j++){tick();double low=range[2*j],high=range[2*j+1];if(low>high)throw error("rangecheck");double x=Math.clamp(value[j],low,high);
                value[j]=x; // currentcolor reports the clipped input, before decoding.
                if(raw!=null){
                    var proc=procedure(procedures.get(j));
                    var cache=imageFunctions==null?null:imageFunctions.get(proc);
                    if(cache==null||Double.compare(cache.function.domain().get(0),low)!=0||Double.compare(cache.function.domain().get(1),high)!=0){
                        cache=new SampleCache(proc,low,high);
                        if(imageFunctions!=null&&imageFunctions.size()<16)imageFunctions.put(proc,cache);
                    }
                    x=cache.decode(x);
                }
                out[j]=x;
            }
            return out;
        }
        // PLRM Tables 4.6 and 4.7. The last two dimensions are packed into each string.
        double[] cieTable(Dictionary d,double[] values){
            int n=values.length;String suffix=n==3?"DEF":"DEFG",axes=n==3?"HIJ":"HIJK";
            double[] v=decodeCie(values,d,"Range"+suffix,"Decode"+suffix);
            if(!(d.get("Table") instanceof List<?> table)||table.size()!=n+1)throw error("rangecheck: CIE table");
            double[] bounds=d.containsKey("Range"+axes)?numberArray(d.get("Range"+axes),2*n):null;
            double[] abc=lookupTable(v,table,bounds,3);
            if(d.containsKey("RangeABC")){
                double[] range=numberArray(d.get("RangeABC"),6);
                for(int j=0;j<3;j++)abc[j]=range[2*j]+abc[j]*(range[2*j+1]-range[2*j]);
            }
            return abc;
        }
        double[] lookupTable(double[] values,List<?> table,double[] bounds,int channels){
            readable(table);
            int[] sizes=new int[values.length];
            for(int j=0;j<sizes.length;j++)sizes[j]=parameterInt(table.get(j),1,65535);
            return CieColor.interpolate(values,sizes,bounds,table.get(sizes.length),channels,this::readable,this::tick);
        }
        double[] encodeCie(double[] values,Object encoders,double[] bounds){
            List<?> procedures=encoders==null?List.of():encoders instanceof List<?> list?list:null;
            if(procedures==null||encoders!=null&&procedures.size()!=values.length)throw error("rangecheck: CRD encoding");
            readable(procedures);
            for(int j=0;j<values.length;j++){
                tick();
                double lo=bounds[2*j],hi=bounds[2*j+1];
                if(lo>hi)throw error("rangecheck: CRD bounds");
                if(encoders!=null){
                    var block=calculatorBlock(procedure(procedures.get(j)),0,new int[]{0});
                    values[j]=new CalculatorFunction(List.of(-Double.MAX_VALUE,Double.MAX_VALUE),List.of(lo,hi),block).component(values[j],0);
                }else values[j]=Math.clamp(values[j],lo,hi);
            }
            return values;
        }
        private double[] blackPoint(Dictionary d){
            if(!d.containsKey("BlackPoint"))return new double[3];
            double[] black=numberArray(d.get("BlackPoint"),3);
            for(double value:black)if(value<0)throw error("rangecheck: CIE black point");
            return black;
        }
        private double[] whitePoint(Dictionary d){
            double[] white=numberArray(d.get("WhitePoint"),3);
            if(white[0]<=0||white[1]!=1||white[2]<=0)throw error("rangecheck: CIE white point");
            return white;
        }
        private void installColorRendering(Object operand){
            checkColorChange();
            if(!(operand instanceof Dictionary d))throw error("typecheck");
            readable(d);
            if(integer(d.get("ColorRenderingType"))!=1)throw error("rangecheck");
            if(d.containsKey("WhitePoint"))whitePoint(d);
            if(d.containsKey("BlackPoint"))blackPoint(d);
            if(d.containsKey("TransformPQR")){
                if(!(d.get("TransformPQR") instanceof List<?> list)||list.size()!=3)
                    throw error("rangecheck: TransformPQR");
                readable(list);
                for(Object value:list)procedure(value);
            }
            var state=graphics.colors();
            Object old=state.rendering;
            state.rendering=d;
            // Rendering is cached with the current color. Recompute it when
            // the CRD changes, preserving the original index or tint.
            if(state.customSpace instanceof ColorDefinition space&&space.usesCie()){
                boolean installed=false;
                try{
                    setCustomColor(space,numberArray(state.customComponents,space.inputs()));
                    installed=true;
                }finally{
                    if(!installed)state.rendering=old;
                }
            }
        }
        double[] renderCie(double[] xyz,double[] white,Dictionary source,Dictionary d){
            readable(d);
            double[] identity={1,0,0,0,1,0,0,0,1},unit={0,1,0,1,0,1};
            double[] target=whitePoint(d),black=blackPoint(source),targetBlack=blackPoint(d);
            // PLRM §7.1.2 step 2 is the identity when both points agree.
            if(!Arrays.equals(white,target)||!Arrays.equals(black,targetBlack)){
                CalculatorFunction.Block[] transforms=null;
                if(d.containsKey("TransformPQR")){
                    if(!(d.get("TransformPQR") instanceof List<?> list)||list.size()!=3)
                        throw error("rangecheck: TransformPQR");
                    readable(list);
                    transforms=new CalculatorFunction.Block[3];
                    for(int j=0;j<3;j++)transforms[j]=calculatorBlock(procedure(list.get(j)),0,new int[]{0},true);
                }
                xyz=ColorAdaptation.apply(xyz,white,black,target,targetBlack,
                        d.containsKey("MatrixPQR")?numberArray(d.get("MatrixPQR"),9):identity,
                        d.containsKey("RangePQR")?numberArray(d.get("RangePQR"),6):unit,transforms);
            }
            double[] lmn=CieColor.matrix3(xyz,d.containsKey("MatrixLMN")?numberArray(d.get("MatrixLMN"),9):identity);
            encodeCie(lmn,d.get("EncodeLMN"),d.containsKey("RangeLMN")?numberArray(d.get("RangeLMN"),6):unit);
            double[] abc=CieColor.matrix3(lmn,d.containsKey("MatrixABC")?numberArray(d.get("MatrixABC"),9):identity);
            double[] bounds=d.containsKey("RangeABC")?numberArray(d.get("RangeABC"),6):unit;
            encodeCie(abc,d.get("EncodeABC"),bounds);
            if(!d.containsKey("RenderTable"))return abc;
            if(!(d.get("RenderTable") instanceof List<?> table)||table.size()<5)throw error("rangecheck: RenderTable");
            readable(table);
            int channels=parameterInt(table.get(4),3,4);
            if(table.size()!=channels+5)throw error("rangecheck: RenderTable encoders");
            var out=encodeCie(lookupTable(abc,table,bounds,channels),table.subList(5,table.size()),
                    channels==3?unit:new double[]{0,1,0,1,0,1,0,1});
            if(channels==3)return out;
            var rgb=cmykTransform==null?GraphicsModel.Color.fromCmyk(out[0],out[1],out[2],out[3]):
                    CmykColorTransform.convert(cmykTransform,out[0],out[1],out[2],out[3]);
            return new double[]{rgb.red(),rgb.green(),rgb.blue()};
        }
        double[] cieRgb(ColorDefinition definition,double[] v){
            var d=definition.cie();
            if(definition.type().startsWith("CIEBasedDEF"))v=cieTable(d,v);
            double[] white=whitePoint(d);
            double[] lm;
            if(v.length==1){double[] a=decodeCie(v,d,"RangeA","DecodeA");double[] m=d.containsKey("MatrixA")?numberArray(d.get("MatrixA"),3):new double[]{1,1,1};lm=new double[]{m[0]*a[0],m[1]*a[0],m[2]*a[0]};}
            else lm=CieColor.matrix3(decodeCie(v,d,"RangeABC","DecodeABC"),d.containsKey("MatrixABC")?numberArray(d.get("MatrixABC"),9):new double[]{1,0,0,0,1,0,0,0,1});
            double[] xyz=CieColor.matrix3(decodeCie(lm,d,"RangeLMN","DecodeLMN"),d.containsKey("MatrixLMN")?numberArray(d.get("MatrixLMN"),9):new double[]{1,0,0,0,1,0,0,0,1});
            if(graphics.colors().rendering instanceof Dictionary crd&&crd.containsKey("WhitePoint"))
                return renderCie(xyz,white,d,crd);
            return CieColor.toSrgb(xyz,white);
        }
        private double[] indexedValues(ColorDefinition d,double[] inputs){
            int index=(int)Math.clamp(Math.floor(inputs[0]+.5),0,d.high());
            inputs[0]=index;
            int n=d.base()==null?colorComponents(d.alternate()):d.base().inputs();
            return Arrays.copyOfRange(d.lookup(),index*n,(index+1)*n);
        }
        double[] customAlternate(ColorDefinition d,double[] inputs){
            if(inputs.length!=d.inputs())throw error("rangecheck: color components");
            if(d.cie()!=null)return cieRgb(d,inputs);
            double[] values=d.lookup()!=null?indexedValues(d,inputs):tintValues(d,inputs);
            return d.base()==null?values:customAlternate(d.base(),values);
        }
        private double[] tintValues(ColorDefinition d,double[] inputs){
            for(int j=0;j<inputs.length;j++)inputs[j]=Math.clamp(inputs[j],0,1);
            if(rasterDevice!=null&&d.type().equals("Separation")){
                // A raster preview interpolates a 512-entry tint table. Evaluate
                // only the two neighbours. Preserve the actual tint for plates.
                double at=inputs[0]*511;
                int low=(int)at;
                double[] out=evaluateTint(d,new double[]{low/511.0});
                if(at>low){
                    double[] high=evaluateTint(d,new double[]{(low+1)/511.0});
                    for(int i=0;i<out.length;i++)out[i]+=(at-low)*(high[i]-out[i]);
                }
                return out;
            }
            return evaluateTint(d,inputs);
        }
        double[] evaluateTint(ColorDefinition d,double[] inputs){
            var function=d.tint().function();
            for(int n=function.estimate();n>0;n--)tick();
            return function.evaluate(inputs);
        }
        void setCustomColor(ColorDefinition d,double[] inputs){
            if(d.lookup()!=null&&d.base()!=null){
                // Preserve base ink metadata on vector marks while currentcolor
                // continues to expose the selected index.
                setCustomColor(d.base(),indexedValues(d,inputs));
            }else{
                double[] alt=customAlternate(d,inputs);
                alternateColor(d.alternate(),alt);
                // Only a device alternate can be paired directly with the
                // original tint procedure in a native PDF color space.
                if(d.tint()!=null&&d.base()==null){
                    var names=d.tint().inks();
                    graphics.colors().spot=new GraphicsModel.Spot(names,boxed(inputs),d.alternate(),
                            d.tint().function(),d.type().equals("Separation"));
                    graphics.colors().noInk=names.stream().allMatch("None"::equals);
                }
            }
            graphics.colors().customSpace=d;
            graphics.colors().customComponents=boxed(inputs);
        }
        void operator(Opcode opcode,int depth) {protectedOperator(opcode,depth);}
        private VmSave graphicsBoundary(boolean all){
            // PLRM §8.2. A save is a persistent graphics boundary. Only
            // gsave frames created inside it may be popped by grestore.
            VmSave save=vmSaves.isEmpty()?null:vmSaves.getLast();
            if(!all&&save!=null&&savedFonts.size()>save.fontStack().size())return null;
            return save;
        }
        private void restoreGraphics(boolean all,int depth){
            VmSave save=graphicsBoundary(all);
            if(save==null&&savedFonts.isEmpty()&&(all||languageLevel!=LanguageLevel.COMPATIBILITY))return;
            var target=save==null?graphics.restoreTarget(all):save.graphics().state();
            boolean switching=deactivateFor(target,depth);
            if(save!=null){
                if(vmSaves.isEmpty()||vmSaves.getLast()!=save)throw error("invalidrestore");
                graphics.restoreCheckpoint(save.graphics());restoreSelection(save.font());
                savedFonts.clear();savedFonts.addAll(save.fontStack());
            }else{
                if(graphics.restoreTarget(all)!=target)throw error("invalidrestore");
                do{tick();graphics.restore();restoreSelection(savedFonts.removeLast());}
                while(all&&!savedFonts.isEmpty());
            }
            if(switching)reactivatePage(depth);
        }
        void operatorBody(Opcode opcode,int depth) {
            if(operatorPairs!=null){
                int current=opcode.ordinal();
                if(previousOpcode>=0)operatorPairs[previousOpcode*opcodeCount+current]++;
                previousOpcode=current;
            }

            if(operatorCounts!=null)operatorCounts[opcode.ordinal()]++;
            switch(opcode) {
                case ADDGLYPH,REMOVEGLYPHS,REMOVEALL -> bitmapOperator(opcode);
                case ADD, SUB, MUL, DIV, NEG, ABS, SQRT, EXP, LN, LOG, SIN, COS, ATAN, FLOOR, CEILING,
                        ROUND, TRUNCATE, IDIV, MOD -> arithmeticOperator(opcode);
                case DUP, COUNT, INDEX, COPY, ROLL, EXCH, POP, CLEAR, MARK, ARRAY_OPEN, COUNTTOMARK,
                        CLEARTOMARK, NULL, TRUE, FALSE -> operandOperator(opcode);
                case CVN, CVS, CVRS, CVI, CVR, TYPE -> conversionOperator(opcode,depth);
                case EQ, NE, LE, GE, LT, GT, AND, OR, XOR, NOT, BITSHIFT -> comparisonOperator(opcode);
                case DEF, DICT, BEGIN, END, COUNTDICTSTACK, COUNTEXECSTACK, EXECSTACK, DICTSTACK,
                        CLEARDICTSTACK, CURRENTDICT -> dictionaryOperator(opcode);
                case FONTSET_STARTDATA -> startFontSetData();
                case FONTDIRECTORY, COMPOSEFONT, DEFINEUSERNAME, STARTDATA, BEGINCMAP, ENDCMAP, USEFONT,
                        BEGINREARRANGEDFONT, ENDREARRANGEDFONT, BEGINUSEMATRIX, ENDUSEMATRIX,
                        USECMAP, BEGINBFCHAR, ENDBFCHAR, BEGINBFRANGE, ENDBFRANGE, BEGINCIDCHAR, BEGINCIDRANGE, BEGINCODESPACERANGE, BEGINNOTDEFCHAR,
                        BEGINNOTDEFRANGE, ENDCIDCHAR, ENDCIDRANGE, ENDNOTDEFCHAR, ENDNOTDEFRANGE,
                        ENDCODESPACERANGE, DEFINEFONT, SCALEFONT, MAKEFONT, SETFONT, SHOW, ASHOW, WIDTHSHOW,
                        AWIDTHSHOW, XSHOW, YSHOW, XYSHOW, KSHOW, CSHOW, CHARPATH, STRINGWIDTH, GLYPHSHOW,
                        SETCHARWIDTH, SETCACHEDEVICE, SETCACHEDEVICE2, CURRENTFONT, FINDFONT, SELECTFONT,
                        UNDEFINEFONT -> fontOperator(opcode,depth);
                case SETGLOBAL, SETSHARED, CURRENTGLOBAL, CURRENTSHARED, SCHECK, GCHECK, DEFINEUSEROBJECT,
                        EXECUSEROBJECT, UNDEFINEUSEROBJECT, PRODUCT, VERSION, REVISION, SERIALNUMBER,
                        LANGUAGELEVEL, REALTIME, USERTIME, STARTJOB, ECHO, PROMPT, START, EXECUTIVE, QUIT,
                        UCACHESTATUS, SETUCACHEPARAMS, CACHESTATUS, CURRENTCACHEPARAMS, SETCACHELIMIT,
                        SETCACHEPARAMS, CURRENTUSERPARAMS, CURRENTSYSTEMPARAMS, GETUSERPARAM,
                        GETSYSTEMPARAM, SETUSERPARAMS, SETSYSTEMPARAMS, SETVMTHRESHOLD, VMRECLAIM,
                        CURRENTDEVPARAMS, SETDEVPARAMS, FINDENCODING, ROOTFONT, VMSTATUS, CURRENTPACKING,
                        SETPACKING, PACKEDARRAY, RAND, SRAND, RRAND -> parameterOperator(opcode,depth);
                case CURRENTTRAPPARAMS -> push(currentTrapParameters());
                case SETTRAPPARAMS -> setTrapParameters();
                // No separation engine can consume a zone on these devices.
                // Its language-visible result is the implicit newpath.
                case SETTRAPZONE -> graphics.clear();
                case DEFINERESOURCE, FINDRESOURCE, RESOURCESTATUS, UNDEFINERESOURCE, RESOURCEFORALL -> resourceOperator(opcode,depth);
                case EEXEC, FILTER, CLOSEFILE, CURRENTFILE, READ, READSTRING, READHEXSTRING, FILE, RUN,
                        BYTESAVAILABLE, STATUS, FILEPOSITION, SETFILEPOSITION, RESETFILE, TOKEN, READLINE,
                        WRITE, WRITESTRING, PRINT, CURRENTOBJECTFORMAT, SETOBJECTFORMAT, PRINTOBJECT,
                        WRITEOBJECT, WRITEHEXSTRING, STACK, PSTACK, PRINT_VALUE, PRINT_LITERAL, DELETEFILE,
                        RENAMEFILE, FILENAMEFORALL, FLUSHFILE, FLUSH -> streamOperator(opcode,depth);
                case SYSTEMDICT, STATUSDICT, ISOLATIN1ENCODING, GLOBALDICT, USERDICT, KNOWN, WHERE, UNDEF,
                        STORE, LOAD, DICT_OPEN, DICT_CLOSE, ARRAY_CLOSE -> lookupOperator(opcode);
                case STRING, ARRAY, ALOAD, ASTORE, LENGTH, MAXLENGTH, SEARCH, ANCHORSEARCH, GETINTERVAL,
                        PUTINTERVAL, GET, PUT -> compositeOperator(opcode);
                case SAVE, RESTORE, GSTATE, CURRENTGSTATE, SETGSTATE, CLIPSAVE, CLIPRESTORE, NULLDEVICE,
                        SETBBOX, CURRENTSTROKEADJUST, SETSTROKEADJUST, CURRENTSMOOTHNESS, SETSMOOTHNESS,
                        UCACHE, UPATH, UAPPEND, UFILL, UEOFILL, USTROKE, USTROKEPATH, INFILL, INEOFILL,
                        INSTROKE, INUFILL, INUEOFILL, INUSTROKE, EXECFORM, GSAVE, GRESTORE, GRESTOREALL -> graphicsStateOperator(opcode,depth);
                case NEWPATH, PATHFORALL, FLATTENPATH, REVERSEPATH, SETFLAT, CURRENTFLAT, PATHBBOX,
                        CURRENTPOINT, RMOVETO, RLINETO, RCURVETO, MOVETO, LINETO, CURVETO, ARC, ARCN, ARCT,
                        ARCTO, CLOSEPATH -> pathOperator(opcode,depth);
                case SHOWPAGE, COPYPAGE, ERASEPAGE, INITCLIP, CLIPPATH, INITGRAPHICS, CURRENTPAGEDEVICE,
                        SETPAGEDEVICE, STROKE, STROKEPATH, FILL, RECTCLIP, IMAGE, COLORIMAGE, IMAGEMASK,
                        RECTFILL, RECTSTROKE, CLIP, EOCLIP, EOFILL -> pageOperator(opcode,depth);
                case CURRENTLINEWIDTH, CURRENTMITERLIMIT, CURRENTLINECAP, CURRENTLINEJOIN, CURRENTGRAY,
                        CURRENTCMYKCOLOR, CURRENTCOLORSPACE, SETTRANSFER, CURRENTTRANSFER, SETCOLORTRANSFER,
                        CURRENTCOLORTRANSFER, SETBLACKGENERATION, CURRENTBLACKGENERATION,
                        SETUNDERCOLORREMOVAL, CURRENTUNDERCOLORREMOVAL, SETOVERPRINT, CURRENTOVERPRINT,
                        SETOVERPRINTMODE, CURRENTOVERPRINTMODE, SETSCREEN, CURRENTSCREEN, SETCOLORSCREEN,
                        CURRENTCOLORSCREEN, SETHALFTONE, CURRENTHALFTONE, FINDCOLORRENDERING,
                        SETCOLORRENDERING, CURRENTCOLORRENDERING, SETCOLORSPACE, CURRENTCOLOR, SETCOLOR,
                        SETCMYKCOLOR, CURRENTRGBCOLOR, SETLINECAP, SETDASH, CURRENTDASH, SETLINEJOIN,
                        SETMITERLIMIT, SETLINEWIDTH, SETGRAY, SETHSBCOLOR, CURRENTHSBCOLOR, SETRGBCOLOR,
                        SETPATTERN, SHFILL, MAKEPATTERN -> colorOperator(opcode,depth);
                case IDENTMATRIX, MATRIX, CURRENTMATRIX, DEFAULTMATRIX, INITMATRIX, SETMATRIX, TRANSFORM,
                        DTRANSFORM, ITRANSFORM, IDTRANSFORM, CONCATMATRIX, INVERTMATRIX, CONCAT, TRANSLATE,
                        SCALE, ROTATE -> transformOperator(opcode);
                case READONLY, NOACCESS, EXECUTEONLY, RCHECK, WCHECK, BIND, CVX, CVLIT, XCHECK -> accessOperator(opcode,depth);
                case EXEC, STOP, STOPPED, IF, IFELSE, REPEAT, EXIT, LOOP, FOR, FORALL -> controlOperator(opcode,depth);
                default -> throw error("undefined: "+opcode.text);
            }
        }
        private void arithmeticOperator(Opcode opcode){
            switch(opcode){
                case ADD -> binary((a,b)->a+b,false);
                case SUB -> binary((a,b)->a-b,false);
                case MUL -> binary((a,b)->a*b,false);
                case DIV -> binary((a,b)->a/b,true);
                case NEG -> unary(n->-n);
                case ABS -> unary(Math::abs);
                case SQRT -> {double n=stack.popNumber();if(n<0) throw error("rangecheck");stack.pushReal(Math.sqrt(n));}
                case EXP -> binary(Math::pow,true);
                case LN, LOG -> {
                    double n=stack.popNumber();
                    if(n<=0)throw error("rangecheck");
                    stack.pushReal(opcode==Opcode.LN?Math.log(n):Math.log10(n));
                }
                case SIN, COS -> {
                    double degrees=stack.popNumber()%360;
                    boolean sine=opcode==Opcode.SIN;
                    // Exact quadrant zeros matter when a program branches on eq.
                    boolean zero=sine?degrees%180==0:Math.abs(degrees%180)==90;
                    if(zero&&languageLevel!=LanguageLevel.COMPATIBILITY)stack.pushReal(0);
                    else{
                        double radians=Math.toRadians(degrees);
                        stack.pushReal(finite(sine?Math.sin(radians):Math.cos(radians)));
                    }
                }
                case ATAN -> {
                    if(stack.size()<2)throw error("stackunderflow");
                    double x=stack.popNumber(),y=stack.popNumber();
                    if(x==0&&y==0) throw error("undefinedresult");
                    double angle=Math.toDegrees(Math.atan2(y,x));
                    stack.pushReal(angle<0?angle+360:angle);
                }
                case FLOOR -> unary(Math::floor);
                case CEILING -> unary(Math::ceil);
                case ROUND -> unary(PsNumbers::round);
                case TRUNCATE -> unary(n->n<0?Math.ceil(n):Math.floor(n));
                case IDIV, MOD -> {
                    if(stack.realAtDepth(1)||stack.realAtDepth(0))throw error("typecheck");
                    int b=(int)stack.popNumber(),a=(int)stack.popNumber();
                    // idiv always produces an integer. The exceptional quotient
                    // cannot be promoted to real, while its remainder is zero.
                    if(b==0||opcode==Opcode.IDIV&&a==Integer.MIN_VALUE&&b==-1)throw error("undefinedresult");
                    push((double)(opcode==Opcode.IDIV?a/b:a%b));
                }
                default -> throw new AssertionError(opcode);
            }
        }
        private void operandOperator(Opcode opcode){
            switch(opcode){
                case DUP -> stack.duplicate();
                case COUNT -> push((double)stack.size());
                case INDEX -> {
                    int n=integer(pop());
                    if(n<0)throw error("rangecheck");
                    // Compare before adding one, including for the largest integer.
                    if(n>=stack.size())throw error("stackunderflow");
                    stack.index(n);
                }
                case COPY -> {
                    Object result=popReference(),target=ExecutionOverride.data(result);
                    if(target instanceof Double n&&PsNumbers.integerRange(n)){
                        int count=n.intValue();
                        if(count<0)throw error("rangecheck");
                        if(count>stack.size())throw error("stackunderflow");
                        if(count>stack.limit()-stack.size())throw error("stackoverflow");
                        for(int i=0;i<count;i++)tick();
                        stack.copy(count);
                    }else{
                        Object source=pop();
                        // PLRM §8.2 copy permits packed arrays only as sources.
                        if(!composite(target)||target instanceof PackedArray||
                                target instanceof Procedure proc&&proc.packed)throw error("typecheck");
                        readable(source);writable(target);
                        if(target instanceof Procedure||target instanceof List<?>){
                            int count=copyArray(source,target,0);
                            if(target instanceof Procedure proc){
                                push(count==proc.body.size()?proc:executableView(proc,proc.sharedCells().subList(0,count)));
                            }else{
                                var to=(List<?>)target;
                                push(count==to.size()?to:arrayView(to,0,count));
                            }
                        }
                        else if(target instanceof Dictionary to&&source instanceof Dictionary from){
                            if(languageLevel==LanguageLevel.LEVEL_1){
                                if(!to.isEmpty()||to.maximumLength()<from.size())throw error("rangecheck");
                            }
                            if(globalObject(to))for(var entry:from.entrySet()){
                                tick();checkEntry(to,entry.getKey(),entry.getValue());
                            }
                            for(var entry:from.entrySet()){tick();putDictionary(to,entry.getKey(),entry.getValue());}
                            if(languageLevel==LanguageLevel.LEVEL_1&&!isWritable(from))makeReadonly(to);
                            push(result);
                        }
                        else if(target instanceof PsString to){
                            if(source instanceof PsString bytes){
                                copyString(bytes,to,0);
                                push(prefix(to,bytes.length()));
                            }else{
                                String value=textOperand(source);
                                writeText(to,0,value);
                                push(prefix(to,value.length()));
                            }
                        }
                        else if(target instanceof GState to&&source instanceof GState from){
                            to.value().replace(from.value().saved,from.value().font);
                            push(result);
                        }
                        else throw error("typecheck");
                    }
                }
                case ROLL -> {
                    if(stack.size()<2)throw error("stackunderflow");
                    int shift=integer(pop()),n=integer(pop());
                    if(n<0)throw error("rangecheck");
                    // Only charge for an existing span. A missing span is a language error.
                    if(n>stack.size())throw error("stackunderflow");
                    for(int i=0;i<n;i++)tick();
                    stack.roll(n,shift);
                }
                case EXCH -> stack.exchange();
                case POP -> stack.discard();
                case CLEAR -> stack.clear();
                case MARK,ARRAY_OPEN -> push(Mark.ARRAY);
                case COUNTTOMARK -> push((double)stack.countToMark(Mark.ARRAY));
                case CLEARTOMARK -> {int n=stack.countToMark(Mark.ARRAY);for(int i=0;i<=n;i++) {tick();stack.discard();}}
                case NULL -> push(NullValue.INSTANCE);
                case TRUE -> push(true);
                case FALSE -> push(false);
                default -> throw new AssertionError(opcode);
            }
        }
        // PLRM §8.2. Scan one object with the same syntax, lookup and binary
        // format as token. Charge only examined bytes, including lookahead.
        private double conversionNumber(Object value,int depth){
            if(!(value instanceof String||value instanceof PsString))return number(value);
            int length=readableStringSize(value);
            if(length>maxSourceChars)throw error("lexical limit");
            var cursor=new Lexer.Cursor(new java.util.function.IntSupplier(){
                private int index;
                @Override public int getAsInt(){
                    if(index==length)return -1;
                    tick();
                    return byteAt(value,index++);
                }
            },limit,maxSourceChars);
            if(languageLevel==LanguageLevel.LEVEL_1&&value instanceof PsString bytes)cursor.literalsFrom(bytes);
            Object result=tokenObject(cursor,depth);
            if(result==null)throw error("syntaxerror");
            return number(result);
        }
        // Both cvi and nondecimal cvrs remove the fraction before checking range.
        private static int truncatedInteger(double value){
            double whole=value<0?Math.ceil(value):Math.floor(value);
            if(!(whole>=Integer.MIN_VALUE&&whole<=Integer.MAX_VALUE))throw error("rangecheck");
            return (int)whole;
        }
        private void conversionOperator(Opcode opcode,int depth){
            switch(opcode){
                case CVN -> {
                    Object value=pop();
                    int length=readableStringSize(value);
                    if(length>remaining)throw error("execution limit");
                    remaining-=length;
                    String name=internalText(value);
                    push(executableStrings.contains(value)?Command.of(name):new Name(name));
                }
                case CVS -> {
                    Object target=pop(),value=pop();
                    if(!(target instanceof PsString str))throw error("typecheck");
                    writable(str);
                    if(value instanceof PsString bytes){
                        readable(bytes);
                        copyString(bytes,str,0);
                        push(prefix(str,bytes.length()));
                    }else{
                        if(value instanceof String)readable(value);
                        String text=valueText(value);
                        writeText(str,0,text);push(prefix(str,text.length()));
                    }
                }
                case CVRS -> {
                    if(stack.size()<3)throw error("stackunderflow");
                    Object target=pop();int radix=integer(pop());Object value=pop();
                    double n=number(value);
                    if(!(target instanceof PsString str))throw error("typecheck");
                    writable(str);
                    if(radix<2||radix>36)throw error("rangecheck");
                    String text=radix==10?valueText(value):
                            Integer.toUnsignedString(truncatedInteger(n),radix).toUpperCase(Locale.ROOT);
                    writeText(str,0,text);push(prefix(str,text.length()));
                }
                case CVI -> push(truncatedInteger(conversionNumber(pop(),depth)));
                case CVR -> stack.pushReal(conversionNumber(pop(),depth));
                case TYPE -> {
                    Object value=pop();
                    String type=switch(value) {
                        case PsNumbers.WholeReal ignored -> "realtype";
                        case Double n -> PsNumbers.integerRange(n)?"integertype":"realtype";
                        case Boolean ignored -> "booleantype";
                        case Name ignored -> "nametype";
                        case Command ignored -> "nametype";
                        case String ignored -> "stringtype";
                        case PsString ignored -> "stringtype";
                        case Dictionary ignored -> "dicttype";
                        case Procedure p -> p.packed?"packedarraytype":"arraytype";
                        case PackedArray ignored -> "packedarraytype";
                        case List<?> ignored -> "arraytype";
                        case Opcode ignored -> "operatortype";
                        case Mark ignored -> "marktype";
                        case NullValue ignored -> "nulltype";
                        case VmSave ignored -> "savetype";
                        case GState ignored -> "gstatetype";
                        case FontId ignored -> "fonttype";
                        case Lexer.Cursor ignored -> "filetype";
                        case DecodeFilter ignored -> "filetype";
                        case FileView ignored -> "filetype";
                        case OutputFile ignored -> "filetype";
                        default -> throw error("typecheck");
                    };
                    push(Command.of(type));
                }
                default -> throw new AssertionError(opcode);
            }
        }
        // PLRM §8.2. Ordered comparisons accept numbers or two readable byte
        // strings. Names participate in equality only. Charge long common
        // prefixes to the job without copying both string intervals.
        private int orderedComparison(Object a,Object b){
            if(PsNumbers.numeric(a)&&PsNumbers.numeric(b))
                return Double.compare(number(a)+0d,number(b)+0d);
            if(a instanceof PsString left&&b instanceof PsString right){
                readable(left);
                readable(right);
                int length=Math.min(left.length(),right.length());
                for(int index=0;index<length;index++){
                    tick();
                    int difference=left.get(index)-right.get(index);
                    if(difference!=0)return difference;
                }
                return left.length()-right.length();
            }
            if(!(a instanceof PsString||a instanceof String)||!(b instanceof PsString||b instanceof String))
                throw error("typecheck");
            return textOperand(a).compareTo(textOperand(b));
        }
        private void comparisonOperator(Opcode opcode){
            switch(opcode){
                case EQ, NE -> {
                    Object b=pop(),a=pop();
                    boolean equal;
                    var left=arrayCells(a);var right=arrayCells(b);
                    if(isFile(a)||isFile(b))equal=FileView.stream(a)==FileView.stream(b);
                    else if(left!=null&&right!=null)equal=left.sameInterval(right);
                    else if(a instanceof Dictionary||a instanceof List<?>||a instanceof Procedure||
                       b instanceof Dictionary||b instanceof List<?>||b instanceof Procedure) equal=a==b;
                    else if(PsNumbers.numeric(a)&&PsNumbers.numeric(b)) equal=PsNumbers.equal(number(a),number(b));
                    else if(textual(a)&&textual(b))equal=comparisonText(a).equals(comparisonText(b));
                    else equal=a.equals(b);
                    push(opcode==Opcode.EQ?equal:!equal);
                }
                case LE, GE, LT, GT -> {
                    Object b=pop(),a=pop();
                    int cmp=orderedComparison(a,b);
                    push(switch(opcode){case LE->cmp<=0;case GE->cmp>=0;case LT->cmp<0;default->cmp>0;});
                }
                case AND, OR, XOR -> {
                    Object b=pop(),a=pop();
                    if(a instanceof Boolean x && b instanceof Boolean y) {
                        push(switch(opcode){case AND->x&y;case OR->x|y;default->x^y;});
                    } else {
                        int x=integer(a),y=integer(b);
                        push((double)switch(opcode){case AND->x&y;case OR->x|y;default->x^y;});
                    }
                }
                case NOT -> {Object a=pop();if(a instanceof Boolean b) push(!b);else push((double)~integer(a));}
                case BITSHIFT -> {
                    Object count=pop(),operand=pop();
                    int shift=integer(count),value=integer(operand);
                    push((double)(shift>=32||shift<=-32?0:shift>=0?value<<shift:value>>>-shift));
                }
                default -> throw new AssertionError(opcode);
            }
        }
        private int baseDictionaryCount(){return languageLevel==LanguageLevel.LEVEL_1?2:3;}
        private void clearDictionaryStack(){
            while(dictionaries.size()>baseDictionaryCount()){tick();leave();}
        }
        private void copyDictionaryStack(Object target){
            int n=dictionaries.size();
            if(!(target instanceof Procedure||target instanceof List<?>))throw error("typecheck");
            writable(target);
            int length=target instanceof Procedure p?p.body.size():((List<?>)target).size();
            if(length<n)throw error("rangecheck");
            // Reject a global destination before writing the permanent dictionaries.
            for(Object dictionary:dictionaries)checkGlobalReference(target,dictionary);
            if(target instanceof Procedure proc){
                for(int i=0;i<n;i++){tick();writeProcedure(proc,i,dictionaries.get(i));}
                push(n==length?proc:executableView(proc,proc.sharedCells().subList(0,n)));
            }else{
                var array=(List<?>)target;
                for(int i=0;i<n;i++){tick();setArray(array,i,dictionaries.get(i));}
                push(n==length?array:arrayView(array,0,n));
            }
        }
        private void dictionaryOperator(Opcode opcode){
            switch(opcode){
                case DEF -> {
                    Object operand=popReference();
                    Object key=lookupKey(popReference());
                    currentDictionary().writable();
                    putDictionary(currentDictionary(),key,operand);
                }
                case DICT -> {
                    int capacity=size(pop());
                    var result=allocated(new Dictionary(capacity));
                    result.fixedCapacity=languageLevel==LanguageLevel.LEVEL_1;
                    push(result);
                }
                case BEGIN -> enter(popReference());
                case END -> {
                    if (dictionaries.size() == baseDictionaryCount()) throw error("dictstackunderflow");
                    leave();
                }
                case COUNTDICTSTACK -> push((double)dictionaries.size());
                case COUNTEXECSTACK -> push((double)executionFrames.size());
                case EXECSTACK -> {
                    Object target=pop();if(!(target instanceof List<?> a))throw error("typecheck");
                    if(!isWritable(a))throw error("invalidaccess");
                    int n=executionFrames.size();if(a.size()<n)throw error("rangecheck");
                    for(int i=0;i<n;i++){tick();setArray(a,i,executionFrames.get(i));}
                    push(a.size()==n?a:arrayView(a,0,n));
                }
                case DICTSTACK -> copyDictionaryStack(pop());
                case CLEARDICTSTACK -> clearDictionaryStack();
                case CURRENTDICT -> push(dictionaries.getLast());
                default -> throw new AssertionError(opcode);
            }
        }
        private void fontOperator(Opcode opcode,int depth){
            switch(opcode){
                case SHOW,ASHOW,WIDTHSHOW,AWIDTHSHOW,XSHOW,YSHOW,XYSHOW,STRINGWIDTH,KSHOW,CSHOW,GLYPHSHOW,CHARPATH -> ensureTextFont();
                default -> { /* no implicit font selection */ }
            }
            switch(opcode){
                case FONTDIRECTORY -> push(globalAllocation?globalFonts:visibleFonts);
                case COMPOSEFONT -> {Object children=pop(),map=pop(),name=pop();push(composedFont(name,map,children));}
                case DEFINEUSERNAME -> {
                    Object name=pop();int index=parameterInt(pop(),0,65535);
                    if(!(name instanceof Name n))throw error("typecheck");
                    mutations.put(binaryNames,Integer.toString(index),n);
                }
                case STARTDATA -> startCidData();
                case BEGINREARRANGEDFONT -> beginRearrangedFont();
                case ENDREARRANGEDFONT -> endRearrangedFont();
                case BEGINUSEMATRIX -> pendingMatrix=cmapComponent(true);
                case ENDUSEMATRIX -> endUseMatrix();
                case BEGINCMAP -> {if(cmapDictionary!=null)throw error("invalidaccess");cmapDictionary=currentDictionary();cmapFontIndex=0;}
                case ENDCMAP -> {
                    if(rearrangement!=null||pendingMatrix>=0)throw error("syntaxerror");
                    if(cmapDictionary==null||cmapCount>=0)throw error("invalidaccess");
                    cmapDictionary=null;
                }
                case USEFONT -> cmapFontIndex=cmapComponent(false);
                case USECMAP -> {
                    if(rearrangement!=null||pendingMatrix>=0)throw error("syntaxerror");
                    if(cmapDictionary==null||cmapCount>=0)throw error("invalidaccess");
                    var inherited=cmapResource(resourceName(pop()));
                    var local=cmapData(cmapDictionary);
                    if(!local.spaces().isEmpty()||!local.ranges().isEmpty()||!local.transforms().isEmpty())throw error("invalidaccess: usecmap order");
                    putDictionary(cmapDictionary,"__CMapData",cmapData(inherited));
                }
                case BEGINBFCHAR,BEGINBFRANGE,BEGINCIDCHAR,BEGINCIDRANGE,BEGINCODESPACERANGE,BEGINNOTDEFCHAR,BEGINNOTDEFRANGE -> beginCmapRange(opcode);
                case ENDBFCHAR -> endCmapRange(Opcode.BEGINBFCHAR);
                case ENDBFRANGE -> endCmapRange(Opcode.BEGINBFRANGE);
                case ENDCIDCHAR -> endCmapRange(Opcode.BEGINCIDCHAR);
                case ENDCIDRANGE -> endCmapRange(Opcode.BEGINCIDRANGE);
                case ENDNOTDEFCHAR -> endCmapRange(Opcode.BEGINNOTDEFCHAR);
                case ENDNOTDEFRANGE -> endCmapRange(Opcode.BEGINNOTDEFRANGE);
                case ENDCODESPACERANGE -> endCmapRange(Opcode.BEGINCODESPACERANGE);
                case DEFINEFONT -> defineFont();
                case SCALEFONT, MAKEFONT -> {
                    Object parameter=pop(),source=pop();
                    var transform=opcode==Opcode.SCALEFONT?fontScaling(number(parameter)):matrix(parameter);
                    push(transformedFont(fontOperand(source),transform));
                }
                case SETFONT -> {currentFont=fontOperand(pop());rootFont=null;}
                case SHOW -> {
                    String text=showOperand(pop());
                    graphics.requireCurrent();
                    showText(text,depth);
                }
                case ASHOW -> {String text=showOperand(pop());double ay=stack.popNumber(),ax=stack.popNumber();spacedText(text,ax,ay,-1,0,0,depth);}
                case WIDTHSHOW, AWIDTHSHOW -> {
                    String text=showOperand(pop());double ax=0,ay=0;
                    if(opcode==Opcode.AWIDTHSHOW){ay=stack.popNumber();ax=stack.popNumber();}
                    int code=integer(pop());double cy=stack.popNumber(),cx=stack.popNumber();
                    if(currentFont==null)throw error("invalidfont");
                    if(code<0||code>65535||(code>255&&number(currentFont.get("FontType"))!=0))
                        throw error("rangecheck");
                    spacedText(text,ax,ay,code,cx,cy,depth);
                }
                case XSHOW,YSHOW,XYSHOW -> positionedText(opcode,depth);
                case KSHOW -> kernText(depth);
                case CSHOW -> mapText(depth);
                case CHARPATH -> {boolean expand=bool(pop());charPath(textOperand(pop()),null,expand,depth);}
                case STRINGWIDTH -> pushCoordinates(textWidth(textOperand(pop()),depth));
                case GLYPHSHOW -> showGlyphOperand(pop(),depth);
                case SETCHARWIDTH -> {double y=stack.popNumber(),x=stack.popNumber();glyphWidth(x,y);}
                case SETCACHEDEVICE -> {for(int i=0;i<4;i++)stack.popNumber();double y=stack.popNumber(),x=stack.popNumber();glyphWidth(x,y);glyphMetrics.cacheable=true;}
                case SETCACHEDEVICE2 -> {
                    double vy=stack.popNumber(),vx=stack.popNumber(),w1y=stack.popNumber(),w1x=stack.popNumber();
                    for(int i=0;i<4;i++)stack.popNumber();double w0y=stack.popNumber(),w0x=stack.popNumber();
                    if(currentFont!=null&&integer(currentFont.getOrDefault("WMode",0.0))==1){
                        glyphWidth(w1x,w1y);graphics.concat(new GraphicsModel.Matrix(1,0,0,1,-vx,-vy));
                    }else glyphWidth(w0x,w0y);
                }
                case CURRENTFONT -> push(activeFont());
                case FINDFONT -> push(findFont(pop()));
                case SELECTFONT -> {
                    Object transform=pop();
                    Dictionary source=selectionSource(pop(),depth);
                    GraphicsModel.Matrix m;
                    if(PsNumbers.numeric(transform)) m=fontScaling(number(transform));
                    else m=matrix(transform);
                    currentFont=transformedFont(source,m);rootFont=null;
                }
                case UNDEFINEFONT -> {
                    Object name=lookupKey(pop());
                    clearNativeFonts();
                    if(globalAllocation)globalFonts.remove(name);
                    mutations.remove(fonts,name);
                }
                default -> throw new AssertionError(opcode);
            }
        }
        private void parameterOperator(Opcode opcode,int depth){
            switch(opcode){
                case SETGLOBAL,SETSHARED -> allocationMode(bool(pop()));
                case CURRENTGLOBAL,CURRENTSHARED -> push(globalAllocation);
                case SCHECK,GCHECK -> push(canStoreGlobally(pop()));
                case DEFINEUSEROBJECT -> {
                    Object value=popReference();int index=integer(pop());if(index<0||index>=limit)throw error("rangecheck");
                    var array=userObjects();if(index>=array.size()){
                        int capacity=(int)Math.min(limit,((index+10L)/10)*10);Object[] items=new Object[capacity];Arrays.fill(items,NullValue.INSTANCE);
                        for(int i=0;i<array.size();i++){tick();items[i]=array.get(i);}
                        array=allocated(new PsArray(items));putDictionary(user,"UserObjects",array);
                    }
                    setArray(array,index,value);
                }
                case EXECUSEROBJECT,UNDEFINEUSEROBJECT -> {
                    int index=integer(pop());var array=userObjects();if(index<0||index>=array.size())throw error("rangecheck");
                    if(opcode==Opcode.UNDEFINEUSEROBJECT)setArray(array,index,NullValue.INSTANCE);else executeValue(array.get(index),depth);
                }
                case PRODUCT -> push(system.get("product"));
                case VERSION -> push(system.get("version"));
                case REVISION,SERIALNUMBER -> push(0.0);
                case LANGUAGELEVEL -> push((double)languageLevel.number());
                case REALTIME,USERTIME -> push((double)java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started));
                case STARTJOB -> {Object password=pop();if(!(password instanceof String||password instanceof PsString||password instanceof Double))throw error("typecheck");bool(pop());push(false);}
                case ECHO -> echo=bool(pop());
                case PROMPT -> printText(stack.size()==0?"PS>":"PS<"+stack.size()+">");
                case START -> {if(depth>=maxExecStack)throw error("execution nesting limit");executeValue(lookup("executive"),depth+1);}
                case EXECUTIVE -> executive(depth);
                case QUIT -> throw new QuitSignal();
                case UCACHESTATUS -> {push(Mark.ARRAY);for(double v:new double[]{userPathBytes,userPathMax,userPathCache.size(),256,userPathItem})push(v);}
                case SETUCACHEPARAMS -> {int n=stack.countToMark(Mark.ARRAY);if(n>1)throw error("rangecheck");if(n==1){userPathItem=parameterInt(pop(),0,limit);clearPathCache();}pop();}
                case CACHESTATUS -> {for(double v:new double[]{glyphBudget.bytes,cacheMax,nativeFonts.size()+faceCount,200,glyphBudget.entries,5000,cacheUpper})push(v);}
                case CURRENTCACHEPARAMS -> {push(Mark.ARRAY);push((double)cacheMax);push((double)cacheLower);push((double)cacheUpper);}
                case SETCACHELIMIT -> {clearStencils();cacheUpper=parameterInt(pop(),0,limit);clearNativeFonts();}
                case SETCACHEPARAMS -> {
                    int n=stack.countToMark(Mark.ARRAY);if(n>3)throw error("rangecheck");
                    int[] values={cacheMax,cacheLower,cacheUpper};for(int i=2;i>=3-n;i--)values[i]=parameterInt(pop(),0,limit);pop();
                    if(values[0]<bitmapCache.bytes())throw new BitmapFontCache.Full();
                    clearStencils();cacheMax=values[0];cacheLower=values[1];cacheUpper=values[2];clearNativeFonts();
                }
                case CURRENTUSERPARAMS -> push(allocated(userParams()));
                case CURRENTSYSTEMPARAMS -> push(allocated(systemParams()));
                case GETUSERPARAM,GETSYSTEMPARAM -> {
                    String key=dictionaryKey(pop());var d=opcode==Opcode.GETUSERPARAM?userParams():systemParams();if(!d.containsKey(key))throw error("undefined");push(d.get(key));
                }
                case SETUSERPARAMS -> {Object value=pop();if(!(value instanceof Dictionary d))throw error("typecheck");setUserParameters(d);}
                case SETSYSTEMPARAMS -> {
                    Object value=pop();if(!(value instanceof Dictionary d))throw error("typecheck");
                    readable(d);
                    int next=cacheMax,path=userPathMax;
                    for(var entry:d.entrySet()){
                        try{
                            if(entry.getKey().equals("MaxFontCache"))next=parameterInt(entry.getValue(),0,limit);
                            else if(entry.getKey().equals("MaxUPathCache"))path=parameterInt(entry.getValue(),0,limit);
                            else throw error("invalidaccess: privileged system parameter");
                        }catch(IllegalArgumentException ex){throw new ParameterError(encodedName(entry.getKey()),ex);}
                    }
                    if(next<bitmapCache.bytes())throw new BitmapFontCache.Full();
                    if(cacheMax!=next){clearStencils();cacheMax=next;clearNativeFonts();}userPathMax=path;trimPathCache(0);
                }
                case SETVMTHRESHOLD -> vmThreshold=parameterInt(pop(),-1,Integer.MAX_VALUE);
                case VMRECLAIM -> {
                    int mode=parameterInt(pop(),-2,2);if(mode<=0)vmReclaim=mode;else {clearNativeFonts();clearPathCache();}
                }
                case CURRENTDEVPARAMS -> push(allocated(deviceParams(textOperand(pop()))));
                case SETDEVPARAMS -> {
                    Object value=pop();String dev=textOperand(pop());if(!(value instanceof Dictionary d))throw error("typecheck");readable(d);deviceParams(dev);
                    boolean mounted=ramMounted;
                    for(var entry:d.entrySet()){
                        try{
                            if(dev.equals("%ram%")&&entry.getKey().equals("Mounted"))mounted=bool(entry.getValue());
                            else throw error("invalidaccess: device parameter");
                        }catch(IllegalArgumentException ex){throw new ParameterError(encodedName(entry.getKey()),ex);}
                    }
                    ramMounted=mounted;
                }
                case FINDENCODING -> {
                    String key=dictionaryKey(pop());if(key.equals("ISOLatin1Encoding")||key.equals("StandardEncoding"))push(system.get(key));
                    else{var d=resourceCategory("Encoding",key);if(d==null)throw error("undefinedresource");push(d.get(key));}
                }
                case ROOTFONT -> push(rootFont==null?activeFont():rootFont);
                case VMSTATUS -> {push((double)vmSaves.size());push((double)(allocatedUnits+globalUnits));push((double)Math.max(4096,64L*limit));}
                case CURRENTPACKING -> push(packing);
                case SETPACKING -> packing=bool(pop());
                case PACKEDARRAY -> {
                    int n=size(pop());
                    checkArrayInputs(n,globalAllocation);
                    Object[] values=new Object[n];for(int j=n-1;j>=0;j--){tick();values[j]=popReference();}
                    push(allocated(new PackedArray(values)));
                }
                case RAND -> {
                    // An overflow handler can resume the sequence at the previous checkpoint.
                    if(stack.size()==stack.limit())throw error("stackoverflow");
                    push((double)random.next());
                }
                case SRAND -> random.seed(integer(pop()));
                case RRAND -> push((double)random.state());
                default -> throw new AssertionError(opcode);
            }
        }
        private Set<String> builtInResources(String category){
            if(category.equals("Font"))return STANDARD_FONTS;
            var keys=ResourceCapabilities.named(category,dctDecoder);
            if(languageLevel!=LanguageLevel.LEVEL_2)return keys;
            var result=new HashSet<>(keys);
            result.removeIf(key->!languageLevel.resource(category,key));
            return result;
        }
        private void resourceLookup(Opcode op,String category,Object key){
            var types=languageLevel.types(category);
            boolean supported;
            Object instance=key;
            if(types!=null){
                supported=key instanceof Double n&&PsNumbers.integerRange(n)&&types.contains(n.intValue());
            }else{
                String name=resourceName(key);
                supported=builtInResources(category).contains(name);
                if(op==Opcode.FINDRESOURCE&&supported){
                    if(category.equals("IODevice")){
                        var text=allocated(new PsString(name.length()));
                        writeText(text,0,name);
                        instance=text;
                    }else instance=new Name(name);
                }
            }
            if(op==Opcode.FINDRESOURCE){
                if(!supported)throw error("undefinedresource");
                push(instance);
            }else if(supported){
                push(0d);push(0d);push(true);
            }else push(false);
        }
        // PLRM §§6.3.2–3 and 8.2. The page adapters have no in-RIP trapping
        // engine. Parameter state is still observable and belongs to the job.
        private Dictionary trapping,trapSettings;
        private Dictionary trappingProcedures(){
            if(trapping==null){
                trapping=new Dictionary();
                for(var op:Opcode.values())if(op.trappingOperator())trapping.put(op.text,op);
                trapping.readOnly=true;
                globalObjects.add(trapping);
            }
            return trapping;
        }
        private Dictionary trapParameters(){
            if(trapSettings==null){
                // Device defaults. Table 6.13 defines the types and ranges.
                trapSettings=new Dictionary();
                trapSettings.put("TrapSetName",NullValue.INSTANCE);
                trapSettings.put("Enabled",false);
                trapSettings.put("StepLimit",.1);
                trapSettings.put("TrapWidth",.25);
                trapSettings.put("TrapColorScaling",1d);
                trapSettings.put("BlackDensityLimit",1.6);
                trapSettings.put("BlackColorLimit",1d);
                trapSettings.put("BlackWidth",.5);
                trapSettings.put("SlidingTrapLimit",1d);
                trapSettings.put("ImageToObjectTrapping",false);
                trapSettings.put("ImageInternalTrapping",false);
                trapSettings.put("ImageTrapPlacement",new Name("Normal"));
                trapSettings.put("ImageResolution",300d);
                trapSettings.put("ColorantZoneDetails",new Dictionary());
            }
            return trapSettings;
        }
        private Dictionary trapDictionary(Object value){
            if(!(value instanceof Dictionary d))throw error("typecheck");
            readable(d);
            return d;
        }
        private Dictionary colorantZones(Object value){
            var source=trapDictionary(value);
            var zones=allocated(new Dictionary());
            for(var entry:source.entrySet()){
                tick();
                String key=encodedName(entry.getKey());
                if(!key.isEmpty()&&key.charAt(0)>255)throw error("typecheck");
                var channel=trapDictionary(entry.getValue());
                var copy=allocated(new Dictionary());
                // Only the two parameters of Table 6.15 can be overridden.
                for(String option:List.of("StepLimit","TrapColorScaling"))
                    if(channel.containsKey(option))copy.put(option,trapValue(option,channel.get(option)));
                zones.put(key,copy);
            }
            return zones;
        }
        private Object trapValue(String key,Object value){
            if(value==NullValue.INSTANCE)return value;
            switch(key){
                case "TrapSetName" -> {
                    if(!(value instanceof Name||value instanceof PsString||value instanceof String))throw error("typecheck");
                }
                case "Enabled","ImageToObjectTrapping","ImageInternalTrapping" -> bool(value);
                case "StepLimit","TrapWidth","BlackDensityLimit","BlackWidth" -> {
                    if(number(value)<=0)throw error("rangecheck");
                }
                case "TrapColorScaling","BlackColorLimit","SlidingTrapLimit" -> {
                    double n=number(value);
                    if(n<0||n>1)throw error("rangecheck");
                }
                case "ImageTrapPlacement" -> {
                    if(!(value instanceof Name name))throw error("typecheck");
                    switch(name.text()){
                        case "Normal","Spread","Choke","Center" -> {}
                        default -> throw error("rangecheck");
                    }
                }
                case "ImageResolution" -> integer(value);
                case "ColorantZoneDetails" -> {return colorantZones(value);}
                default -> throw new AssertionError(key);
            }
            return value;
        }
        private void setTrapParameters(){
            var request=trapDictionary(pop());
            var previous=trapParameters();
            boolean shared=globalAllocation;
            // Keep the private snapshot in restorable VM, including a complete
            // replacement of ColorantZoneDetails. Publish only after validation.
            allocationMode(false);
            try{
                var next=allocated(new Dictionary());
                next.putAll(previous);
                for(Object raw:previous.keySet()){
                    tick();String key=encodedName(raw);
                    if(request.containsKey(key))next.put(key,trapValue(key,request.get(key)));
                }
                if(undoLog.active())undoLog.record(()->trapSettings=previous);
                trapSettings=next;
            }finally{allocationMode(shared);}
        }
        private Dictionary currentTrapParameters(){
            var source=trapParameters();
            boolean shared=globalAllocation;
            // Keep string identity without introducing global-to-local links.
            if(!canStoreGlobally(source.get("TrapSetName")))allocationMode(false);
            try{
                var copy=allocated(new Dictionary());
                copy.putAll(source);
                Object details=source.get("ColorantZoneDetails");
                if(details!=NullValue.INSTANCE)copy.put("ColorantZoneDetails",colorantZones(details));
                return copy;
            }finally{allocationMode(shared);}
        }
        private void enumerateResources(String category,int depth){
            Object scratch=pop();var proc=procedure(pop());String pattern=textOperand(pop());
            if(!(scratch instanceof PsString str))throw error("typecheck");
            writable(str);
            var types=languageLevel.types(category);
            if(types!=null){
                if(pattern.equals("*"))looping(()->{
                    for(int type:types){tick();push((double)type);runProcedure(proc,depth+1);}
                });
                return;
            }
            var keys=new TreeSet<>(builtInResources(category));
            var shared=category(category,false,true);
            if(shared!=null)for(Object key:shared.keySet())keys.add(encodedName(key));
            if(!globalAllocation){
                var local=category(category,false,false);
                if(local!=null)for(Object key:local.keySet())keys.add(encodedName(key));
            }
            // PLRM §8.2: each string result is a view of the same caller-owned buffer.
            looping(()->{
                for(String key:keys){
                    tick();
                    if(!matchResource(pattern,key))continue;
                    writable(str);
                    writeText(str,0,key);
                    push(prefix(str,key.length()));
                    runProcedure(proc,depth+1);
                }
            });
        }
        private void resourceOperator(Opcode opcode,int depth){
            String cat=resourceName(pop());
            if(!languageLevel.category(cat))throw error("undefined");
            if(opcode==Opcode.RESOURCEFORALL){enumerateResources(cat,depth);return;}
            if(ResourceCapabilities.implicit(cat)){
                if(opcode==Opcode.DEFINERESOURCE||opcode==Opcode.UNDEFINERESOURCE)throw error("invalidaccess");
                resourceLookup(opcode,cat,pop());
                return;
            }
            if(cat.equals("Font")&&opcode==Opcode.RESOURCESTATUS){
                Object key=lookupKey(pop());
                if(globalFonts.containsKey(key)||!globalAllocation&&fonts.containsKey(key)
                        ||key instanceof String name&&builtInResources(cat).contains(name)){
                    push(0d);push(-1d);push(true);
                }else push(false);
                return;
            }
            if(cat.equals("Font")){
                fontOperator(switch(opcode){
                    case DEFINERESOURCE -> Opcode.DEFINEFONT;
                    case UNDEFINERESOURCE -> Opcode.UNDEFINEFONT;
                    case FINDRESOURCE -> Opcode.FINDFONT;
                    default -> throw new AssertionError(opcode);
                },depth);
                return;
            }
            switch(opcode){
                case DEFINERESOURCE -> {
                    Object value=pop();String key=resourceName(pop());
                    boolean bitmap=cat.equals("CIDFont")&&value instanceof Dictionary d&&Double.valueOf(4).equals(d.get("CIDFontType"));
                    if(bitmap&&languageLevel!=LanguageLevel.COMPATIBILITY){
                        if(globalAllocation)checkGlobalReference(globalFonts,value);
                        prepareFont((Dictionary)value);
                    }else if(bitmap){
                        var font=(Dictionary)value;
                        readable(font);
                        if(!font.containsKey("FontMatrix"))throw error("invalidfont");
                        matrix(font.get("FontMatrix"));
                    }
                    var target=category(cat,true,globalAllocation);
                    putDictionary(target,key,value);
                    if(bitmap)defineBitmapFont((Dictionary)value);
                    push(value);
                }
                case FINDRESOURCE -> {
                    String key=resourceName(pop());
                    var d=resourceCategory(cat,key);
                    if(d!=null){push(d.get(key));break;}
                    if(!languageLevel.resource(cat,key))throw error("undefinedresource");
                    if(cat.equals("Encoding")&&builtInResources(cat).contains(key)){push(system.get(key));break;}
                    if(cat.equals("CMap")&&(key.equals("Identity-H")||key.equals("Identity-V"))){push(cmapResource(key));break;}
                    if(cat.equals("ColorRendering")&&key.equals("DefaultColorRendering")){var crd=new Dictionary();crd.put("ColorRenderingType",1d);crd.readOnly=true;push(crd);break;}
                    if(cat.equals("Category")&&key.equals("Generic")){
                        var generic=new Dictionary();
                        generic.put("Category",new Name("Generic"));
                        generic.put("DefineResource",Opcode.DEFINERESOURCE);
                        generic.put("FindResource",Opcode.FINDRESOURCE);
                        generic.put("UndefineResource",Opcode.UNDEFINERESOURCE);
                        generic.put("ResourceStatus",Opcode.RESOURCESTATUS);
                        generic.put("ResourceForAll",Opcode.RESOURCEFORALL);
                        generic.readOnly=true;globalObjects.add(generic);push(generic);break;
                    }
                    if(cat.equals("ProcSet")&&key.equals("Trapping")){push(trappingProcedures());break;}
                    if(cat.equals("ProcSet")&&key.equals("ColorRendering")){push(colorRenderingProcedures());break;}
                    if(cat.equals("ProcSet")&&key.equals("BitmapFontInit")){push(bitmapProcSet());break;}
                    if(cat.equals("ProcSet")&&key.equals("FontSetInit")){push(fontSetProcSet());break;}
                    if(cat.equals("ProcSet")&&key.equals("CIDInit")){push(cidProcSet());break;}
                    throw error("undefinedresource");
                }
                case RESOURCESTATUS -> {
                    String key=resourceName(pop());
                    if(resourceCategory(cat,key)!=null||builtInResources(cat).contains(key)){
                        push(0d);push(-1d);push(true);
                    }else push(false);
                }
                case UNDEFINERESOURCE -> {
                    String key=resourceName(pop());
                    var local=category(cat,false,false);
                    if(local!=null)removeDictionary(local,key);
                    if(globalAllocation){
                        var shared=category(cat,false,true);
                        if(shared!=null)removeDictionary(shared,key);
                    }
                }
                default -> throw new AssertionError(opcode);
            }
        }
        private void executeFontStream(Object file,int depth){
            if(encryptedInput!=null||depth>=maxExecStack-1)throw error("limitcheck");
            if(dictionaries.size()>=maxDictStack)throw error("dictstackoverflow");
            Lexer.Cursor source;
            if(file instanceof Lexer.Cursor cursor&&cursor==input)source=cursor;
            else if(file instanceof DecodeFilter||file instanceof VirtualFile)
                source=new Lexer.Cursor(()->readFile(file),limit,maxSourceChars);
            else if(file instanceof PsString bytes){
                readable(bytes);
                if(bytes.length()>maxSourceChars)throw error("lexical limit");
                source=new Lexer.Cursor(bytes.reader(),limit,maxSourceChars);
            }else source=new Lexer.Cursor(textOperand(file),limit,maxSourceChars);
            var decoder=new EexecInput(source,this::tick);
            var filtered=new Lexer.Cursor(decoder::read,limit,maxSourceChars);
            var previous=input;
            var saved=new ArrayList<>(dictionaries);
            enter(system);
            encryptedInput=filtered;
            input=filtered;
            try{executeCursor(this,filtered,depth+1);}
            finally{
                resumeInput(previous);
                encryptedInput=null;
                commands.clear();
                dictionaries.clear();
                dictionaries.addAll(saved);
            }
        }
        private Object accessibleFile(Object file){
            if(!isFile(file))throw error("typecheck");
            if(!FileView.readable(file)&&!FileView.writable(file))throw error("invalidaccess");
            return FileView.stream(file);
        }
        private void streamOperator(Opcode opcode,int depth){
            switch(opcode){
                case EEXEC -> executeFontStream(FileView.forReading(pop()),depth);
                case FILTER -> filter();
                case CLOSEFILE -> {
                    Object file=FileView.stream(pop());
                    if(file instanceof OutputFile out)out.close();
                    else if(file instanceof DecodeFilter filter){filter.close();filterCursors.remove(filter);}
                    else if(file instanceof Lexer.Cursor c)closedInputs.add(c);
                    else throw error("typecheck");
                    // A nested string or another file may close an enclosing input.
                    // Let the string finish but never resume the closed file.
                    for(var cursor:runInputs)
                        if(file==FileView.stream(fileOwners.get(cursor)))closedInputs.add(cursor);
                    if(input!=null&&closedInputs.contains(input))input=null;
                }
                case CURRENTFILE -> push(currentFile());
                case READ -> {
                    Object file=pop();if(!isFile(file)) throw error("typecheck");
                    tick();int value=readFile(file);if(value<0) push(false);else {push((double)value);push(true);}
                }
                case READSTRING, READHEXSTRING -> {
                    Object target=pop(),file=pop();
                    if(!(target instanceof PsString s)||!isFile(file)) throw error("typecheck");
                    file=FileView.forReading(file);
                    writable(s);
                    clearNativeFonts();
                    boolean hex=opcode==Opcode.READHEXSTRING;
                    if(!hex&&s.length()==0)throw error("rangecheck");
                    int n=0;
                    if(!hex&&file instanceof DecodeFilter filter&&!filterCursors.containsKey(filter))
                        n=readDecoded(filter,(byte[])s.storageIdentity(),s.storageOffset(),s.length());
                    else if(hex&&file instanceof Lexer.Cursor cursor)n=closedInputs.contains(cursor)?0:cursor.readHexInto(s,this::tick);
                    else{
                        int high=-1;
                        while(n<s.length()){
                            tick();
                            int value=readFile(file);
                            if(value<0)break;
                            if(hex){
                                int digit=Lexer.hexDigit(value);
                                if(digit<0)continue;
                                if(high<0){high=digit;continue;}
                                value=(high<<4)|digit;high=-1;
                            }
                            s.set(n++,value);
                        }
                    }
                    push(prefix(s,n));push(n==s.length());
                }
                case FILE -> {String mode=textOperand(pop()),name=textOperand(pop());push(jobFile(name,mode));}
                case RUN -> {
                    var file=jobFile(textOperand(pop()),"r");
                    try{exitBoundary(()->executeFile(new FileView(file,FileView.Access.NORMAL,true),depth));}
                    finally{file.close();}
                }
                case BYTESAVAILABLE -> push((double)availableFile(pop()));
                case STATUS -> {
                    Object file=FileView.stream(pop());
                    if(file instanceof OutputFile out)push(out.isOpen());
                    else if(file instanceof DecodeFilter f)push(f.isOpen());
                    else if(file instanceof Lexer.Cursor c)push(!closedInputs.contains(c));
                    else {
                        String name=textOperand(file);
                        if(fileSystem==null||!fileSystem.exists(name))push(false);
                        else {int size=fileSystem.read(name).length;push((double)Math.ceilDiv(size,1024));push((double)size);push(0.0);push(0.0);push(true);}
                    }
                }
                case FILEPOSITION -> {Object file=accessibleFile(pop());if(!(file instanceof VirtualFile v))throw error("ioerror");push((double)v.position());}
                case SETFILEPOSITION -> {int position=integer(pop());Object file=accessibleFile(pop());if(!(file instanceof VirtualFile v))throw error("ioerror");v.seek(position);}
                case RESETFILE -> {Object file=accessibleFile(pop());if(file instanceof VirtualFile v)v.reset();}
                case TOKEN -> {
                    Object source=FileView.forReading(pop());Lexer.Cursor cursor;String string=null;
                    if(source instanceof VirtualFile file&&!file.isOpen()||source instanceof Lexer.Cursor c&&closedInputs.contains(c)){
                        push(false);break;
                    }
                    if(source instanceof EncodeFilter)throw error("invalidaccess");
                    if(source instanceof VirtualFile v)cursor=v.cursor();
                    else if(source instanceof DecodeFilter f)cursor=filterCursors.computeIfAbsent(f,k->new Lexer.Cursor(k::readByte,limit,maxSourceChars));
                    else if(source instanceof Lexer.Cursor c)cursor=c;
                    else {
                        string=textOperand(source);cursor=new Lexer.Cursor(string,limit,maxSourceChars);
                        if(languageLevel==LanguageLevel.LEVEL_1&&source instanceof PsString bytes)cursor.literalsFrom(bytes);
                    }
                    Object item=tokenObject(cursor,depth);
                    if(item==null){if(source instanceof VirtualFile file)file.endOfInput();push(false);}
                    else {if(string!=null)push(stringPart(source,cursor.position(),string.length()-cursor.position()));push(item);push(true);}
                }
                case READLINE -> {
                    Object target=pop(),file=pop();if(!(target instanceof PsString s)||!isFile(file))throw error("typecheck");
                    writable(s);clearNativeFonts();int n=0;boolean newline=false;
                    while(true){
                        tick();int value=peekFile(file);if(value<0)break;
                        if(value==10||value==13){readFile(file);if(value==13&&peekFile(file)==10)readFile(file);newline=true;break;}
                        if(n==s.length())throw error("rangecheck");
                        s.set(n++,readFile(file));
                    }
                    push(prefix(s,n));push(newline);
                }
                case WRITE -> {
                    int value=integer(pop());var v=outputFile(pop());
                    if(value<0||value>255)throw error("rangecheck");tick();v.write(value);
                }
                case WRITESTRING, PRINT -> {
                    String value=textOperand(pop());Object file=opcode==Opcode.PRINT?stdout():pop();
                    var v=outputFile(file);
                    for(int i=0;i<value.length();i++){tick();v.write(value.charAt(i)&255);}
                }
                case CURRENTOBJECTFORMAT -> push((double)objectFormat);
                case SETOBJECTFORMAT -> {int format=integer(pop());if(format<0||format>4)throw error("rangecheck");objectFormat=format;}
                case PRINTOBJECT,WRITEOBJECT -> {
                    int tag=integer(pop());Object value=popReference();Object file=opcode==Opcode.PRINTOBJECT?stdout():pop();
                    outputObject(outputFile(file),value,tag);
                }
                case WRITEHEXSTRING -> {
                    String value=textOperand(pop());var v=outputFile(pop());
                    String hex="0123456789abcdef";for(int i=0;i<value.length();i++){tick();int b=value.charAt(i)&255;v.write(hex.charAt(b>>>4));v.write(hex.charAt(b&15));}
                }
                case STACK,PSTACK -> {
                    var items=stack.snapshot();
                    for(int j=items.size()-1;j>=0;j--){printValue(items.get(j),opcode==Opcode.PSTACK,0);printText("\n");}
                }
                case PRINT_VALUE,PRINT_LITERAL -> {printValue(pop(),opcode==Opcode.PRINT_LITERAL,0);printText("\n");}
                case DELETEFILE -> {String name=textOperand(pop());if(fileSystem==null||!ramMounted||unnamedDevice(name))throw error("invalidfileaccess");fileSystem.delete(name);}
                case RENAMEFILE -> {String to=textOperand(pop()),from=textOperand(pop());if(fileSystem==null||!ramMounted||unnamedDevice(from)||unnamedDevice(to))throw error("invalidfileaccess");fileSystem.rename(from,to);}
                case FILENAMEFORALL -> {
                    Object scratch=pop();var proc=procedure(pop());String pattern=textOperand(pop());
                    if(!(scratch instanceof PsString str))throw error("typecheck");writable(str);
                    if(fileSystem==null)throw error("invalidfileaccess");
                    looping(()->{
                        for(String name:fileSystem.names()){
                            tick();
                            if(unnamedDevice(name)||(!ramMounted&&!name.startsWith("%"))||!matchResource(pattern,name))continue;
                            if(name.length()>str.length())throw error("rangecheck");
                            writeText(str,0,name);
                            push(prefix(str,name.length()));runProcedure(proc,depth+1);
                        }
                    });
                }
                case FLUSHFILE -> {
                    Object file=accessibleFile(pop());
                    if(file instanceof EncodeFilter filter)filter.flush();
                    else if(file instanceof VirtualFile v&&!v.isOpen())throw error("invalidaccess");
                    else if(file instanceof VirtualFile v){if(v.isOutput())v.flush();else v.discardInput();}
                    else if(isFile(file)){while(readFile(file)>=0)tick();}
                    else throw error("typecheck");
                }
                case FLUSH -> {if(standardOutput!=null)standardOutput.flush();}
                default -> throw new AssertionError(opcode);
            }
        }
        private void lookupOperator(Opcode opcode){
            switch(opcode){
                case SYSTEMDICT -> push(system);
                case STATUSDICT -> push(status);
                case ISOLATIN1ENCODING -> push(system.get("ISOLatin1Encoding"));
                case GLOBALDICT -> push(global);
                case USERDICT -> push(user);
                case KNOWN -> {
                    Object key=pop(),target=pop();
                    if(!(target instanceof Dictionary d)) throw error("typecheck");
                    readable(d);push(d.containsKey(lookupKey(key)));
                }
                case WHERE -> {
                    Object name=lookupKey(pop());
                    var d=containing(name);
                    if(d!=null) {push(d);push(true);} else push(false);
                }
                case UNDEF -> {
                    Object key=pop(),target=pop();
                    if(!(target instanceof Dictionary d)) throw error("typecheck");
                    d.writable();removeDictionary(d,lookupKey(key));
                }
                case STORE -> {
                    Object value=popReference();
                    Object name=lookupKey(popReference());
                    var d=containing(name);
                    var target=d==null?currentDictionary():d;
                    target.writable();putDictionary(target,name,value);
                }
                case LOAD -> {
                    Object name=lookupKey(pop());
                    var dictionary=containing(name);
                    if(dictionary==null)throw error("undefined: "+name);
                    push(dictionary.get(name));
                }
                case DICT_OPEN -> push(Mark.ARRAY);
                case DICT_CLOSE -> {
                    var items=popMarkedItems();
                    if(items.size()%2!=0) throw error("rangecheck");
                    var dictionary=allocated(new Dictionary(items.size()/2));
                    // PLRM §8.2 models >> as repeated def from the top of the stack.
                    boolean legacy=languageLevel==LanguageLevel.COMPATIBILITY;
                    for(int i=0;i<items.size();i+=2) {
                        int index=legacy?items.size()-1-i:i+1;
                        Object key=lookupKey(items.get(index)),value=items.get(index-1);
                        checkEntry(dictionary,key,value);
                        dictionary.put(key,value);
                    }
                    push(dictionary);
                }
                case ARRAY_CLOSE -> {
                    var items=popMarkedItems();
                    Collections.reverse(items);
                    if(globalAllocation)for(Object item:items){
                        if(!canStoreGlobally(item))throw error("invalidaccess");
                    }
                    push(allocated(new PsArray(items.toArray())));
                }
                default -> throw new AssertionError(opcode);
            }
        }
        private ArrayList<Object> popMarkedItems(){
            var items=new ArrayList<Object>();
            while(!stack.isEmpty()&&ExecutionOverride.data(stack.peek())!=Mark.ARRAY){tick();items.add(popReference());}
            if(stack.isEmpty())throw error("unmatchedmark");
            pop();
            return items;
        }
        private static List<?> arrayItems(Object value){
            if(value instanceof Procedure proc)return proc.body;
            if(value instanceof List<?> array)return array;
            throw error("typecheck");
        }
        // PLRM §§3.3, 3.7.2 and 8.2. Validate every global reference
        // before any store. A failed transfer must leave aliases unchanged.
        private void checkArrayInputs(int count,boolean globalTarget){
            if(stack.size()<count)throw error("stackunderflow");
            if(globalTarget)for(int i=0;i<count;i++){
                tick();
                if(!canStoreGlobally(stack.inspect(i)))throw error("invalidaccess");
            }
        }
        // The source and destination can be overlapping views of the same
        // procedure or literal array, including through cvlit and cvx.
        private int copyArray(Object source,Object target,int index){
            List<?> from=arrayItems(source),to=arrayItems(target);
            readable(source);
            writable(target);
            int count=from.size();
            if(index>to.size()-count)throw error("rangecheck");
            boolean globalTarget=globalObject(target);
            for(int i=0;i<count;i++){
                tick();
                if(globalTarget)checkGlobalReference(target,from.get(i));
            }
            if(!undoLog.active()&&!globalTarget&&source instanceof PsArray src&&target instanceof PsArray dst){
                clearNativeFonts();
                dst.copyFrom(index,src);
            }else{
                Object[] values=from.toArray();
                for(int i=0;i<count;i++){
                    if(target instanceof Procedure proc)writeProcedure(proc,index+i,values[i]);
                    else setArray(to,index+i,values[i]);
                }
            }
            return count;
        }
        private void compositeOperator(Opcode opcode){
            switch(opcode){
                case STRING -> {
                    int length=size(pop());
                    if(length>remaining)throw error("execution limit");
                    remaining-=length;
                    push(allocated(new PsString(length)));
                }
                case ARRAY -> {
                    int n=size(pop());
                    if(n>remaining)throw error("execution limit");
                    remaining-=n;
                    var data=new Object[n];Arrays.fill(data,NullValue.INSTANCE);push(allocated(new PsArray(data)));
                }
                case ALOAD -> {
                    Object target=pop();
                    List<?> items=arrayItems(target);
                    readable(target);
                    if(items.size()>=stack.limit()-stack.size())throw error("stackoverflow");
                    for(Object item:items){tick();push(item);}
                    push(target);
                }
                case ASTORE -> {
                    Object target=pop();
                    List<?> items=arrayItems(target);
                    writable(target);
                    checkArrayInputs(items.size(),globalObject(target));
                    for(int i=items.size()-1;i>=0;i--){
                        tick();
                        if(target instanceof Procedure proc)writeProcedure(proc,i,popReference());
                        else setArray(items,i,popReference());
                    }
                    push(target);
                }
                case LENGTH -> {
                    Object o=pop();readable(o);
                    if (o instanceof Name name) push((double)name.text().length());
                    else if(o instanceof Command command) push((double)command.text().length());
                    else if (o instanceof Procedure p) push((double)p.body.size());
                    else if (o instanceof List<?> a) push((double)a.size());
                    else if (o instanceof Dictionary d) push((double)d.size());
                    else if (o instanceof String s) push((double)s.length());
                    else if(o instanceof PsString s) push((double)s.length());
                    else throw error("typecheck");
                }
                case MAXLENGTH -> {Object value=pop();if(!(value instanceof Dictionary d))throw error("typecheck");readable(d);push((double)d.maximumLength());}
                case SEARCH,ANCHORSEARCH -> {
                    Object pattern=pop(),target=pop();
                    int length=readableStringSize(target),count=readableStringSize(pattern);
                    int at=searchString(target,length,pattern,count,opcode==Opcode.ANCHORSEARCH);
                    if(at<0){push(target);push(false);break;}
                    push(stringPart(target,at+count,length-at-count));
                    push(stringPart(target,at,count));
                    if(opcode==Opcode.SEARCH)push(stringPart(target,0,at));
                    push(true);
                }
                case GETINTERVAL -> {
                    Object lengthOperand=pop(),startOperand=pop(),target=pop();
                    int count=size(lengthOperand),index=size(startOperand);
                    readable(target);
                    if(target instanceof Procedure proc){
                        var cells=proc.sharedCells();
                        if(index>cells.size()||count>cells.size()-index)throw error("rangecheck");
                        push(executableView(proc,cells.subList(index,index+count)));
                    }else if(target instanceof List<?> a) {
                        if(index>a.size()||count>a.size()-index) throw error("rangecheck");
                        push(arrayView(a,index,index+count));
                    } else if(target instanceof String||target instanceof PsString) {
                        int length=target instanceof PsString bytes?bytes.length():((String)target).length();
                        if(index>length||count>length-index)throw error("rangecheck");
                        push(stringPart(target,index,count));
                    } else throw error("typecheck");
                }
                case PUTINTERVAL -> {
                    Object source=pop(),startOperand=pop(),target=pop();
                    int index=size(startOperand);
                    if(target instanceof PsString str){
                        if(source instanceof PsString bytes){
                            readable(bytes);writable(str);copyString(bytes,str,index);
                        }else{
                            String data=textOperand(source);writable(str);writeText(str,index,data);
                        }
                        break;
                    }
                    copyArray(source,target,index);
                }
                case GET -> {
                    Object key=pop(), target=pop();
                    try {readable(target);
                    if(target instanceof Procedure p) {int i=size(key);if(i>=p.body.size())throw error("rangecheck");push(p.body.get(i));}
                    else if(target instanceof PsString s) {int i=size(key);if(i>=s.length()) throw error("rangecheck");push((double)s.get(i));}
                    else if(target instanceof String s) {int i=size(key);if(i>=s.length()) throw error("rangecheck");push((double)s.charAt(i));}
                    else if (target instanceof List<?> a) {
                        int i=size(key);
                        if (i>=a.size()) throw error("rangecheck");
                        push(a.get(i));
                    } else if (target instanceof Dictionary d) {
                        Object name=lookupKey(key);
                        if (!d.containsKey(name)) throw error("undefined: "+name);
                        push(d.get(name));
                    } else throw error("typecheck");
                    } catch(IllegalArgumentException e){
                        if(input==null)throw e;
                        throw new IllegalArgumentException(e.getMessage()+" [get target="+target.getClass().getSimpleName()+", key="+key.getClass().getSimpleName()+"]",e);
                    }
                }
                case PUT -> {
                    Object item=popReference(),key=popReference(),target=pop();
                    if(target instanceof Procedure p){
                        writable(p);int index=size(key);if(index>=p.body.size())throw error("rangecheck");
                        writeProcedure(p,index,item);
                    }
                    else if (target instanceof Dictionary d) {d.writable();putDictionary(d,lookupKey(key),item);}
                    else if(target instanceof PsString s) {int i=size(key),b=integer(item);if(i>=s.length()||b<0||b>255) throw error("rangecheck");writable(s);clearNativeFonts();s.set(i,b);}
                    else if (target instanceof List<?> a) {
                        int i=size(key);
                        if (i>=a.size()) throw error("rangecheck");
                        setArray(a,i,item);
                    } else throw error("typecheck");
                }
                default -> throw new AssertionError(opcode);
            }
        }
        private void graphicsStateOperator(Opcode opcode,int depth){
            switch(opcode){
                case SAVE -> saveVm();
                case RESTORE -> restoreVm(pop(),depth);
                case GSTATE -> push(allocated(new GState(new GStateValue())));
                case CURRENTGSTATE -> {
                    Object ref=popReference();
                    if(!(ExecutionOverride.data(ref) instanceof GState g))throw error("typecheck");
                    writable(g);
                    g.value().replace(graphics.snapshot(),currentFont);
                    push(ref);
                }
                case SETGSTATE -> {
                    if(!(pop() instanceof GState g))throw error("typecheck");
                    readable(g);
                    var target=g.value().saved;
                    var font=g.value().font;
                    boolean switching=deactivateFor(target,depth);
                    graphics.apply(target);currentFont=font;
                    if(switching)reactivatePage(depth);
                }
                case CLIPSAVE -> graphics.clipSave();
                case CLIPRESTORE -> {
                    var boundary=graphicsBoundary(false);
                    graphics.clipRestore(boundary==null?null:boundary.graphics().state());
                }
                case NULLDEVICE -> {if(glyphMetrics!=null||paintingPattern)throw error("invalidaccess");graphics.nullDevice();}
                case SETBBOX -> {double y1=stack.popNumber(),x1=stack.popNumber(),y0=stack.popNumber(),x0=stack.popNumber();graphics.setBounds(x0,y0,x1,y1);}
                case CURRENTSTROKEADJUST -> push(graphics.strokeAdjust());
                case SETSTROKEADJUST -> graphics.strokeAdjust(bool(pop()));
                case CURRENTSMOOTHNESS -> stack.pushReal(graphics.smoothness());
                case SETSMOOTHNESS -> graphics.smoothness(stack.popNumber());
                case UCACHE -> { /* optional caching hint; no cached geometry required */ }
                case UPATH -> push(exportUserPath(bool(pop())));
                case UAPPEND -> {
                    var saved=graphics.snapshot();
                    try {
                        graphics.beginAppend();
                        parseUserPath(pop());
                        graphics.checkPathLimit(limit);
                        graphics.endAppend(saved);
                        graphics.setMatrix(saved.matrix());
                    } catch(IllegalArgumentException ex) {
                        graphics.apply(saved);
                        throw ex;
                    }
                }
                case UFILL,UEOFILL,USTROKE,USTROKEPATH -> {
                    Object value=pop();GraphicsModel.Matrix optional=null;
                    if((opcode==Opcode.USTROKE||opcode==Opcode.USTROKEPATH)&&value instanceof List<?> a&&a.size()==6&&a.stream().allMatch(PsNumbers::numeric)){optional=matrix(value);value=pop();}
                    var path=userPath(value);var saved=graphics.snapshot();
                    try{graphics.replacePath(path);if(optional!=null)graphics.concat(optional);
                        if(opcode==Opcode.USTROKEPATH){path=strokeOutline(path);}
                        else paintCurrent(opcode==Opcode.USTROKE?GraphicsModel.Paint.STROKE:opcode==Opcode.UEOFILL?GraphicsModel.Paint.EVEN_ODD_FILL:GraphicsModel.Paint.FILL,depth);
                    }finally{graphics.apply(saved);}
                    if(opcode==Opcode.USTROKEPATH){var all=new ArrayList<>(graphics.currentPath());all.addAll(path);graphics.replacePath(all);}
                }
                case INFILL,INEOFILL,INSTROKE -> {Object region=pop();var path=graphics.currentPath();if(opcode==Opcode.INSTROKE)path=strokeOutline(path);push(hit(path,opcode==Opcode.INEOFILL,region));}
                case INUFILL,INUEOFILL,INUSTROKE -> {Object pathObj=pop();var path=userPath(pathObj);if(opcode==Opcode.INUSTROKE)path=strokeOutline(path);push(hit(path,opcode==Opcode.INUEOFILL,pop()));}
                case EXECFORM -> {Object value=pop();if(!(value instanceof Dictionary d))throw error("typecheck");executeForm(d,depth);}
                case GSAVE -> {graphics.save();savedFonts.add(selection());}
                case GRESTORE, GRESTOREALL -> restoreGraphics(opcode==Opcode.GRESTOREALL,depth);
                default -> throw new AssertionError(opcode);
            }
        }
        private void pathOperator(Opcode opcode,int depth){
            switch(opcode){
                case NEWPATH -> graphics.clear();
                case PATHFORALL -> {
                    var close=procedure(pop());var curve=procedure(pop());var line=procedure(pop());var move=procedure(pop());
                    if(noAccessObjects.contains(move)||noAccessObjects.contains(line)
                            ||noAccessObjects.contains(curve)||noAccessObjects.contains(close))throw error("invalidaccess");
                    graphics.checkPathAccess();
                    var path=graphics.normalizedPath();
                    if(path.isEmpty())return;
                    var inverse=graphics.inverseMatrix();
                    looping(()->{for(var segment:path){
                        tick();
                        switch(segment){
                            case GraphicsModel.Move m->{pushPoint(inverse,m.point());runProcedure(move,depth+1);}
                            case GraphicsModel.Line l->{pushPoint(inverse,l.point());runProcedure(line,depth+1);}
                            case GraphicsModel.Curve c->{pushPoint(inverse,c.first());pushPoint(inverse,c.second());pushPoint(inverse,c.end());runProcedure(curve,depth+1);}
                            case GraphicsModel.Close ignored->runProcedure(close,depth+1);
                        }
                    }});
                }
                case FLATTENPATH -> graphics.flattenPath();
                case REVERSEPATH -> graphics.reversePath();
                case SETFLAT -> graphics.flatness(stack.popNumber());
                case CURRENTFLAT -> stack.pushReal(graphics.flatness());
                case PATHBBOX -> {for(double coordinate:graphics.pathBounds()) stack.pushReal(coordinate);}
                case CURRENTPOINT -> pushCoordinates(graphics.currentPoint());
                case RMOVETO -> {double y=stack.popNumber(),x=stack.popNumber();graphics.relativeMove(x,y);}
                case RLINETO -> {double y=stack.popNumber(),x=stack.popNumber();graphics.relativeLine(x,y);}
                case MOVETO -> { double y=stack.popNumber(),x=stack.popNumber(); graphics.move(x,y); }
                case LINETO -> { double y=stack.popNumber(),x=stack.popNumber(); graphics.line(x,y); }
                case CURVETO,RCURVETO -> {
                    double y3=stack.popNumber(),x3=stack.popNumber(),y2=stack.popNumber(),x2=stack.popNumber(),y1=stack.popNumber(),x1=stack.popNumber();
                    if(opcode==Opcode.RCURVETO)graphics.relativeCurve(x1,y1,x2,y2,x3,y3);
                    else graphics.curve(x1,y1,x2,y2,x3,y3);
                }
                case ARC,ARCN -> {
                    double to=stack.popNumber(),from=stack.popNumber(),radius=stack.popNumber(),y=stack.popNumber(),x=stack.popNumber();
                    graphics.arc(x,y,radius,from,to,opcode==Opcode.ARCN,remaining);
                }
                case ARCT, ARCTO -> {
                    double radius=stack.popNumber(),y2=stack.popNumber(),x2=stack.popNumber(),y1=stack.popNumber(),x1=stack.popNumber();
                    var tangents=graphics.tangentArc(x1,y1,x2,y2,radius);
                    if(opcode==Opcode.ARCTO)for(double value:tangents){
                        if(languageLevel==LanguageLevel.COMPATIBILITY)push(value);
                        else stack.pushReal(value);
                    }
                }
                case CLOSEPATH -> graphics.close();
                default -> throw new AssertionError(opcode);
            }
        }
        // PLRM §6.2.6. A page count belongs to a device activation, not to
        // the graphics stack or to the number of copies physically emitted.
        private int pageCount;
        private boolean inPageProcedure;
        private Procedure defaultInstall,defaultBeginPage,defaultEndPage;

        private void pageOperationAllowed(){
            if(glyphMetrics!=null||paintingPattern)throw error("invalidaccess");
            if(inPageProcedure)throw error("undefined");
        }
        private void pageProcedure(Procedure procedure,int depth){
            inPageProcedure=true;
            try{runProcedure(procedure,depth+1);}
            finally{inPageProcedure=false;}
        }
        private void beginPage(int depth){
            var begin=graphics.device().beginPage();
            if(begin!=null){
                push(pageCount);
                pageProcedure(begin,depth);
            }
        }
        private boolean endPage(int reason,int depth){
            var end=graphics.device().endPage();
            if(end==null)return reason!=2;
            push(pageCount);
            push(reason);
            pageProcedure(end,depth);
            return bool(pop());
        }
        private void outputPage(boolean copy,int depth){
            pageOperationAllowed();
            if(!graphics.hasPageDevice()){
                if(!copy)graphics.initGraphics();
                return;
            }
            boolean legacyCopy=copy&&languageLevel.number()<3;
            if(endPage(legacyCopy?1:0,depth)){
                graphics.emitCopies(outputCopies());
                if(!copy||copyPageMode==CopyPageMode.ERASE_LEVEL_3)graphics.erasePage();
            }
            if(!copy)graphics.initGraphics();
            if(!legacyCopy)pageCount++;
            beginPage(depth);
            graphics.pageBoundary();
        }
        private void deactivatePage(int depth){
            if(endPage(2,depth))graphics.emitCopies(outputCopies());
        }
        private boolean deactivateFor(GraphicsState.Saved target,int depth){
            if(inPageProcedure&&target.device()!=graphics.device())throw error("undefined");
            if(target.nullDevice()||!graphics.hasPageDevice()||target.device()==graphics.device())return false;
            pageOperationAllowed();
            deactivatePage(depth);
            return true;
        }
        private void reactivatePage(int depth){
            graphics.erasePage();
            pageCount=0;
            beginPage(depth);
            graphics.deviceActivated();
        }
        private Procedure pageParameter(Object value){
            var proc=procedure(value);
            if(noAccessObjects.contains(proc))throw error("invalidaccess");
            return proc;
        }
        // PLRM §6.2.7. Merge policy changes before handling the rest of the
        // request. This virtual device has no operator panel or physical trays.
        private PageDevice.Policies mergePolicies(PageDevice.Policies prior,Object value){
            if(!(value instanceof Dictionary changes))throw error("typecheck");
            readable(changes);
            var codes=new HashMap<String,Integer>();
            for(var entry:prior.codes().entrySet()){
                tick();
                codes.put(entry.getKey(),entry.getValue());
            }
            var report=prior.report();
            for(var entry:changes.entrySet()){
                tick();
                String key=encodedName(entry.getKey());
                if(key.equals("PolicyReport"))report=pageParameter(entry.getValue());
                else{
                    int max=key.equals("PageSize")?(languageLevel.number()==3?7:6):2;
                    codes.put(key,parameterInt(entry.getValue(),0,max));
                }
            }
            if(codes.size()>65534)throw error("limitcheck: page policies");
            return new PageDevice.Policies(codes,report);
        }
        private Dictionary policySnapshot(PageDevice.Policies policies){
            var d=allocated(new Dictionary());
            for(var entry:policies.codes().entrySet()){
                tick();
                d.put(entry.getKey(),entry.getValue().doubleValue());
            }
            d.put("PolicyReport",policies.report()==null?defaultBeginPage:policies.report());
            makeReadonly(d);
            return d;
        }
        private PageDevice pageRequest(Dictionary request,Dictionary ignored){
            readable(request);
            var prior=graphics.hasPageDevice()?graphics.device():PageDevice.DEFAULT;
            var policies=prior.policies();
            if(request.containsKey("Policies")){
                try{policies=mergePolicies(policies,request.get("Policies"));}
                catch(IllegalArgumentException ex){throw new ParameterError("Policies",ex);}
            }
            var size=prior.media();
            int copies=prior.copies(),orientation=prior.orientation();
            Boolean duplex=prior.duplex();
            boolean tumble=prior.tumble();
            var offset=prior.offset();
            var name=prior.name();
            var install=prior.install();
            var begin=prior.beginPage();
            var end=prior.endPage();
            for(var entry:request.entrySet()){
                tick();
                String key=encodedName(entry.getKey());
                Object value=entry.getValue();
                try{
                    switch(key){
                        case "Install" -> install=pageParameter(value);
                        case "BeginPage" -> begin=pageParameter(value);
                        case "EndPage" -> end=pageParameter(value);
                        case "PageSize" -> {
                            var v=numberArray(value,2);
                            size=new GraphicsModel.PageSize(v[0],v[1]);
                        }
                        case "NumCopies" -> copies=value==NullValue.INSTANCE?0:parameterInt(value,1,100);
                        case "Orientation" -> orientation=parameterInt(value,0,3);
                        case "Duplex" -> duplex=bool(value);
                        case "Tumble" -> tumble=bool(value);
                        case "PageOffset" -> {
                            var pair=numberArray(value,2);
                            offset=new GraphicsModel.Point(pair[0],pair[1]);
                        }
                        case "PageDeviceName" -> {
                            if(!(value instanceof Name n))throw error("typecheck");
                            name=n;
                        }
                        // The host chooses the actual raster resolution and printable viewport.
                        case "HWResolution" -> {
                            var dpi=numberArray(value,2);
                            if(dpi[0]<=0||dpi[1]<=0)throw error("rangecheck");
                        }
                        case "ImagingBBox" -> {if(value!=NullValue.INSTANCE)numberArray(value,4);}
                        case "Policies" -> { /* merged above */ }
                        default -> {
                            // Reject by default. Ignoring an unknown request never
                            // installs the key or grants a capability to the job.
                            if(policies.action(key)!=1)throw error("configurationerror: unsupported page device key: "+key);
                            ignored.put(key,1d);
                        }
                    }
                }catch(IllegalArgumentException ex){throw new ParameterError(key,ex);}
            }
            return new PageDevice(size,copies,orientation,duplex,tumble,offset,name,install,begin,end,null,policies);
        }
        private void setPageDevice(int depth){
            pageOperationAllowed();
            if(!(pop() instanceof Dictionary request))throw error("typecheck");
            var ignored=new Dictionary();
            var next=pageRequest(request,ignored);
            if(graphics.hasPageDevice())deactivatePage(depth);
            graphics.pageDevice(next);
            if(next.install()!=null){
                pageProcedure(next.install(),depth);
                graphics.installedMatrix();
            }
            graphics.erasePage();
            graphics.initGraphics();
            pageCount=0;
            beginPage(depth);
            graphics.deviceActivated();
            if(!ignored.isEmpty()&&next.policies().report()!=null){
                // PolicyReport runs after BeginPage and may call setpagedevice.
                push(allocated(ignored));
                runProcedure(next.policies().report(),depth+1);
            }
        }
        private Dictionary currentPageDevice(){
            var device=graphics.device();
            boolean shared=globalAllocation;
            if(!canStoreGlobally(device.install())||!canStoreGlobally(device.beginPage())||!canStoreGlobally(device.endPage())||
                    !canStoreGlobally(device.policies().report()))
                allocationMode(false);
            try{
                var d=allocated(new Dictionary());
                if(graphics.hasPageDevice()&&glyphMetrics==null){
                    if(defaultInstall==null){
                        defaultInstall=builtInProcedure();
                        defaultBeginPage=builtInProcedure(Opcode.POP);
                        defaultEndPage=builtInProcedure(Opcode.EXCH,Opcode.POP,2d,Opcode.NE);
                    }
                    d.put("Policies",policySnapshot(device.policies()));
                    d.put("Install",device.install()==null?defaultInstall:device.install());
                    d.put("BeginPage",device.beginPage()==null?defaultBeginPage:device.beginPage());
                    d.put("EndPage",device.endPage()==null?defaultEndPage:device.endPage());
                    if(device.name()!=null)d.put("PageDeviceName",device.name());
                    var size=device.pageSize();
                    d.put("PageSize",allocated(new PsArray(new Object[]{size.width(),size.height()})));
                    d.put("NumCopies",device.copies()==0?NullValue.INSTANCE:(double)device.copies());
                    d.put("Orientation",(double)device.orientation());
                    var offset=device.offset();
                    d.put("PageOffset",allocated(new PsArray(new Object[]{offset.x(),offset.y()})));
                    d.put("Duplex",Boolean.TRUE.equals(device.duplex()));
                    d.put("Tumble",device.tumble());
                }
                makeReadonly(d);
                return d;
            }finally{allocationMode(shared);}
        }
        private void pageOperator(Opcode opcode,int depth){
            switch(opcode){
                case SHOWPAGE, COPYPAGE -> outputPage(opcode==Opcode.COPYPAGE,depth);
                case ERASEPAGE -> {
                    if(glyphMetrics!=null||paintingPattern)throw error("invalidaccess");
                    if(graphics.hasPageDevice())graphics.erasePage();
                }
                case INITCLIP -> graphics.initClip();
                case CLIPPATH -> graphics.clipPathOutline(clipResolver,limit);
                case INITGRAPHICS -> graphics.initGraphics();
                case CURRENTPAGEDEVICE -> push(currentPageDevice());
                case SETPAGEDEVICE -> setPageDevice(depth);
                case STROKE -> paintCurrent(GraphicsModel.Paint.STROKE,depth);
                case STROKEPATH -> graphics.replacePath(strokeOutline(graphics.currentPath()));
                case FILL -> paintCurrent(GraphicsModel.Paint.FILL,depth);
                case RECTCLIP -> graphics.rectClip(rectangleOperands());
                case IMAGE -> rasterImage(RasterImage.Format.GRAY8,depth);
                case COLORIMAGE -> colorImage(depth);
                case IMAGEMASK -> rasterImage(RasterImage.Format.MASK8,depth);
                case RECTFILL -> paintRectangles(GraphicsModel.Paint.FILL,depth);
                case RECTSTROKE -> paintRectangles(GraphicsModel.Paint.STROKE,depth);
                case CLIP -> graphics.clip(false);
                case EOCLIP -> graphics.clip(true);
                case EOFILL -> paintCurrent(GraphicsModel.Paint.EVEN_ODD_FILL,depth);
                default -> throw new AssertionError(opcode);
            }
        }
        // PLRM §7.1.3. These procedures belong to a ProcSet, outside systemdict.
        private Dictionary colorRenderingSet;
        private Procedure builtInProcedure(Object... body){
            var p=new Procedure(List.of(body));
            globalObjects.add(p);
            readOnlyObjects.add(p);
            return p;
        }
        private Procedure deviceNameProcedure(Opcode query,String key){
            var name=new Name(key);
            return builtInProcedure(query,Opcode.DUP,name,Opcode.KNOWN,
                    builtInProcedure(name,Opcode.GET),builtInProcedure(Opcode.POP,new Name("none")),Opcode.IFELSE);
        }
        private Dictionary colorRenderingProcedures(){
            if(colorRenderingSet==null){
                var d=new Dictionary();
                d.put("GetPageDeviceName",deviceNameProcedure(Opcode.CURRENTPAGEDEVICE,"PageDeviceName"));
                d.put("GetHalftoneName",deviceNameProcedure(Opcode.CURRENTHALFTONE,"HalftoneName"));
                d.put("GetSubstituteCRD",builtInProcedure(Opcode.DUP,Opcode.TYPE,new Name("nametype"),Opcode.EQ,
                        builtInProcedure(Opcode.POP),builtInProcedure(Opcode.CVN,Opcode.POP),Opcode.IFELSE,
                        new Name("DefaultColorRendering")));
                d.readOnly=true;
                globalObjects.add(d);
                colorRenderingSet=d;
            }
            return colorRenderingSet;
        }
        private Name renderingName(Dictionary set,String key,int depth){
            if(!set.containsKey(key))throw error("undefined");
            executeValue(procedure(set.get(key)),depth);
            if(!(pop() instanceof Name name))throw error("typecheck");
            return name;
        }
        private void findColorRendering(int depth){
            Object intent=pop();
            String prefix=resourceName(intent);
            var category=resourceCategory("ProcSet","ColorRendering");
            Object value=category==null?colorRenderingProcedures():category.get("ColorRendering");
            if(!(value instanceof Dictionary set))throw error("typecheck");
            readable(set);
            Name device=renderingName(set,"GetPageDeviceName",depth);
            Name screen=renderingName(set,"GetHalftoneName",depth);
            String key=prefix+"."+device.text()+"."+screen.text();
            if(resourceCategory("ColorRendering",key)!=null){
                push(new Name(key));push(true);
            }else{
                push(intent);
                push(renderingName(set,"GetSubstituteCRD",depth));push(false);
            }
        }
        // PLRM §§7.2 and 8.2. Device queries operate on logical components.
        // Keep the historical preview-based queries in compatibility mode.
        private boolean canQueryDeviceColor(){
            if(languageLevel==LanguageLevel.COMPATIBILITY)return true;
            if(graphics.patternSpace())return false;
            return !(graphics.colors().customSpace instanceof ColorDefinition d)||d.deviceEquivalent();
        }
        private double currentGray(){
            if(!canQueryDeviceColor())return 0;
            if(graphics.space()!=GraphicsState.Space.DeviceCMYK||languageLevel==LanguageLevel.COMPATIBILITY)
                return graphics.gray();
            double[] v=graphics.cmyk();
            return 1-Math.min(1,.30*v[0]+.59*v[1]+.11*v[2]+v[3]);
        }
        private GraphicsModel.Color currentRgb(){
            if(!canQueryDeviceColor())return new GraphicsModel.Color(0,0,0);
            if(graphics.space()!=GraphicsState.Space.DeviceCMYK||languageLevel==LanguageLevel.COMPATIBILITY)
                return graphics.color();
            double[] v=graphics.cmyk();
            return GraphicsModel.Color.fromCmyk(v[0],v[1],v[2],v[3]);
        }
        private void colorOperator(Opcode opcode,int depth){
            switch(opcode){
                case CURRENTLINEWIDTH -> stack.pushReal(graphics.width());
                case CURRENTMITERLIMIT -> stack.pushReal(graphics.miterLimit());
                case CURRENTLINECAP -> push((double)graphics.lineCap());
                case CURRENTLINEJOIN -> push((double)graphics.lineJoin());
                case CURRENTGRAY -> stack.pushReal(currentGray());
                case CURRENTCMYKCOLOR -> {for(double component:canQueryDeviceColor()?graphics.cmyk():new double[4])stack.pushReal(component);}
                case CURRENTCOLORSPACE -> {
                    if(graphics.colors().customSpace instanceof ColorDefinition d){push(allocated(new PsArray(d.source().toArray())));break;}
                    var values=new ArrayList<Object>();values.add(new Name(graphics.patternSpace()?"Pattern":graphics.space().name()));
                    if(graphics.patternSpace()&&graphics.patternBase()!=null)values.add(new Name(graphics.patternBase().name()));
                    push(allocated(values));
                }
                case SETTRANSFER -> {var t=tone(procedure(pop()),false);graphics.colors().transfer=new ToneMapping.Transfer(t,t,t,t);}
                case CURRENTTRANSFER -> push(graphics.colors().transfer.gray.procedure);
                case SETCOLORTRANSFER -> {
                    var g=procedure(pop());var b=procedure(pop());var green=procedure(pop());var r=procedure(pop());
                    var tr=tone(r,false);var tg=tone(green,false);var tb=tone(b,false);var tgray=tone(g,false);
                    graphics.colors().transfer=new ToneMapping.Transfer(tr,tg,tb,tgray);
                }
                case CURRENTCOLORTRANSFER -> {var t=graphics.colors().transfer;push(t.red.procedure);push(t.green.procedure);push(t.blue.procedure);push(t.gray.procedure);}
                case SETBLACKGENERATION -> graphics.colors().black=tone(procedure(pop()),false);
                case CURRENTBLACKGENERATION -> push(graphics.colors().black.procedure);
                case SETUNDERCOLORREMOVAL -> graphics.colors().under=tone(procedure(pop()),true);
                case CURRENTUNDERCOLORREMOVAL -> push(graphics.colors().under.procedure);
                case SETOVERPRINT -> graphics.colors().overprint=bool(pop());
                case CURRENTOVERPRINT -> push(graphics.colors().overprint);
                case SETOVERPRINTMODE -> graphics.colors().overprintMode=bool(pop());
                case CURRENTOVERPRINTMODE -> push(graphics.colors().overprintMode);
                case SETSCREEN -> {Object spot=pop(),angle=pop(),freq=pop();var screen=screen(freq,angle,spot);sampleSpot(screen,executionFrames.size());graphics.colors().screens=List.of(screen,screen,screen,screen);graphics.colors().halftone=null;graphics.colors().threshold=null;}
                case CURRENTSCREEN -> {var screen=screens().getLast();stack.pushReal(screen.frequency());stack.pushReal(screen.angle());push(screen.spot());}
                case SETCOLORSCREEN -> {
                    var result=new ArrayList<GraphicsState.ColorSetup.Screen>();
                    for(int i=0;i<4;i++){Object spot=pop(),angle=pop(),freq=pop();result.add(screen(freq,angle,spot));}
                    Collections.reverse(result);graphics.colors().screens=List.copyOf(result);graphics.colors().halftone=null;graphics.colors().threshold=null;
                }
                case CURRENTCOLORSCREEN -> {for(var screen:screens()){stack.pushReal(screen.frequency());stack.pushReal(screen.angle());push(screen.spot());}}
                case SETHALFTONE -> {Object value=pop();if(!(value instanceof Dictionary d))throw error("typecheck");setHalftone(d);}
                case CURRENTHALFTONE -> push(halftone());
                case FINDCOLORRENDERING -> findColorRendering(depth);
                case SETCOLORRENDERING -> installColorRendering(pop());
                case CURRENTCOLORRENDERING -> {Object value=graphics.colors().rendering;if(value==null){var d=new Dictionary();d.put("ColorRenderingType",1d);value=d;}push(value);}
                case SETCOLORSPACE -> {
                    checkColorChange();Object value=pop();if(value instanceof List<?> array){
                        readable(array);
                        if(array.size()==2&&array.getFirst() instanceof Name n&&n.text().equals("Pattern")){
                            Object base=array.get(1);
                            if(base instanceof List<?> nested&&nested.size()==1){readable(nested);base=nested.getFirst();}
                            if(!(base instanceof Name device))throw error("rangecheck: pattern base");
                            try{graphics.setPatternSpace(GraphicsState.Space.valueOf(device.text()));}
                            catch(IllegalArgumentException ex){throw error("rangecheck: pattern base");}
                            break;
                        }
                        if(array.size()>1){var definition=customColor(array);double[] defaults=new double[definition.inputs()];if(definition.tint()!=null)Arrays.fill(defaults,1);setCustomColor(definition,defaults);break;}
                        if(array.size()!=1)throw error("rangecheck");value=array.getFirst();
                    }
                    if(!(value instanceof Name name))throw error("typecheck");
                    if(name.text().equals("Pattern")){graphics.setPatternSpace(null);break;}
                    try{graphics.space(GraphicsState.Space.valueOf(name.text()));}catch(IllegalArgumentException ex){throw error("rangecheck: unsupported color space");}
                }
                case CURRENTCOLOR -> {
                    if(graphics.colors().customSpace instanceof ColorDefinition d){
                        for(double v:graphics.colors().customComponents){
                            if(d.lookup()!=null)push(v);else stack.pushReal(v);
                        }
                        break;
                    }
                    boolean pattern=graphics.patternSpace();
                    if(pattern&&graphics.pattern()==null)throw error("undefinedresult");
                    if(!pattern||graphics.patternBase()!=null)switch(graphics.space()){
                        case DeviceGray -> stack.pushReal(graphics.gray());
                        case DeviceRGB -> {var c=graphics.color();stack.pushReal(c.red());stack.pushReal(c.green());stack.pushReal(c.blue());}
                        case DeviceCMYK -> {for(double component:graphics.cmyk())stack.pushReal(component);}
                    }
                    if(pattern)push(graphics.pattern().definition());
                }
                case SETCOLOR -> {
                    checkColorChange();if(graphics.colors().customSpace instanceof ColorDefinition d){var values=new double[d.inputs()];for(int j=values.length-1;j>=0;j--)values[j]=stack.popNumber();setCustomColor(d,values);break;}
                    if(graphics.patternSpace()){selectPattern(pop());break;}
                    popDeviceColor(graphics.space());
                }
                case SETCMYKCOLOR -> {checkColorChange();double k=stack.popNumber(),y=stack.popNumber(),m=stack.popNumber(),c=stack.popNumber();graphics.cmyk(c,m,y,k);}
                case CURRENTRGBCOLOR -> {var color=currentRgb();stack.pushReal(color.red());stack.pushReal(color.green());stack.pushReal(color.blue());}
                case SETLINECAP -> graphics.lineCap(integer(pop()));
                case SETDASH -> {
                    double offset=stack.popNumber();
                    Object source=pop();
                    List<?> values=source instanceof Procedure p?p.body():source instanceof List<?> list?list:null;
                    if(values==null)throw error("typecheck");
                    readable(source);
                    var pattern=new ArrayList<Double>(values.size());
                    for(Object value:values) {tick();pattern.add(number(value));}
                    graphics.dash(source,pattern,offset);
                }
                case CURRENTDASH -> {
                    push(graphics.dashSource()==null?solidDash:graphics.dashSource());
                    stack.pushReal(graphics.dashOffset());
                }
                case SETLINEJOIN -> graphics.lineJoin(integer(pop()));
                case SETMITERLIMIT -> graphics.miterLimit(stack.popNumber());
                case SETLINEWIDTH -> graphics.width(stack.popNumber());
                case SETGRAY -> {checkColorChange();graphics.gray(stack.popNumber());}
                case SETHSBCOLOR -> {checkColorChange();
                    double v=Math.clamp(stack.popNumber(),0,1),s=Math.clamp(stack.popNumber(),0,1),h=Math.clamp(stack.popNumber(),0,1);
                    double sector=(h==1?0:h)*6;
                    int i=(int)sector;double f=sector-i,p=v*(1-s),q=v*(1-s*f),t=v*(1-s*(1-f));
                    switch(i) {
                        case 0 -> graphics.rgb(v,t,p);
                        case 1 -> graphics.rgb(q,v,p);
                        case 2 -> graphics.rgb(p,v,t);
                        case 3 -> graphics.rgb(p,q,v);
                        case 4 -> graphics.rgb(t,p,v);
                        default -> graphics.rgb(v,p,q);
                    }
                }
                case CURRENTHSBCOLOR -> {
                    var color=currentRgb();double r=color.red(),g=color.green(),b=color.blue();
                    double max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b)),delta=max-min,h=0;
                    if(delta!=0) {
                        h=(PsNumbers.equal(max,r)?(g-b)/delta:PsNumbers.equal(max,g)?2+(b-r)/delta:4+(r-g)/delta)/6;
                        if(h<0) h+=1;
                    }
                    stack.pushReal(h);stack.pushReal(max==0?0:delta/max);stack.pushReal(max);
                }
                case SETRGBCOLOR -> { checkColorChange();double b=stack.popNumber(),g=stack.popNumber(),r=stack.popNumber();graphics.rgb(r,g,b); }
                case SETPATTERN -> selectPattern(pop());
                case SHFILL -> {Object shading=pop();if(!(shading instanceof Dictionary d))throw error("typecheck");shade(d);}
                case MAKEPATTERN -> {
                    var transform=matrix(pop());
                    if(!(pop() instanceof Dictionary source)) throw error("typecheck");
                    readable(source);
                    if(number(source.get("PatternType"))==2){
                        if(languageLevel==LanguageLevel.LEVEL_2)throw error("rangecheck");
                        if(!(source.get("Shading") instanceof Dictionary))throw error("typecheck");
                    }else{
                        if(number(source.get("PatternType"))!=1) throw error("rangecheck");
                        double paintType=number(source.get("PaintType")),tilingType=number(source.get("TilingType"));
                        if((paintType!=1&&paintType!=2)||(tilingType!=1&&tilingType!=2&&tilingType!=3)) throw error("rangecheck");
                        if(!(source.get("BBox") instanceof List<?> box)||box.size()!=4) throw error("typecheck");
                        for(Object value:box) number(value);
                        if(number(source.get("XStep"))==0||number(source.get("YStep"))==0) throw error("rangecheck");
                        procedure(source.get("PaintProc"));
                    }
                    var result=allocated(new Dictionary());
                    for(var entry:source.entrySet()) {tick();result.put(entry.getKey(),entry.getValue());}
                    var m=graphics.matrix().concat(transform);
                    var patternMatrix=allocated(new ArrayList<>(List.of(m.a(),m.b(),m.c(),m.d(),m.e(),m.f())));
                    readOnlyObjects.add(patternMatrix);
                    result.put("PatternMatrix",patternMatrix);
                    result.readOnly=true;
                    push(result);
                }
                default -> throw new AssertionError(opcode);
            }
        }
        private GraphicsModel.Matrix toDevice(GraphicsModel.Matrix page){
            return rasterDevice==null?page:rasterDevice.transform().concat(page);
        }
        // Device prologs often round currentmatrix translations to whole pixels.
        // Resolve half-pixel ties in device precision, retaining the double CTM
        // for drawing, inverses and general affine transformations.
        private GraphicsModel.Matrix currentDeviceMatrix(){
            var m=graphics.matrix();
            var t=toDevice(m);
            if(rasterDevice==null||m.b()!=0||m.c()!=0||m.a()==0||m.d()==0)return t;
            // For a coarse grid retain whole-point translations, allowing
            // a few rounding units from repeated matrix products. Subpixel
            // prologs still need their device-space tie breaking.
            if(Math.min(Math.abs(t.a()),Math.abs(t.d()))>=1
                    &&Math.abs(m.e()-Math.rint(m.e()))<=4*Math.ulp(m.e())
                    &&Math.abs(m.f()-Math.rint(m.f()))<=4*Math.ulp(m.f()))return t;
            float p=(float)rasterDevice.pixelsPerPoint();
            double x=p*(float)m.a()*(float)(m.e()/m.a())-p*(float)rasterDevice.x();
            double y=(rasterDevice.height()+p*(float)rasterDevice.y())-p*(float)m.d()*(float)(m.f()/m.d());
            return new GraphicsModel.Matrix(t.a(),t.b(),t.c(),t.d(),deviceTie(t.e(),x),deviceTie(t.f(),y));
        }
        private static double deviceTie(double value,double device){
            return Math.floor(value+0.5)!=Math.floor(device+0.5)&&Math.abs(value-device)<1.0/256?device:value;
        }
        private GraphicsModel.Matrix rotation(double degrees){
            boolean exactAxes=languageLevel!=LanguageLevel.COMPATIBILITY;
            if(exactAxes)degrees%=360;
            double radians=Math.toRadians(degrees);
            double sine=exactAxes&&degrees%180==0?0:Math.sin(radians);
            double cosine=exactAxes&&Math.abs(degrees%180)==90?0:Math.cos(radians);
            return new GraphicsModel.Matrix(cosine,sine,-sine,cosine,0,0);
        }
        private void adjustMatrix(Opcode opcode){
            Object top=pop();
            boolean explicit=top instanceof List<?>||top instanceof Procedure;
            double last=explicit?stack.popNumber():number(top);
            var m=switch(opcode){
                case TRANSLATE -> new GraphicsModel.Matrix(1,0,0,1,stack.popNumber(),last);
                case SCALE -> new GraphicsModel.Matrix(stack.popNumber(),0,0,last,0,0);
                case ROTATE -> rotation(last);
                default -> throw new AssertionError(opcode);
            };
            if(explicit)writeMatrix(top,m);
            else graphics.concat(m);
        }
        private void transformOperator(Opcode opcode){
            switch(opcode){
                case IDENTMATRIX -> writeMatrix(pop(),GraphicsModel.Matrix.identity());
                case MATRIX -> push(allocated(new PsArray(matrixComponents(GraphicsModel.Matrix.identity()))));
                case CURRENTMATRIX -> writeMatrix(pop(),currentDeviceMatrix());
                case DEFAULTMATRIX -> writeMatrix(pop(),toDevice(graphics.defaultMatrix()));
                case INITMATRIX -> graphics.setMatrix(graphics.defaultMatrix());
                case SETMATRIX -> {
                    var requested=matrix(pop());
                    graphics.setMatrix(rasterDevice==null?requested:rasterDevice.transform().inverse().concat(requested));
                }
                case TRANSFORM,DTRANSFORM,ITRANSFORM,IDTRANSFORM -> {
                    Object last=pop();
                    GraphicsModel.Matrix m;
                    double y;
                    if(last instanceof List<?>||last instanceof Procedure) {
                        if(stack.size()<2)throw error("stackunderflow");
                        m=matrix(last);y=stack.popNumber();
                    }
                    else {m=toDevice(graphics.matrix());y=number(last);}
                    double x=stack.popNumber();
                    boolean delta=opcode==Opcode.DTRANSFORM||opcode==Opcode.IDTRANSFORM;
                    boolean inverse=opcode==Opcode.ITRANSFORM||opcode==Opcode.IDTRANSFORM;
                    double u,v;
                    if(inverse) {
                        if(!delta) {x-=m.e();y-=m.f();}
                        double det=m.a()*m.d()-m.b()*m.c();
                        if(det==0||!Double.isFinite(det)) throw error("undefinedresult");
                        u=(m.d()*x-m.c()*y)/det;v=(m.a()*y-m.b()*x)/det;
                    } else {
                        u=m.a()*x+m.c()*y+(delta?0:m.e());
                        v=m.b()*x+m.d()*y+(delta?0:m.f());
                    }
                    u=finite(u);v=finite(v);
                    if(languageLevel==LanguageLevel.COMPATIBILITY){push(u);push(v);}
                    else {stack.pushReal(u);stack.pushReal(v);}
                }
                case CONCATMATRIX -> {
                    Object target=pop();
                    var second=matrix(pop());var first=matrix(pop());
                    writeMatrix(target,second.concat(first));
                }
                case INVERTMATRIX -> {
                    Object target=pop();var m=matrix(pop());
                    writeMatrix(target,m.inverse());
                }
                case CONCAT -> graphics.concat(matrix(pop()));
                case TRANSLATE,SCALE,ROTATE -> adjustMatrix(opcode);
                default -> throw new AssertionError(opcode);
            }
        }
        private void accessOperator(Opcode opcode,int depth){
            switch(opcode){
                case READONLY -> {
                    Object ref=popReference(),value=ExecutionOverride.data(ref);
                    if(isFile(value)){push(fileView(value,FileView.Access.READ_ONLY,FileView.executable(value)));break;}
                    readable(value);
                    if(value instanceof Dictionary){
                        makeReadonly(value);push(ref);
                    }else{
                        Object alias=accessReference(value);
                        readOnlyObjects.add(alias);push(ref instanceof ExecutionOverride?new ExecutionOverride(alias):alias);
                    }
                }
                case NOACCESS -> {
                    Object ref=popReference(),value=ExecutionOverride.data(ref);
                    if(isFile(value)){push(fileView(value,FileView.Access.NONE,FileView.executable(value)));break;}
                    if(value instanceof Dictionary dict){
                        // PLRM §8.2 noaccess. Every reference to a dictionary would be affected.
                        if(dict.readOnly)throw error("invalidaccess");
                        if(!noAccessObjects.contains(value)&&undoLog.active()&&!globalObject(value))
                            undoLog.record(()->noAccessObjects.remove(value));
                        noAccessObjects.add(value);push(ref);
                    }else{
                        Object alias=accessReference(value);
                        noAccessObjects.add(alias);push(ref instanceof ExecutionOverride?new ExecutionOverride(alias):alias);
                    }
                }
                case EXECUTEONLY -> {
                    Object value=pop();
                    if(isFile(value)){push(fileView(value,FileView.Access.EXECUTE_ONLY,FileView.executable(value)));break;}
                    if(value instanceof Dictionary||value instanceof GState)throw error("typecheck");
                    if(noAccessObjects.contains(value))throw error("invalidaccess");
                    Object alias=accessReference(value);
                    executeOnlyObjects.add(alias);push(alias);
                }
                case RCHECK, WCHECK -> {
                    Object value=pop();
                    if(isFile(value)){
                        push(opcode==Opcode.WCHECK?FileView.writable(value):FileView.readable(value));
                    }else{
                        if(!composite(value))throw error("typecheck");
                        push(opcode==Opcode.WCHECK?isWritable(value):!noAccessObjects.contains(value)&&!executeOnlyObjects.contains(value));
                    }
                }
                case BIND -> {
                    Object item=pop();
                    if(item instanceof List<?>)push(item);
                    else push(bind(procedure(item),depth+1,null));
                }
                case CVX, CVLIT -> {
                    Object ref=popReference();
                    boolean executable=opcode==Opcode.CVX;
                    push(executable==isExecutable(ref)?ref:toggle(ref,executable));
                }
                case XCHECK -> push(isExecutable(popReference()));
                default -> throw new AssertionError(opcode);
            }
        }
        private boolean isExecutable(Object ref){
            if(ref instanceof ExecutionOverride tag)return !(tag.value instanceof Opcode);
            return ref instanceof Opcode||ref instanceof Command||ref instanceof Procedure||
                    FileView.executable(ref)||executableStrings.contains(ref);
        }
        private Object toggle(Object ref,boolean executable){
            if(ref instanceof ExecutionOverride tag)return tag.value;
            if(isFile(ref))return fileView(ref,FileView.accessOf(ref),executable);
            if(ref instanceof PsString str)return stringAccess(str,executable);
            if(ref instanceof String)return stringAccess((PsString)accessReference(ref),executable);
            if(ref instanceof Name name)return Command.of(name.text());
            if(ref instanceof Command cmd)return new Name(cmd.text());
            if(ref instanceof Procedure proc){
                var cells=proc.sharedCells();
                return viewOf(proc,proc.packed?new PackedArray(cells):cells.subList(0,cells.size()));
            }
            if(ref instanceof List<?> array){
                var cells=arrayCells(array);
                return executableView(array,cells!=null?cells:new PsArray(array.toArray()));
            }
            return new ExecutionOverride(ref);
        }
        // PLRM §§3.3.2 and 8.2. Validate even an unselected branch or
        // a loop body with zero iterations. Execute-only procedures are valid.
        private Procedure controlProcedure(){return controlProcedure(pop());}
        private Procedure controlProcedure(Object value){
            var proc=procedure(value);
            if(noAccessObjects.contains(proc))throw error("invalidaccess");
            return proc;
        }
        // PLRM §8.2, stop. In an explicit level the implicit outer job
        // boundary ends this job only. Keep the legacy exception for hosts.
        private void uncaughtTransfer(String name){
            if(languageLevel==LanguageLevel.COMPATIBILITY)throw error("invalidexit");
            if(fileSystem!=null&&fileSystem.writable("%stdout"))printText("Uncaught "+name+"\n");
            throw new QuitSignal();
        }
        private void controlOperator(Opcode opcode,int depth){
            switch(opcode){
                case EXEC -> {
                    Object value=popReference();
                    if(inaccessibleSource(value))throw error("invalidaccess");
                    executeValue(value,depth);
                }
                case STOP -> {if(stoppedDepth==0)uncaughtTransfer("stop");throw new StopSignal();}
                case STOPPED -> {
                    if(stack.isEmpty())throw error("stackunderflow");
                    stoppedDepth++;
                    try {exitBoundary(()->operator(Opcode.EXEC,depth));push(false);}
                    catch(StopSignal signal){push(true);}
                    finally{stoppedDepth--;}
                }
                case IF -> {
                    Procedure p=controlProcedure();
                    if (bool(pop())) runProcedure(p,depth+1);
                }
                case IFELSE -> {
                    Procedure no=controlProcedure(),yes=controlProcedure();
                    runProcedure(bool(pop())?yes:no,depth+1);
                }
                case REPEAT -> {
                    Procedure p=controlProcedure();
                    int count=integer(pop());
                    if(count<0)throw error("rangecheck");
                    looping(()->{for (int i=0;i<count;i++) { tick(); runProcedure(p,depth+1); }});
                }
                case EXIT -> {
                    if(loopDepth==0){
                        if(exitBoundaries==0)uncaughtTransfer("exit");
                        throw error("invalidexit");
                    }
                    throw new LoopExit();
                }
                case LOOP -> {
                    Procedure p=controlProcedure();
                    looping(()->{while(true) {tick();runProcedure(p,depth+1);}});
                }
                case FOR -> {
                    Procedure p=controlProcedure();
                    boolean real=stack.realAtDepth(1)||stack.realAtDepth(2);
                    double end=stack.popNumber(),step=stack.popNumber(),start=stack.popNumber();
                    looping(()->{
                        // A sum outside the finite range has already passed
                        // the finite bound. Only in-range values reach PostScript.
                        for(double n=start;step>=0?n<=end:n>=end;n+=step) {
                            tick();
                            if(stack.size()==stack.limit()){
                                // Save the current stack, including effects of prior
                                // iterations, before invoking the overflow handler.
                                literalOverflow(Opcode.FOR,depth);
                                return;
                            }
                            if(real)stack.pushReal(n);else push(n);
                            runProcedure(p,depth+1);
                        }
                    });
                }
                case FORALL -> {
                    Procedure p=procedure(pop());Object source=pop();readable(source);
                    if(noAccessObjects.contains(p))throw error("invalidaccess");
                    Object target=source instanceof Procedure proc?proc.body():source;
                    looping(()->{
                        if(target instanceof List<?> a) {
                            for(int i=0;i<a.size();i++) {tick();push(a.get(i));runProcedure(p,depth+1);}
                        } else if(target instanceof PsString bytes) {
                            for(int i=0;i<bytes.length();i++){tick();push((double)bytes.get(i));runProcedure(p,depth+1);}
                        } else if(target instanceof String s) {
                            for(int i=0;i<s.length();i++) {tick();push((double)s.charAt(i));runProcedure(p,depth+1);}
                        } else if(target instanceof Dictionary d) {
                            var keys=new ArrayList<Object>();
                            for(Object key:d.keySet()) {tick();keys.add(key);}
                            for(Object key:keys) {
                                tick();Object value=d.get(key);
                                if(value!=null) {push(keyObject(key));push(value);runProcedure(p,depth+1);}
                            }
                        } else throw error("typecheck");
                    });
                }
                default -> throw new AssertionError(opcode);
            }
        }
    }
}
