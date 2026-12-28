// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.image;
public class MemoryImageSource extends Source {
    private final int w, h; private final int[] argb; public MemoryImageSource(int w, int h, int[] p, int off, int scan) { this(w, h, ColorModel.getRGBdefault(), p, off, scan); }
    public MemoryImageSource(int w, int h, ColorModel m, int[] p, int off, int scan) { this.w = w; this.h = h; argb = new int[w * h]; for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) argb[y * w + x] = m.getRGB(p[off + y * scan + x]); }
    public bdjrt.awt.Image image() { return new bdjrt.awt.Image(w, h, argb.clone()); }
}
