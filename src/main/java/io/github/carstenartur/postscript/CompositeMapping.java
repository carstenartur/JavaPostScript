package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.Dictionary;
import io.github.carstenartur.postscript.Interpreter.State;
import io.github.carstenartur.postscript.Interpreter.State.CompositeChar;
import java.util.ArrayList;
import java.util.List;
import static io.github.carstenartur.postscript.Interpreter.*;

/** PLRM §5.10. Decode each string with a fresh modal path, before any text callbacks. */
final class CompositeMapping {
    private final State state;
    private final LanguageLevel languageLevel;

    CompositeMapping(State state,LanguageLevel languageLevel){
        this.state=state;
        this.languageLevel=languageLevel;
    }

    // Keep only the selected branch and character bytes. A callback can change
    // the VM, so do not retain a synthesized font dictionary for every glyph.
    record Unit(String bytes,List<Integer> selectors){
        int code(){
            int result=0;
            for(int i=0;i<bytes.length();i++)result=(result<<8)|bytes.charAt(i);
            return result;
        }
    }

    private Dictionary child(List<?> descendants,List<?> encoding,int selector){
        if(selector<0||selector>=encoding.size())throw error("rangecheck");
        int index=integer(encoding.get(selector));
        if(index<0||index>=descendants.size())throw error("rangecheck");
        return state.fontManager.font(descendants.get(index));
    }

    private static int mapping(Dictionary font){
        return integer(font.get("FontType"))==0?integer(font.get("FMapType")):0;
    }

    private final class ModalPath {
        private final ArrayList<Dictionary> parents=new ArrayList<>();
        private final ArrayList<Integer> path=new ArrayList<>();
        private final int escape,in,out;
        private List<Integer> selected=List.of();

        ModalPath(Dictionary root,int type){
            parents.add(root);
            escape=type==8?-1:state.fontManager.fontByte(root,"EscChar",255);
            in=type==8?state.fontManager.fontByte(root,"ShiftIn",15):-1;
            out=type==8?state.fontManager.fontByte(root,"ShiftOut",14):-1;
            if(type==8&&in==out)throw error("invalidfont: shift characters");
        }

        private void select(int selector){
            state.tick();
            var font=parents.getLast();
            if(!(FontManager.mappingVector(font) instanceof List<?> descendants)
                    ||!(font.get("Encoding") instanceof List<?> encoding))throw error("invalidfont");
            var next=child(descendants,encoding,selector);
            if(path.size()==parents.size())path.removeLast();
            path.add(selector);
            if(mapping(next)==3){
                if(parents.size()>=16)throw error("limitcheck: composite font depth");
                parents.add(next);
            }
            selected=List.copyOf(path);
        }

        // A modal code can consume several selectors but no glyph. A
        // repeated escape ascends a level, or quotes an escape at the root.
        int nextCode(String text,int at){
            while(at<text.length()){
                state.tick();
                int first=text.charAt(at);
                if(first==in||first==out){
                    select(first==in?0:1);
                    at++;
                }else if(first!=escape){
                    break;
                }else{
                    at++;
                    while(true){
                        if(at>=text.length())throw error("rangecheck: truncated composite escape");
                        int selector=text.charAt(at++);
                        if(selector!=escape){select(selector);break;}
                        if(mapping(parents.getLast())==7){
                            if(at>=text.length())throw error("rangecheck: truncated double escape");
                            select(256+text.charAt(at++));
                            break;
                        }
                        if(parents.size()==1){
                            select(0);
                            descend();
                            return at-1;
                        }
                        if(path.size()==parents.size())path.removeLast();
                        parents.removeLast();
                    }
                }
            }
            if(at<text.length())descend();
            return at;
        }

        private void descend(){
            while(path.size()<parents.size())select(0);
        }
    }

    List<Unit> units(String text){
        var root=state.fontManager.currentFont;
        if(root==null)throw error("invalidfont");
        int type=mapping(root);
        var modal=type==3||type==7||type==8?new ModalPath(root,type):null;
        var units=new ArrayList<Unit>();
        for(int at=0;at<text.length();){
            state.tick();
            if(modal!=null){
                at=modal.nextCode(text,at);
                if(at==text.length())break;
            }
            List<Integer> selectors=modal==null?List.of():modal.selected;
            int end=type==0?at+1:resolve(root,text,at,selectors,0).end();
            units.add(new Unit(text.substring(at,end),selectors));
            at=end;
        }
        return units;
    }

    CompositeChar resolve(Dictionary root,Unit unit){
        return resolve(root,unit.bytes(),0,unit.selectors(),0);
    }

    // A CMap replacement is one bounded code, independent of the outer
    // input. Count all mapping types against the same recursion budget.
    CompositeChar replacement(Dictionary parent,String bytes,int depth){
        var nested=resolve(parent,bytes,0,List.of(),depth);
        if(nested.end()!=bytes.length())throw error("rangecheck: composite target");
        return nested;
    }

    private CompositeChar resolve(Dictionary parent,String source,int start,List<Integer> selectors,int depth){
        if(integer(parent.get("FMapType"))==9)return state.cmaps.cmapChar(parent,source,start,depth);
        int at=start+1,character=source.charAt(start);
        var child=parent;var combined=GraphicsModel.Matrix.identity();
        for(int level=0;number(child.get("FontType"))==0;level++){
            state.tick();if(level+depth>=16)throw error("limitcheck: composite font depth");
            if(mapping(child)==9){
                var mapped=placed(parent,child,combined);
                // The parent consumes a selector and passes a residual byte.
                // For 1/7, 9/7 or SubsVector this need not be the original byte.
                if(character==source.charAt(at-1))
                    return state.cmaps.cmapChar(mapped,source,at-1,depth+level);
                String bytes=(char)character+source.substring(at,at+Math.min(3,source.length()-at));
                var item=state.cmaps.cmapChar(mapped,bytes,0,depth+level);
                return new CompositeChar(item.font(),item.text(),item.code(),at-1+item.end(),item.glyph());
            }
            if(!(FontManager.mappingVector(child) instanceof List<?> descendants)||!(child.get("Encoding") instanceof List<?> encoding))throw error("invalidfont");
            int type=integer(child.get("FMapType")),code=character,selector;
            if(level<selectors.size())selector=selectors.get(level);
            else if(type==6){
                var decoded=SubsVector.decode(state.textOperand(child.get("SubsVector")),encoding.size(),source,character,at,state::tick);
                selector=decoded.selector();character=decoded.character();at=decoded.end();
            }else{
                if(type==2||type==5){if(at>=source.length())throw error("rangecheck: truncated composite character");code=code*256+source.charAt(at++);}
                else if(type!=4)throw error("unsupported composite font mapping: "+type);
                selector=type==2?code>>>8:code>>>7;character=type==2?code&255:code&127;
            }

            combined=combined.concat(state.matrix(child.get("FontMatrix")));
            child=child(descendants,encoding,selector);
        }
        return new CompositeChar(placed(parent,child,combined),String.valueOf((char)character),character,at);
    }

    private Dictionary placed(Dictionary parent,Dictionary child,GraphicsModel.Matrix ancestors){
        var combined=ancestors.concat(state.matrix(child.get("FontMatrix")));
        var transformed=new Dictionary();
        for(var entry:child.entrySet()){
            state.tick();
            transformed.put(entry.getKey(),entry.getValue());
        }
        transformed.originalFont=child.originalFont;
        transformed.put("FontMatrix",List.of(combined.a(),combined.b(),combined.c(),combined.d(),combined.e(),combined.f()));
        transformed.readOnly=true;
        // PLRM §5.10.2. The root chooses metrics throughout the font hierarchy.
        if(languageLevel!=LanguageLevel.COMPATIBILITY)transformed.put("WMode",parent.getOrDefault("WMode",0d));
        transformed.registeredFont=true;
        return transformed;
    }
}
