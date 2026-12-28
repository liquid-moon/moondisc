// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.image;
import bdjrt.awt.*;
public class BufferedImage extends Image implements RenderedImage {
    public static final int TYPE_CUSTOM = 0, TYPE_INT_RGB = 1, TYPE_INT_ARGB = 2, TYPE_INT_ARGB_PRE = 3; private final int type;
    public BufferedImage(int w, int h, int type) { super(w, h); this.type = type; } public Graphics2D createGraphics() { return (Graphics2D) getGraphics(); } public int getWidth() { return w; } public int getHeight() { return h; } public int getType() { return type; } public ColorModel getColorModel() { return ColorModel.getRGBdefault(); } public Object getProperty(String n) { return null; }
    public int getRGB(int x, int y) { return argb(x, y, 1, 1)[0]; } public int[] getRGB(int x, int y, int cw, int ch, int[] out, int off, int scan) { if (out == null) out = new int[off + ch * scan]; int[] s = argb(x, y, cw, ch); for (int j = 0; j < ch; j++) System.arraycopy(s, j * cw, out, off + j * scan, cw); return out; }
    public void setRGB(int x, int y, int c) { setRGB(x, y, 1, 1, new int[]{c}, 0, 1); }
    public void setRGB(int x, int y, int cw, int ch, int[] p, int off, int scan) { int[] c = new int[cw * ch]; for (int j = 0; j < ch; j++) System.arraycopy(p, off + j * scan, c, j * cw, cw); Graphics2D g = createGraphics(); g.setComposite(AlphaComposite.Src); g.drawImage(new Image(cw, ch, c), x, y, null); }
    public BufferedImage getSubimage(int x, int y, int cw, int ch) { if (x < 0 || y < 0 || cw <= 0 || ch <= 0 || x + cw > w || y + ch > h) throw new RasterFormatException("outside the picture"); BufferedImage b = new BufferedImage(cw, ch, type); Graphics2D g = b.createGraphics(); g.setComposite(AlphaComposite.Src); g.drawImage(this, 0, 0, cw, ch, x, y, x + cw, y + ch, null); return b; }
}
