package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Set;

/**
 * Language profiles for the shared interpreter. COMPATIBILITY preserves the
 * historical extension set and page policy. Explicit profiles limit language
 * features independently of file permissions and execution budgets.
 */
public enum LanguageLevel {
    COMPATIBILITY(3), LEVEL_1(1), LEVEL_2(2), LEVEL_3(3);

    private final int number;
    LanguageLevel(int number){this.number=number;}
    public int number(){return number;}

    public static LanguageLevel of(int level){
        return switch(level){
            case 1 -> LEVEL_1;
            case 2 -> LEVEL_2;
            case 3 -> LEVEL_3;
            default -> throw new IllegalArgumentException("Expected a PostScript language level from 1 to 3");
        };
    }

    // PLRM Appendix A. Scope is checked separately for ProcSet members.
    boolean exposes(String name){
        if(this==COMPATIBILITY)return true;
        int minimum=switch(name){
            case "<<", ">>", "GlobalFontDirectory", "ISOLatin1Encoding", "SharedFontDirectory",
            "UserObjects", "arct", "colorimage", "cshow", "currentblackgeneration", "currentcacheparams",
            "currentcmykcolor", "currentcolor", "currentcolorrendering", "currentcolorscreen",
            "currentcolorspace", "currentcolortransfer", "currentdevparams", "currentglobal",
            "currentgstate", "currenthalftone", "currentobjectformat", "currentoverprint", "currentpacking",
            "currentpagedevice", "currentshared", "currentstrokeadjust", "currentsystemparams",
            "currentundercolorremoval", "currentuserparams", "defineresource", "defineuserobject",
            "deletefile", "execform", "execuserobject", "filenameforall", "fileposition", "filter",
            "findencoding", "findresource", "gcheck", "globaldict", "glyphshow", "gstate", "ineofill",
            "infill", "instroke", "inueofill", "inufill", "inustroke", "languagelevel", "makepattern",
            "packedarray", "printobject", "product", "realtime", "rectclip", "rectfill", "rectstroke",
            "renamefile", "resourceforall", "resourcestatus", "revision", "rootfont", "scheck",
            "selectfont", "serialnumber", "setbbox", "setblackgeneration", "setcachedevice2",
            "setcacheparams", "setcmykcolor", "setcolor", "setcolorrendering", "setcolorscreen",
            "setcolorspace", "setcolortransfer", "setdevparams", "setfileposition", "setglobal",
            "setgstate", "sethalftone", "setobjectformat", "setoverprint", "setpacking", "setpagedevice",
            "setpattern", "setshared", "setstrokeadjust", "setsystemparams", "setucacheparams",
            "setundercolorremoval", "setuserparams", "setvmthreshold", "shareddict", "startjob", "uappend",
            "ucache", "ucachestatus", "ueofill", "ufill", "undef", "undefinefont", "undefineresource",
            "undefineuserobject", "upath", "ustroke", "ustrokepath", "vmreclaim", "writeobject", "xshow",
            "xyshow", "yshow" -> 2;
            case "clipsave", "cliprestore", "composefont", "currentsmoothness",
                 "setsmoothness", "findcolorrendering", "shfill" -> 3;
            case "getsystemparam", "getuserparam", "defineusername", "currentoverprintmode",
                 "setoverprintmode", "internaldict", "productversion", "a4", "letter" -> 4;
            default -> 1;
        };
        return minimum<=number;
    }

    boolean category(String category){
        return this!=LEVEL_2||switch(category){
            case "CIDFont","CMap","ControlLanguage","FontSet","HWOptions","IdiomSet","InkParams",
                 "Localization","OutputDevice","PDL","TrapParams","FunctionType","ShadingType","TrappingType" -> false;
            default -> true;
        };
    }

    boolean resource(String category,String key){
        if(this!=LEVEL_2)return true;
        return switch(category){
            case "Filter" -> !key.equals("FlateDecode")&&!key.equals("FlateEncode")&&!key.equals("ReusableStreamDecode");
            case "ColorSpaceFamily" -> !key.equals("DeviceN")&&!key.equals("CIEBasedDEF")&&!key.equals("CIEBasedDEFG");
            case "ProcSet" -> !Set.of("CIDInit","ColorRendering","FontSetInit","BitmapFontInit","Trapping").contains(key);
            default -> true;
        };
    }

    List<Integer> types(String category){
        if(this==LEVEL_2){
            switch(category){
                case "ImageType","PatternType" -> {return List.of(1);}
                case "FontType" -> {return List.of(0,1,3);}
                case "FMapType" -> {return List.of(2,3,4,5,6,7,8);}
                default -> { /* Same supported instances as the current implementation. */ }
            }
        }
        if(this==LEVEL_3&&category.equals("HalftoneType"))return List.of(1,2,3,4,5,6,10,16);
        return ResourceCapabilities.types(category);
    }
}
