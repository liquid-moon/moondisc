// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.image; public abstract class RGBImageFilter extends ImageFilter { protected boolean canFilterIndexColorModel; public abstract int filterRGB(int x, int y, int rgb); protected int[] apply(int[] p, int[] s) { int[] o = new int[p.length]; for (int i = 0; i < p.length; i++) o[i] = filterRGB(i % s[0], i / s[0], p[i]); return o; } }
