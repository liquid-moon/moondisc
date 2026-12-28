// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import bdjrt.awt.*; import java.util.*;
/** Draws every pixel on the CPU: the way software Blu-ray players do it. */
final class CpuBackend {
    static void run(List<Op> ops) { for (Op o : ops) draw(o); }
    private static int scale(int c, int a) { int rb = (c & 0xFF00FF) * a + 0x800080, ag = (c >>> 8 & 0xFF00FF) * a + 0x800080; return (rb + (rb >>> 8 & 0xFF00FF)) >>> 8 & 0xFF00FF | ag + (ag >>> 8 & 0xFF00FF) & 0xFF00FF00; }
    private static void draw(Op o) {
        Image t = o.target, s = o.src; if (t.pix == null) t.pix = new int[t.w * t.h]; int[] d = t.pix; int al = Math.round(o.alpha * 255);
        int xa = Math.max(o.cx1, o.x1), xb = Math.min(o.cx2, o.x2), ya = Math.max(o.cy1, o.y1), yb = Math.min(o.cy2, o.y2); if (xa >= xb || ya >= yb) return;
        if (s == null) { int c = al == 255 ? o.color : scale(o.color, al), inv = 255 - (c >>> 24); for (int y = ya; y < yb; y++) { int p = y * t.w + xa, e = p + xb - xa; if (o.replace || inv == 0) Arrays.fill(d, p, e, c); else for (; p < e; p++) d[p] = c + scale(d[p], inv); } return; }
        int[] q = s.pixels(); if (q == null) return; int dw = o.x2 - o.x1, dh = o.y2 - o.y1; long sx = ((long) (o.u2 - o.u1) << 16) / dw, sy = ((long) (o.v2 - o.v1) << 16) / dh; long fx0 = ((long) o.u1 << 16) + (xa - o.x1) * sx + (sx < 0 ? -1 : 0);
        for (int y = ya; y < yb; y++) {
            int sr = (int) (((long) o.v1 << 16) + (y - o.y1) * sy + (sy < 0 ? -1 : 0) >> 16); if (sr < 0 || sr >= s.h) continue; int row = sr * s.w, p = y * t.w + xa, e = p + xb - xa;
            if (sx == 65536 && al == 255 && (o.replace || s.opaque)) { int f = (int) (fx0 >> 16), n = Math.min(xb - xa, s.w - f); if (f >= 0 && n > 0) System.arraycopy(q, row + f, d, p, n); continue; }
            for (long fx = fx0; p < e; p++, fx += sx) { int u = (int) (fx >> 16); if (u < 0 || u >= s.w) continue; int c = q[row + u]; if (al != 255) c = scale(c, al); int a = c >>> 24; if (o.replace || a == 255) d[p] = c; else if (c != 0) d[p] = c + scale(d[p], 255 - a); }
        }
    }
}
