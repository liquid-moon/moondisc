// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.image;
import bdjrt.awt.Image;
public class PixelGrabber {
    private final Image img; private final int x, y, off; private int w, h, scan; private int[] pix; private boolean ok;
    public PixelGrabber(Image i, int x, int y, int w, int h, int[] p, int off, int scan) { img = i; this.x = x; this.y = y; this.w = w; this.h = h; pix = p; this.off = off; this.scan = scan; } public PixelGrabber(ImageProducer s, int x, int y, int w, int h, int[] p, int off, int scan) { this(s.image(), x, y, w, h, p, off, scan); } public PixelGrabber(Image i, int x, int y, int w, int h, boolean forceRGB) { this(i, x, y, w, h, null, 0, 0); }
    public boolean grabPixels() throws InterruptedException { return grabPixels(0); }
    public boolean grabPixels(long ms) throws InterruptedException { if (w < 0) w = img.getWidth(null) - x; if (h < 0) h = img.getHeight(null) - y; if (pix == null) { pix = new int[w * h]; scan = w; } int cw = Math.min(w, img.getWidth(null) - x), ch = Math.min(h, img.getHeight(null) - y); if (cw > 0 && ch > 0) { int[] s = img.argb(x, y, cw, ch); for (int j = 0; j < ch; j++) System.arraycopy(s, j * cw, pix, off + j * scan, cw); } return ok = true; }
    public int getStatus() { return ok ? ImageObserver.ALLBITS | ImageObserver.WIDTH | ImageObserver.HEIGHT : 0; } public int status() { return getStatus(); } public Object getPixels() { return pix; } public int getWidth() { return w; } public int getHeight() { return h; } public ColorModel getColorModel() { return ColorModel.getRGBdefault(); }
}
