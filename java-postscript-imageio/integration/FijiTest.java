/** Start the full ImageJ2 UI with Fiji's plugin set before looking up the importer. */
public class FijiTest {
  public static void main(String[] args) throws Exception {
    net.imagej.patcher.LegacyInjector.preinit();
    net.imagej.ImageJ app = new net.imagej.ImageJ();
    app.ui().showUI();
    if (!app.ui().isVisible() || ij.IJ.getInstance() == null) {
      throw new AssertionError("Fiji legacy UI unavailable");
    }
    System.out.println("Fiji ImageJ2 " + app.getVersion() + " UI " + app.ui().getDefaultUI());
    MenuTest.main(args);
  }
}
