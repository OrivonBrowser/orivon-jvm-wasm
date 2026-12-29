import org.jfree.chart.*;
import org.jfree.data.category.DefaultCategoryDataset;
import org.jfree.data.xy.*;
import org.jfree.chart.plot.PlotOrientation;
public class Main {
    public static void main(String[] a) throws Exception {
        var d = new DefaultCategoryDataset();
        for (int i = 0; i < 12; i++) for (String s : new String[] {"a", "b", "c"}) d.addValue((i * 7 + s.charAt(0)) % 23, s, "m" + i);
        var xy = new XYSeries("sin"); for (int i = 0; i < 2000; i++) xy.add(i / 100.0, Math.sin(i / 100.0));
        int n = 0;
        for (var c : new JFreeChart[] {ChartFactory.createBarChart("bars", "x", "y", d), ChartFactory.createLineChart("lines", "x", "y", d), ChartFactory.createPieChart("pie", pie()), ChartFactory.createXYLineChart("xy", "x", "y", new XYSeriesCollection(xy), PlotOrientation.VERTICAL, true, false, false)}) {
            var img = c.createBufferedImage(640, 480);
            var out = new java.io.ByteArrayOutputStream(); ChartUtils.writeBufferedImageAsPNG(out, img);
            var colors = new java.util.HashSet<Integer>(); for (int y = 0; y < 480; y += 3) for (int x = 0; x < 640; x += 3) colors.add(img.getRGB(x, y));
            System.out.println(n++ + " " + (out.size() > 3000) + " " + (colors.size() > 5));
        }
    }
    static org.jfree.data.general.DefaultPieDataset<String> pie() { var p = new org.jfree.data.general.DefaultPieDataset<String>(); p.setValue("x", 3); p.setValue("y", 5); return p; }
}
