// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.image; public class ReplicateScaleFilter extends ImageFilter { private final int w, h; public ReplicateScaleFilter(int w, int h) { this.w = w; this.h = h; } protected int[] apply(int[] p, int[] s) { int[] o = new int[w * h]; for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) o[j * w + i] = p[j * s[1] / h * s[0] + i * s[0] / w]; s[0] = w; s[1] = h; return o; } }
