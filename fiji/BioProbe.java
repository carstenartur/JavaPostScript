// SPDX-License-Identifier: MIT
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import loci.formats.in.EPSReader;

/** Standalone Bio-Formats probe. One file name per line on stdin. */
public class BioProbe {
    public static void main(String[] args) throws Exception {
        var input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        for (String file; (file = input.readLine()) != null;) {
            String result;
            try (var reader = new EPSReader()) {
                reader.setId(file);
                byte[] plane = reader.openBytes(0);
                result = reader.getSizeX() + "x" + reader.getSizeY() + "/" + plane.length;
            } catch (Exception ex) { result = ex.getClass().getSimpleName(); }
            System.out.println("BIO " + result);
        }
    }
}
