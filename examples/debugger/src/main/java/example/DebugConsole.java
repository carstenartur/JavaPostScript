// SPDX-License-Identifier: MIT
package example;

import io.github.carstenartur.postscript.DebugSession;
import io.github.carstenartur.postscript.DebugSession.Access;
import io.github.carstenartur.postscript.DebugSession.Request;
import io.github.carstenartur.postscript.DebugSession.Stop;
import io.github.carstenartur.postscript.DebugSession.Watch;
import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.LanguageLevel;
import io.github.carstenartur.postscript.PortableJpegDecoder;
import io.github.carstenartur.postscript.PortableTrueType;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** A Java debugger bridge for a trusted, textual PostScript example. */
public final class DebugConsole {
    private static final int SOURCE_LIMIT=256*1024;
    private static final String HELP="""
            next | over | out | back | continue | restart | inspect | quit
            break LINE[:COLUMN] (toggle) | clear | list | level 1|2|3|compat
            watch read|write|delete|scope|mutate|any NAME | watch off""";
    private final String source;
    private final List<Integer> starts=new ArrayList<>();
    private final Set<Integer> breaks=new TreeSet<>();
    private LanguageLevel level=LanguageLevel.COMPATIBILITY;
    private Watch watch=Watch.NONE;

    private DebugConsole(String source){
        this.source=source;
        starts.add(0);
        // Keep byte offsets stable for CR, LF and CRLF.
        for(int i=0;i<source.length();i++){
            char ch=source.charAt(i);
            if(ch=='\r'&&i+1<source.length()&&source.charAt(i+1)=='\n')i++;
            if((ch=='\r'||ch=='\n')&&i+1<source.length())starts.add(i+1);
        }
    }

    private String location(int offset){
        if(offset<0)return "-";
        int index=Collections.binarySearch(starts,offset);
        if(index<0)index=-index-2;
        return (index+1)+":"+(offset-starts.get(index)+1);
    }

    private String line(int index){
        if(index<0||index>=starts.size())throw new IllegalArgumentException("Invalid line");
        int end=index+1<starts.size()?starts.get(index+1):source.length();
        return source.substring(starts.get(index),end).stripTrailing();
    }

    private void toggle(String address){
        String[] parts=address.split(":",2);
        int row=Integer.parseInt(parts[0])-1;
        String text=line(row);
        int column=parts.length==2?Integer.parseInt(parts[1])-1:text.length()-text.stripLeading().length();
        if(column<0||column>=text.length()||Character.isWhitespace(text.charAt(column))||text.charAt(column)=='%')
            throw new IllegalArgumentException("Choose a token start");
        int offset=starts.get(row)+column;
        if(!breaks.remove(offset)){
            if(breaks.size()==256)throw new IllegalArgumentException("Breakpoint limit");
            breaks.add(offset);
        }
        System.out.println("Breakpoints "+breaks.stream().map(this::location).toList());
    }

    private static String text(Object raw){
        String value=String.valueOf(raw);
        if(value.length()>256)value=value.substring(0,256)+"...";
        return value.replaceAll("\\p{Cc}","?");
    }

    /** Set an Eclipse line breakpoint on the first statement to inspect each immutable stop. */
    private void onStop(Stop stop){
        var frame=stop.frame();
        String next=frame.next().isEmpty()?"<end>":text(frame.next());
        String reason=stop.trace().reason();
        System.out.printf(Locale.ROOT,"Step %d at %s next %s [%s, %s%s]%n",
                frame.step(),location(frame.offset()),next,level,stop.resumed()?"resumed":"fresh",
                reason.isEmpty()?"":", "+text(reason));
        if(frame.failure()!=null)System.out.println("Failure "+text(frame.failure()));
        for(var e:stop.trace().after().entries()){
            String identity=e.objectId()==0?"":" object #"+e.objectId()+" storage #"+e.storageId();
            System.out.printf(Locale.ROOT,"  slot %d %s %s from %s parents %s%s%n",
                    e.id(),e.type(),text(e.value()),location(e.offset()),e.parents(),identity);
        }
        if(stop.trace().after().truncated())System.out.println("  (partial trace)");
    }

    private void inspect(Stop stop){
        var view=stop.trace();
        System.out.println("Calls "+text(stop.frame().calls()));
        System.out.println("Dictionaries "+text(stop.frame().scopes().stream().map(Interpreter.DebugDictionary::name).toList()));
        if(!view.binding().name().isEmpty())System.out.println(text(view.binding()));
        for(var event:view.events())System.out.println("Change "+text(event));
        if(view.eventsTruncated())System.out.println("  (partial events)");
        System.out.println("Memory "+text(view.memory()));
        System.out.println("Graphics "+text(view.graphics()));
        System.out.println("Fonts "+text(view.fonts()));
        System.out.println("Input "+text(view.input()));
        System.out.println("Error "+text(view.error()));
    }

    private Request advance(Stop stop,String verb){
        int depth=stop.frame().calls().size();
        int maxDepth=switch(verb){
            case "over" -> depth;
            case "out" -> depth-1;
            default -> -1;
        };
        return new Request(Integer.MAX_VALUE,stop.frame().step()+1,breaks,false,null,watch,maxDepth);
    }

    private static Watch parseWatch(String command){
        if(command.equals("off"))return Watch.NONE;
        String[] fields=command.split("\\s+",2);
        if(fields.length!=2)throw new IllegalArgumentException("Expected watch ACCESS NAME");
        return new Watch(Access.valueOf(fields[0].toUpperCase(Locale.ROOT)),fields[1]);
    }

    private boolean run(BufferedReader console) throws IOException {
        var interpreter=new Interpreter(100000,new PortableTrueType(),SOURCE_LIMIT,
                1000000,1000000,new PortableJpegDecoder()).withLanguageLevel(level);
        try(DebugSession session=interpreter.debugger(source)){
            Stop stop=session.seek(Request.at(0));
            onStop(stop);
            for(String input;(input=console.readLine())!=null;){
                String[] words=input.strip().split("\\s+",2);
                String arg=words.length==2?words[1]:"";
                int current=stop.frame().step();
                Request request;
                try{
                    switch(words[0]){
                        case "quit" -> { return false; }
                        case "help" -> { System.out.println(HELP);continue; }
                        case "list" -> {
                            for(int i=0;i<starts.size();i++)System.out.println((i+1)+"  "+text(line(i)));
                            continue;
                        }
                        case "break" -> { toggle(arg); continue; }
                        case "clear" -> { breaks.clear(); continue; }
                        case "inspect" -> { inspect(stop);continue; }
                        case "watch" -> { watch=parseWatch(arg);System.out.println(text(watch));continue; }
                        case "level" -> {
                            level=arg.equals("compat")?LanguageLevel.COMPATIBILITY:LanguageLevel.of(Integer.parseInt(arg));
                            watch=Watch.NONE;
                            return true;
                        }
                        case "restart" -> request=Request.at(0);
                        case "back" -> request=Request.at(Math.max(0,current-1));
                        case "next" -> request=Request.at(current+1);
                        case "over","out","continue" -> request=advance(stop,words[0]);
                        default -> { System.out.println(HELP);continue; }
                    }
                }catch(IllegalArgumentException ex){
                    System.out.println("Command error "+text(ex.getMessage()));
                    continue;
                }
                if(request.step()>current&&(stop.frame().failure()!=null||stop.frame().next().isEmpty())){
                    System.out.println("Use back or restart");
                    continue;
                }
                stop=session.seek(request);
                onStop(stop);
            }
            return false;
        }
    }

    public static void main(String[] args) throws IOException {
        if(args.length!=1)throw new IllegalArgumentException("Supply one trusted .ps file");
        byte[] bytes;
        try(var stream=Files.newInputStream(Path.of(args[0]))){bytes=stream.readNBytes(SOURCE_LIMIT+1);}
        if(bytes.length>SOURCE_LIMIT)throw new IOException("Maximum source size is 256 KiB");
        var debugger=new DebugConsole(new String(bytes,StandardCharsets.ISO_8859_1));
        System.out.println(HELP);
        try(var console=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8))){
            while(debugger.run(console)){/* A level change opens a fresh session. */}
        }
    }
}
