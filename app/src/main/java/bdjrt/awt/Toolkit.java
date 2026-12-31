// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
import bdjrt.awt.image.*; import java.io.*; import java.net.URL; import org.videolan.BDJXletContext;
public class Toolkit {
    /** Supplied by the player app. */
    public interface Host { Image decode(byte[] file) throws IOException; void show(); int[] read(Image surface); Image text(Font f, String s, int argb); int[] fontMetrics(Font f); int textWidth(Font f, String s); String[] fontName(File f); }
    public static Host host; private static final Toolkit T = new Toolkit(); public static Toolkit getDefaultToolkit() { return T; }
    private static byte[] read(InputStream in) throws IOException { try { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); return o.toByteArray(); } finally { in.close(); } }
    private static final Image BROKEN = new Image(1, 1, new int[1]);
    private static Image decode(byte[] b, Object what) { try { Image i = host.decode(b); i.file = b; return i; } catch (Exception e) { System.err.println("picture " + what + ": " + e); return new Image(1, 1, new int[1]); } }
    public Image createImage(URL u) { try { return decode(read(org.videolan.Fence.url(u).openStream()), u); } catch (IOException e) { System.err.println("picture " + u + ": " + e); return new Image(1, 1, new int[1]); } }
    public Image createImage(byte[] b) { return decode(b, "data"); } public Image createImage(byte[] b, int o, int n) { return decode(java.util.Arrays.copyOfRange(b, o, o + n), "data"); }
    public Image createImage(String n) { File f = new File(n); if (!f.isAbsolute()) { String h = BDJXletContext.getCurrentXletHome(); if (h != null) f = new File(h + n); } try { return decode(read(new FileInputStream(org.videolan.Fence.file(f))), n); } catch (IOException e) { System.err.println("picture " + n + ": " + e); return new Image(1, 1, new int[1]); } }
    public Image createImage(ImageProducer p) { return p.image(); } public Image getImage(URL u) { return createImage(u); } public Image getImage(String n) { return createImage(n); } /** Pictures are read at once here, so whoever waits to be told gets told now. */ public boolean prepareImage(Image i, int w, int h, ImageObserver o) { if (o != null && i != null) { int iw = i.getWidth(null), ih = i.getHeight(null); if (iw > 0 && ih > 0) o.imageUpdate(i, ImageObserver.ALLBITS, 0, 0, iw, ih); else o.imageUpdate(i, ImageObserver.ERROR, 0, 0, 0, 0); } return true; } public int checkImage(Image i, int w, int h, ImageObserver o) { return ImageObserver.ALLBITS | ImageObserver.WIDTH | ImageObserver.HEIGHT; }
    public Dimension getScreenSize() { return new Dimension(1920, 1080); } public int getScreenResolution() { return 72; } public FontMetrics getFontMetrics(Font f) { return BDFontMetrics.getFontMetrics(f); } public String[] getFontList() { return new String[0]; } public void beep() { } public EventQueue getSystemEventQueue() { return BDToolkit.currentQueue(); } public ColorModel getColorModel() { return ColorModel.getRGBdefault(); }
    public void sync() { org.videolan.GUIManager.getInstance().sync(); }
}
