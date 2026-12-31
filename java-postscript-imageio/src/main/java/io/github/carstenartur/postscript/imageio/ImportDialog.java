package io.github.carstenartur.postscript.imageio;

import ij.gui.GenericDialog;
import io.github.carstenartur.postscript.render.Viewport;
import java.awt.Label;
import java.io.IOException;
import java.util.Locale;
import javax.imageio.IIOException;

/** The dialog updates estimates against a single source snapshot, never a running program. */
final class ImportDialog {
    private final PostScriptReader reader;
    private final Label status;
    private ImportPlan selection;

    private ImportDialog(PostScriptReader reader, Label status) {
        this.reader = reader;
        this.status = status;
    }

    record Selection(ImportPlan plan, boolean virtual, java.awt.Color background) {}

    static Selection choose(PostScriptReader reader) throws IOException {
        int count = reader.getNumImages(false);
        var dialog = new GenericDialog("PostScript import");
        dialog.addMessage("Only open trusted programs. Reading one page can execute earlier pages.");
        if (reader.profile.large()) dialog.addMessage("Large import: allow up to 100 million pixels. Check free heap.");
        dialog.addMessage(count < 0 ? "Page count unknown" : "Document pages   " + count);
        dialog.addNumericField("Resolution (dpi)", 72, 0);
        dialog.addNumericField("Page (0 for all)", reader.profile.large() ? 1 : 0, 0);
        dialog.addCheckbox("Virtual stack", false);
        dialog.addStringField("Background (RRGGBB)", "FFFFFF", 8);
        dialog.addStringField("Viewport (x y width height in points, blank for DSC)", "", 24);
        dialog.addFileField("CMYK table (optional)", System.getProperty("postscript.previewTable", ""), 30);
        dialog.addMessage("For transparency use the separate PS channels command.");
        dialog.addMessage("Estimated RGB pixel storage");
        var options = new ImportDialog(reader, (Label) dialog.getMessage());
        options.update(72, reader.profile.large() ? 1 : 0, false, "");
        dialog.addDialogListener((fields, event) -> {
            fields.getNextString(); // background
            return options.update(fields.getNextNumber(), fields.getNextNumber(), fields.getNextBoolean(),
                    fields.getNextString());
        });
        dialog.showDialog();
        if (dialog.wasCanceled()) return null;
        if (options.selection == null) throw new IIOException(options.status.getText());
        dialog.resetCounters();
        double dpi = dialog.getNextNumber();
        double page = dialog.getNextNumber();
        boolean virtual = dialog.getNextBoolean();
        String rgb = dialog.getNextString().trim();
        if (!rgb.matches("[0-9a-fA-F]{6}")) throw new IIOException("Use six hexadecimal digits");
        if (!options.update(dpi, page, virtual, dialog.getNextString())) throw new IIOException(options.status.getText());
        reader.profile = ImportProfile.trusted(reader.profile.large(), dialog.getNextString());
        return new Selection(options.selection, virtual && page == 0, new java.awt.Color(Integer.parseInt(rgb, 16)));
    }

    static Viewport area(String text) {
        if (text.isBlank()) return null;
        String[] parts = text.trim().split("\\s+");
        if (parts.length != 4) throw new IllegalArgumentException("Expected x y width height in points");
        return new Viewport(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]),
                Double.parseDouble(parts[2]), Double.parseDouble(parts[3]));
    }

    private boolean update(double dpi, double page, boolean virtual, String viewport) {
        selection = null;
        try {
            if (dpi != (int) dpi || page != (int) page) {
                throw new IllegalArgumentException("Enter whole numbers for resolution and page.");
            }
            reader.printArea(area(viewport));
            selection = ImportPlan.inspect(reader, (int) dpi, (int) page, virtual);
            long bytes = virtual ? -1 : selection.stackBytes();
            status.setText(String.format(Locale.ROOT, "%d x %d pixels    ~%.2f MiB %s",
                    selection.width(), selection.height(),
                    (bytes < 0 ? selection.bytesPerPage() : bytes) / 1048576.0,
                    bytes < 0 ? "RGB per page" : "RGB total"));
            return true;
        } catch (IOException | IllegalArgumentException ex) {
            status.setText(ex.getMessage());
            return false;
        }
    }
}
