package io.github.carstenartur.postscript;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Built-in implicit resources for one interpreter configuration (PLRM §3.9.2
 * and Appendix A, Tables A.2–A.3). No per-job dictionaries or host callbacks
 * are retained. This is a capability query, not a conformance certificate.
 * Level 1 has no named resource interface, so its public inventories are empty.
 */
public final class ResourceCapabilities {
    private final LanguageLevel level;
    private final Set<String> filters;
    private final boolean chameleon;
    private final Set<String> fonts;

    ResourceCapabilities(LanguageLevel level,DctDecoder codec,boolean reader,FontMetricsProvider provider){
        var faces=new HashSet<String>();
        for(String name:FontManager.STANDARD_FONTS)if(provider.supportsStandardFont(name))faces.add(name);
        fonts=Set.copyOf(faces);
        this.level=level;
        chameleon=level.number()>=3&&reader;
        var names=new HashSet<>(DECODERS);
        names.addAll(EncodeFilter.NAMES);
        if(codec!=null)names.add("DCTDecode");
        if(codec instanceof FaxDecoder)names.add("CCITTFaxDecode");
        names.removeIf(name->!level.resource("Filter",name));
        filters=level==LanguageLevel.LEVEL_1?Set.of():Set.copyOf(names);
    }

    /** The selected profile, including the distinction between compatibility and Level 3. */
    public LanguageLevel languageLevel(){return level;}

    /** Filter names including optional host decoders (PLRM §3.13). */
    public Set<String> filters(){return filters;}

    /** Advertised FontType keys, independent of installed faces (PLRM §§5.2, 5.8). */
    public List<Integer> fontTypes(){return level==LanguageLevel.LEVEL_1?List.of():types("FontType");}

    /** Halftone dictionaries accepted by the virtual device (PLRM §7.4). */
    public List<Integer> halftoneTypes(){return level==LanguageLevel.LEVEL_1?List.of():types("HalftoneType");}

    private static final Map<String,List<Integer>> TYPES=Map.of(
            "ColorRenderingType",List.of(1),
            "FMapType",List.of(2,3,4,5,6,7,8,9),
            "FontType",List.of(0,1,2,3,9,10,11,32,42),
            "FormType",List.of(1),
            "FunctionType",List.of(0,2,3,4),
            "HalftoneType",List.of(1,2,3,4,5),
            "ImageType",List.of(1,3,4),
            "PatternType",List.of(1,2),
            "ShadingType",List.of(1,2,3,4,5,6,7),
            "TrappingType",List.of());

    private static final Set<String> FAMILIES=Set.of("DeviceGray","DeviceRGB","DeviceCMYK",
            "CIEBasedA","CIEBasedABC","CIEBasedDEF","CIEBasedDEFG","Indexed","Pattern","Separation","DeviceN");
    private static final Set<String> DECODERS=Set.of("ASCIIHexDecode","ASCII85Decode","RunLengthDecode",
            "FlateDecode","LZWDecode","SubFileDecode","ReusableStreamDecode");

    static Set<String> categories(){
        var names=new java.util.HashSet<>(TYPES.keySet());
        names.addAll(Set.of("Filter","ColorSpaceFamily","IODevice","Emulator","Category","Generic",
                "Font","Encoding","Form","Pattern","ProcSet","ColorSpace","Halftone","ColorRendering",
                "CIDFont","CMap","FontSet","IdiomSet","InkParams","TrapParams","OutputDevice",
                "ControlLanguage","PDL","Localization","HWOptions"));
        return names;
    }

    // Null identifies a named rather than an integer-keyed resource category.
    List<Integer> types(String category){
        if(level==LanguageLevel.LEVEL_2){
            switch(category){
                case "ImageType","PatternType" -> {return List.of(1);}
                case "FontType" -> {return List.of(0,1,3);}
                case "FMapType" -> {return List.of(2,3,4,5,6,7,8);}
                default -> { /* Other numeric categories use the common entries below. */ }
            }
        }
        if(chameleon&&category.equals("FontType"))return WITH_CHAMELEON;
        if(level==LanguageLevel.LEVEL_3&&category.equals("HalftoneType"))return List.of(1,2,3,4,5,6,10,16);
        return TYPES.get(category);
    }

    // Keep existing resourceforall order when a host adds a Type 14 reader.
    private static final List<Integer> WITH_CHAMELEON=withChameleon();
    private static List<Integer> withChameleon(){
        var keys=new java.util.ArrayList<>(TYPES.get("FontType"));
        keys.add(14);
        return List.copyOf(keys);
    }

    static boolean implicit(String category){
        return TYPES.containsKey(category)||switch(category){
            case "Filter","ColorSpaceFamily","IODevice","Emulator" -> true;
            default -> false;
        };
    }

    Set<String> named(String category){
        if(category.equals("Filter"))return filters;
        if(category.equals("Font"))return fonts;
        var keys=standardNames(category);
        if(level!=LanguageLevel.LEVEL_2)return keys;
        var visible=new HashSet<>(keys);
        if(category.equals("Category"))visible.removeIf(key->!level.category(key));
        visible.removeIf(key->!level.resource(category,key));
        return visible;
    }

    private static Set<String> standardNames(String category){
        return switch(category){
            case "ColorSpaceFamily" -> FAMILIES;
            case "IODevice" -> Set.of("%ram%","%stdin%","%stdout%","%stderr%","%Calendar%","%JavaPostScript%");
            case "Encoding" -> Set.of("StandardEncoding","ISOLatin1Encoding");
            case "ProcSet" -> Set.of("BitmapFontInit","CIDInit","ColorRendering","FontSetInit","Trapping");
            case "CMap" -> Set.of("Identity-H","Identity-V");
            case "ColorRendering" -> Set.of("DefaultColorRendering");
            case "OutputDevice" -> Set.of(PageOperators.OUTPUT_NAME);
            case "Category" -> categories();
            default -> Set.of();
        };
    }
}
