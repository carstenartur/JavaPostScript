package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** PLRM §3.9.2. Implicit resources describe operations available in this job. */
final class ResourceCapabilities {
    private ResourceCapabilities() {}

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

    static List<Integer> types(String category){return TYPES.get(category);}
    static boolean implicit(String category){
        return TYPES.containsKey(category)||switch(category){
            case "Filter","ColorSpaceFamily","IODevice","Emulator" -> true;
            default -> false;
        };
    }

    static Set<String> named(String category,DctDecoder codec){
        return switch(category){
            case "ColorSpaceFamily" -> FAMILIES;
            case "IODevice" -> Set.of("%ram%","%stdin","%stdout","%stderr");
            case "Filter" -> {
                var result=new java.util.HashSet<>(DECODERS);
                result.addAll(EncodeFilter.NAMES);
                if(codec!=null)result.add("DCTDecode");
                if(codec instanceof FaxDecoder)result.add("CCITTFaxDecode");
                yield result;
            }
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
