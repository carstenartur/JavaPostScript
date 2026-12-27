import ij.*;
public class MenuTest {
  public static void main(String[] args) {
    try {
      new ImageJ(ImageJ.NO_SHOW);
      String cmd = "Trusted PostScript or EPS...";
      System.out.println("ImageJ " + IJ.getVersion() + " menu " + Menus.getCommands().get(cmd));
      if (Menus.getCommands().get(cmd) == null) throw new AssertionError("Menu not installed");
      IJ.run(cmd, "open=[" + args[0] + "] resolution=600");
      ImagePlus imp = WindowManager.getCurrentImage();
      if (imp == null || imp.getStackSize()!=2 || imp.getWidth()!=600 || imp.getHeight()!=300
          || (imp.getStack().getProcessor(1).getPixel(10,10) & 0xffffff)!=0xff0000
          || (imp.getStack().getProcessor(2).getPixel(10,10) & 0xffffff)!=0xff) throw new AssertionError(imp);
      System.out.println("PASS "+imp);
      System.exit(0);
    } catch (Throwable t) { t.printStackTrace(); System.exit(1); }
  }
}
