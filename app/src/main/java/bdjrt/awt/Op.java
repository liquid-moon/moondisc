// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
/** One recorded drawing call. Coordinates and clip are in pixels of the target. */
public final class Op { public Image target, src; public int x1, y1, x2, y2, u1, v1, u2, v2, cx1, cy1, cx2, cy2, color; public float alpha = 1; public boolean replace; }
