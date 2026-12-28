// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.image; public class CropImageFilter extends ImageFilter { private final int x, y, w, h; public CropImageFilter(int x, int y, int w, int h) { this.x = x; this.y = y; this.w = w; this.h = h; } protected int[] apply(int[] p, int[] s) { int[] o = new int[w * h]; for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) { int a = x + i, b = y + j; if (a >= 0 && b >= 0 && a < s[0] && b < s[1]) o[j * w + i] = p[b * s[0] + a]; } s[0] = w; s[1] = h; return o; } }
