// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
public class Polygon implements Shape { public int npoints; public int[] xpoints = new int[4], ypoints = new int[4]; public Polygon() { } public Polygon(int[] x, int[] y, int n) { xpoints = x.clone(); ypoints = y.clone(); npoints = n; } public void addPoint(int x, int y) { if (npoints == xpoints.length) { xpoints = java.util.Arrays.copyOf(xpoints, npoints * 2); ypoints = java.util.Arrays.copyOf(ypoints, npoints * 2); } xpoints[npoints] = x; ypoints[npoints++] = y; }
    public Rectangle getBounds() { if (npoints == 0) return new Rectangle(); int a = xpoints[0], b = ypoints[0], c = a, d = b; for (int i = 1; i < npoints; i++) { a = Math.min(a, xpoints[i]); c = Math.max(c, xpoints[i]); b = Math.min(b, ypoints[i]); d = Math.max(d, ypoints[i]); } return new Rectangle(a, b, c - a, d - b); } }
