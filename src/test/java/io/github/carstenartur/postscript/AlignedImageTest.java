package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AlignedImageTest {
    private final Interpreter vm = new Interpreter(100000, new PortableTrueType());
    static final String PS = """
            20 20 scale << /ImageType 3 /InterleaveType 3
            /DataDict << /ImageType 1 /Width 2 /Height 2 /BitsPerComponent 8
                /ImageMatrix [2 0 0 -2 0 2] /Decode [0 1] /DataSource <004080ff> >>
            /MaskDict << /ImageType 1 /Width 2 /Height 2 /BitsPerComponent 1
                /ImageMatrix [2 0 0 -2 0 2] /Decode [0 1] /DataSource <4080> >> >> image
            """;

    @Test void maskRows() {
        for (boolean inverse : List.of(false, true)) {
            var ps = inverse ? PS.replace("[0 1] /DataSource <4080>", "[1 0] /DataSource <4080>") : PS;
            var image = vm.render(ps).drawings().getFirst().raster();
            for (int y=0; y<2; y++) for (int x=0; x<2; x++)
                assertEquals((x==y) != inverse ? 255 : 0, image.sample(x,y,3));
        }
    }

    @Test void interleavedRowsAndPixels() {
        var common=PS.replace(" /DataSource <4080>", "");
        var rows=common.replace("InterleaveType 3","InterleaveType 2").replace("004080ff","4000408080ff");
        var samples=common.replace("InterleaveType 3","InterleaveType 1").replace("Component 1","Component 8")
                .replace("004080ff","00000140ff8000ff");
        var expected=vm.render(PS).drawings().getFirst().raster();
        for(String ps:List.of(rows,samples)){
            var img=vm.render(ps).drawings().getFirst().raster();
            for(int y=0;y<2;y++) for(int x=0;x<2;x++) for(int c=0;c<4;c++)
                assertEquals(expected.sample(x,y,c),img.sample(x,y,c));
        }
    }

    @Test void malformed() {
        for (String ps : List.of(PS.replace("<4080>", "<40>"), PS.replace("Type 3 /InterleaveType 3","Type 3 /InterleaveType 2"),
                PS.replace("Component 1", "Component 2"), PS.replace("[0 1] /DataSource <4080>", "[1 1] /DataSource <4080>")))
            assertThrows(IllegalArgumentException.class, () -> vm.render(ps));
    }

    @Test void sharedCells() {
        for (int mode=1; mode<=4; mode++) {
            var files = new VirtualFileSystem(Map.of(),Set.of("%stdout"),10000);
            var job = new Interpreter(10000,new PortableTrueType(),10000,10000,10000,null,null,files);
            job.executeObjects(mode+" setobjectformat /a [0 1 2 3 4 (SECRET) 6] def " +
                    "[a 2 3 getinterval a 0 4 getinterval a 6 1 getinterval] 0 printobject");
            String data = new String(files.output("%stdout"), StandardCharsets.ISO_8859_1);
            assertFalse(data.contains("SECRET"));
            assertEquals(List.of(90d,6d),vm.execute(data+" dup 0 get 0 90 put dup 1 get 2 get exch 2 get 0 get"));
            assertEquals(List.of(2d),vm.execute(data+" save exch dup 0 get 0 77 put exch restore 1 get 2 get"));
        }
    }
}
