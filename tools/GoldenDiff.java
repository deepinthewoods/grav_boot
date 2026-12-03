import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Invoked by golden.py. Magenta marks a changed or missing pixel. */
class GoldenDiff {
    public static void main(String[] args) throws Exception {
        BufferedImage actual = ImageIO.read(new File(args[0]));
        File baseline = new File(args[1]);
        BufferedImage expected = baseline.exists() ? ImageIO.read(baseline) : null;
        int w = actual.getWidth(), h = actual.getHeight();
        int ew = expected == null ? 0 : expected.getWidth();
        int eh = expected == null ? 0 : expected.getHeight();
        BufferedImage diff = new BufferedImage(Math.max(w, ew), Math.max(h, eh), BufferedImage.TYPE_INT_RGB);
        int changed = 0;
        for (int y = 0; y < diff.getHeight(); y++) {
            for (int x = 0; x < diff.getWidth(); x++) {
                boolean a = x < w && y < h, b = x < ew && y < eh;
                if (a != b || (a && actual.getRGB(x, y) != expected.getRGB(x, y))) {
                    diff.setRGB(x, y, 0xff00ff);
                    changed++;
                }
            }
        }
        boolean pass = w == ew && h == eh && changed <= Integer.parseInt(args[3]);
        if (!pass) ImageIO.write(diff, "png", new File(args[2]));
        System.out.println((pass ? "PASS " : "FAIL ") + baseline.getName() + "  " + changed
                + " differing pixels" + (expected == null ? " (missing baseline)" : ""));
        if (!pass) System.exit(1);
    }
}
