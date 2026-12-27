package io.github.carstenartur.postscript.imageio;

import io.github.carstenartur.postscript.render.Viewport;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataFormatImpl;
import javax.imageio.metadata.IIOMetadataNode;
import org.w3c.dom.Node;

/** Physical bounds in PostScript points. No program evaluation is needed. */
public final class PostScriptMetadata extends IIOMetadata {
    private final Viewport bounds;
    private final boolean eps;

    PostScriptMetadata(Viewport bounds, boolean eps) {
        super(true, null, null, null, null);
        this.bounds = bounds;
        this.eps = eps;
    }

    public Viewport bounds() { return bounds; }
    public boolean isEps() { return eps; }
    @Override public boolean isReadOnly() { return true; }
    @Override public void reset() { }
    @Override public void mergeTree(String name, Node root) {
        throw new IllegalStateException("Read-only metadata");
    }
    @Override public Node getAsTree(String name) {
        if (!IIOMetadataFormatImpl.standardMetadataFormatName.equals(name)) {
            throw new IllegalArgumentException("Unsupported format");
        }
        return getStandardTree();
    }
    @Override protected IIOMetadataNode getStandardTextNode() {
        var text = new IIOMetadataNode("Text");
        var entry = new IIOMetadataNode("TextEntry");
        entry.setAttribute("keyword", "BoundingBox");
        entry.setAttribute("value", bounds.x() + " " + bounds.y() + " "
                + (bounds.x() + bounds.width()) + " " + (bounds.y() + bounds.height()));
        text.appendChild(entry);
        return text;
    }
}
