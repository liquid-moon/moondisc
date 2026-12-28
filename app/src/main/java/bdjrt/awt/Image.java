// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
import bdjrt.awt.image.*; import java.util.*;
/** A decoded picture, or (when created by size) a surface the menu draws into. Pixels are premultiplied ARGB. */
public class Image {
    public static final int SCALE_DEFAULT = 1, SCALE_FAST = 2, SCALE_SMOOTH = 4, SCALE_REPLICATE = 8, SCALE_AREA_AVERAGING = 16; public static final Object UndefinedProperty = new Object();
    public final int w, h; public final boolean surface; public int[] pix; public boolean opaque;
    /** GPU copy and the GL context it belongs to. */
    public int texture, framebuffer, context = -1;
    /** The picture file, so the decoded pixels can be dropped once the GPU has them. */
    public byte[] file; public interface Source { int[] pixels(); } /** Makes the (premultiplied) pixels again. */ public Source source; private static final Map<Image, Boolean> SURFACES = Collections.synchronizedMap(new WeakHashMap<Image, Boolean>());
    /** Every drawing surface still in use. */
    public static List<Image> surfaces() { synchronized (SURFACES) { return new ArrayList<Image>(SURFACES.keySet()); } }
    /** Decoded pixels of a picture; decodes again when they were dropped. */
    public int[] pixels() { int[] p = pix; if (p == null && source != null) pix = p = source.pixels(); if (p == null && file != null) try { pix = p = Toolkit.host.decode(file).pix; } catch (java.io.IOException e) { pix = p = new int[w * h]; } return p; }
    public Image() { this(0, 0); }
    public Image(int w, int h) { this.w = w; this.h = h; surface = true; if (w > 0 && h > 0) SURFACES.put(this, true); }
    public Image(int w, int h, int[] straight) { this.w = w; this.h = h; surface = false; pix = straight; opaque = true; for (int i = 0; i < straight.length; i++) { int a = straight[i] >>> 24; if (a != 255) { opaque = false; straight[i] = premultiply(straight[i]); } } }
    public static int premultiply(int c) { int a = c >>> 24, rb = (c & 0xFF00FF) * a + 0x800080, g = (c >> 8 & 255) * a + 128; return a << 24 | (rb + (rb >>> 8 & 0xFF00FF)) >>> 8 & 0xFF00FF | (g + (g >> 8) >> 8) << 8; }
    public static int straight(int c) { int a = c >>> 24; if (a == 255 || a == 0) return a == 0 ? 0 : c; int k = a / 2; return a << 24 | Math.min(255, ((c >> 16 & 255) * 255 + k) / a) << 16 | Math.min(255, ((c >> 8 & 255) * 255 + k) / a) << 8 | Math.min(255, ((c & 255) * 255 + k) / a); }
    /** Copies out a region as ordinary ARGB. On a surface this waits for the drawing done so far. */
    public int[] argb(int x, int y, int cw, int ch) { if (x < 0 || y < 0 || x + cw > w || y + ch > h) throw new ArrayIndexOutOfBoundsException("outside the picture"); int[] s = surface ? Toolkit.host.read(this) : pixels(), o = new int[cw * ch]; if (s != null) for (int j = 0; j < ch; j++) for (int i = 0; i < cw; i++) o[j * cw + i] = straight(s[(y + j) * w + x + i]); return o; }
    public int getWidth(ImageObserver o) { return w; }
    public int getHeight(ImageObserver o) { return h; }
    public Graphics getGraphics() { if (!surface) throw new UnsupportedOperationException("not a drawing surface"); return new Recorder(this); }
    public Object getProperty(String n, ImageObserver o) { return UndefinedProperty; }
    public Image getScaledInstance(int nw, int nh, int hints) { if (nw < 0) nw = w * nh / h; if (nh < 0) nh = h * nw / w; Image i = new Image(nw, nh); Graphics2D g = (Graphics2D) i.getGraphics(); g.setComposite(AlphaComposite.Src); g.drawImage(this, 0, 0, nw, nh, null); return i; }
    public ImageProducer getSource() { final Image me = this; return new bdjrt.awt.image.Source() { public Image image() { return me; } }; }
    public void flush() { }
}
