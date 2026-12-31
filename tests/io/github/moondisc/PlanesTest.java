package io.github.moondisc;

import org.blurayx.s3d.ui.*;
import org.havi.ui.*;

/** 3D discs ask for a way to show their planes and wait until the player says it is in use. */
public class PlanesTest {
    /** Kept, as the menus' own logger takes over the other one. */ static final java.io.PrintStream OUT = System.out;
    static int bad;
    static void check(String what, boolean ok) { if (!ok) bad++; OUT.println((ok ? "ok   " : "FAIL ") + what); }

    public static void main(String[] a) throws Exception {
        System.setProperty("bluray.profile.5", "YES");
        HVideoDevice v = HScreen.getDefaultHScreen().getDefaultHVideoDevice(); HGraphicsDevice g = HScreen.getDefaultHScreen().getDefaultHGraphicsDevice();
        HVideoConfiguration two = null;
        for (S3DProperty p : new S3DProperty[]{S3DProperty.TWO_PLANES, S3DProperty.ONE_PLANE, S3DProperty.TWO_PLANES}) {
            HVideoConfigTemplateS3D t = new HVideoConfigTemplateS3D(); t.setPreference(HVideoConfigTemplateS3D.S3D, p, HScreenConfigTemplate.REQUIRED); t.setPreference(HScreenConfigTemplate.PIXEL_RESOLUTION, new bdjrt.awt.Dimension(1920, 1080), HScreenConfigTemplate.REQUIRED);
            HVideoConfiguration c = v.getBestConfiguration(t); v.setVideoConfiguration(c);
            check("video " + p, v.getCurrentConfiguration().getConfigTemplate().getPreferenceObject(HVideoConfigTemplateS3D.S3D) == p && c.getPixelResolution().equals(new bdjrt.awt.Dimension(1920, 1080)) && c.getPixelAspectRatio().equals(new bdjrt.awt.Dimension(16, 9)) && c.getScreenArea() != null);
            if (p == S3DProperty.TWO_PLANES) { check("the same one again", two == null || two == c); two = c; }
        }
        HGraphicsConfigTemplateS3D t = new HGraphicsConfigTemplateS3D(); t.setPreference(HGraphicsConfigTemplateS3D.S3D, S3DProperty.ONE_PLANE, HScreenConfigTemplate.PREFERRED); t.setPreference(HScreenConfigTemplate.PIXEL_RESOLUTION, new bdjrt.awt.Dimension(1280, 720), HScreenConfigTemplate.REQUIRED);
        HGraphicsConfiguration c = g.getBestConfiguration(new HGraphicsConfigTemplate[]{t}); check("graphics", c.getConfigTemplate().getPreferenceObject(HGraphicsConfigTemplateS3D.S3D) == S3DProperty.ONE_PLANE && c.getPixelResolution().width == 1280);
        HVideoConfigTemplate plain = new HVideoConfigTemplate(); check("nothing asked for", v.getBestConfiguration(plain) != null);
        OUT.println("failed: " + bad); System.exit(bad == 0 ? 0 : 1);
    }
}
