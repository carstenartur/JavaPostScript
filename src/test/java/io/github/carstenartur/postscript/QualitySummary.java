package io.github.carstenartur.postscript;

import java.nio.file.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;

/** Converts Maven quality reports into a concise, machine-readable summary. */
public final class QualitySummary {
    private QualitySummary() {}
    private static Element read(Path path) throws Exception {
        var factory=DocumentBuilderFactory.newInstance();
        factory.setFeature("http://xml.org/sax/features/external-general-entities",false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities",false);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd",false);
        factory.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_DTD,"");
        factory.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
        return factory.newDocumentBuilder().parse(path.toFile()).getDocumentElement();
    }
    public static void main(String[] args) throws Exception {
        Path target=Path.of(args.length==0?"target":args[0]);
        var coverage=read(target.resolve("site/jacoco/jacoco.xml"));
        var bugs=read(target.resolve("spotbugsXml.xml"));
        var cpd=read(target.resolve("cpd.xml"));
        var out=new StringBuilder("# Code quality\n\n| Metric | Value |\n|---|---:|\n");
        for(var node=coverage.getFirstChild();node!=null;node=node.getNextSibling()) {
            if(node instanceof Element e && e.getTagName().equals("counter")) {
                long covered=Long.parseLong(e.getAttribute("covered")),missed=Long.parseLong(e.getAttribute("missed"));
                out.append("| ").append(e.getAttribute("type")).append(" coverage | ")
                   .append(covered+missed==0?"n/a":String.format(java.util.Locale.ROOT,"%.2f%%",100.0*covered/(covered+missed))).append(" |\n");
            }
        }
        out.append("| SpotBugs findings | ").append(bugs.getElementsByTagName("BugInstance").getLength()).append(" |\n");
        var duplicates=cpd.getElementsByTagNameNS("*","duplication");
        if(duplicates.getLength()==0) duplicates=cpd.getElementsByTagName("duplication");
        out.append("| CPD duplicate groups | ").append(duplicates.getLength()).append(" |\n");
        Files.writeString(target.resolve("quality-summary.md"),out);
        System.out.print(out);
    }
}
