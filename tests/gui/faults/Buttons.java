public class Buttons {
  public static void main(String[] a) {
    try { System.out.println("buttons " + java.awt.MouseInfo.getNumberOfButtons()); } catch (Throwable e) { e.printStackTrace(System.out); }
    try { System.out.println("extra " + java.awt.Toolkit.getDefaultToolkit().areExtraMouseButtonsEnabled()); } catch (Throwable e) { e.printStackTrace(System.out); }
    System.exit(0);
  }
}
