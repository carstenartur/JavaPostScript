import ij.*;
public class MenuTest {
  public static void main(String[] args) {
    try {
      if (IJ.getInstance() == null) new ImageJ(ImageJ.NO_SHOW);
      String cmd = "Trusted PostScript or EPS...";
      System.out.println("ImageJ " + IJ.getVersion() + " menu " + Menus.getCommands().get(cmd));
      if (Menus.getCommands().get(cmd) == null) throw new AssertionError("Menu not installed");
      IJ.run(cmd, "open=[" + args[0] + "] resolution=600");
      ImagePlus imp = WindowManager.getCurrentImage();
      if (imp == null || imp.getStackSize()!=2 || imp.getWidth()!=600 || imp.getHeight()!=300
          || (imp.getStack().getProcessor(1).getPixel(10,10) & 0xffffff)!=0xff0000
          || (imp.getStack().getProcessor(2).getPixel(10,10) & 0xffffff)!=0xff) throw new AssertionError(imp);
      System.out.println("PASS "+imp);
      imp.close();
      IJ.run(cmd, "open=[" + args[0] + "] resolution=144 page=2");
      ImagePlus selected = WindowManager.getCurrentImage();
      if (selected == null || selected.getStackSize()!=1 || selected.getWidth()!=144 || selected.getHeight()!=72
          || selected.getCalibration().pixelWidth!=1.0/144 || selected.getCalibration().pixelHeight!=1.0/144
          || (selected.getProcessor().getPixel(10,10) & 0xffffff)!=0xff) throw new AssertionError(selected);
      System.out.println("PASS "+selected);
      selected.close();
      IJ.run(cmd, "open=[" + args[0] + "] resolution=144 page=0 virtual background=00FF00");
      ImagePlus lazy = WindowManager.getCurrentImage();
      if (lazy == null || !lazy.getStack().isVirtual() || lazy.getStackSize()!=2
          || !lazy.getInfoProperty().contains("#00FF00")) throw new AssertionError("Virtual stack");
      lazy.close();
      IJ.run("Trusted PS channels...", "open=[" + args[0] + "] resolution=144 page=2 image=0");
      ImagePlus channels = WindowManager.getCurrentImage();
      if (channels == null || channels.getStackSize()!=4
          || channels.getStack().getProcessor(4).get(5, 5)!=255) throw new AssertionError("Alpha");
      channels.close();
      IJ.run("Large trusted PostScript or EPS...", "open=[" + args[0] + "] resolution=144 page=2 viewport=[5 5 20 10]");
      ImagePlus large = WindowManager.getCurrentImage();
      if (large == null || !large.getInfoProperty().contains("Large import true")
          || large.getWidth()!=40 || large.getHeight()!=20 || large.getStackSize()!=1) throw new AssertionError("Large import");
      large.close();
      System.exit(0);
    } catch (Throwable t) { t.printStackTrace(); System.exit(1); }
  }
}
