// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
public final class AlphaComposite implements Composite {
    public static final int CLEAR = 1, SRC = 2, SRC_OVER = 3, DST_OVER = 4, SRC_IN = 5, DST_IN = 6, SRC_OUT = 7, DST_OUT = 8, DST = 9, SRC_ATOP = 10, DST_ATOP = 11, XOR = 12;
    public static final AlphaComposite Clear = new AlphaComposite(CLEAR, 1), Src = new AlphaComposite(SRC, 1), SrcOver = new AlphaComposite(SRC_OVER, 1), DstOver = new AlphaComposite(DST_OVER, 1), SrcIn = new AlphaComposite(SRC_IN, 1), DstIn = new AlphaComposite(DST_IN, 1), SrcOut = new AlphaComposite(SRC_OUT, 1), DstOut = new AlphaComposite(DST_OUT, 1);
    private final int rule; private final float alpha; private AlphaComposite(int r, float a) { if (!(a >= 0 && a <= 1)) throw new IllegalArgumentException("alpha " + a); if (r < 1 || r > 12) throw new IllegalArgumentException("rule " + r); rule = r; alpha = a; }
    public static AlphaComposite getInstance(int rule) { return getInstance(rule, 1); } public static AlphaComposite getInstance(int rule, float alpha) { return new AlphaComposite(rule, alpha); } public AlphaComposite derive(float a) { return new AlphaComposite(rule, a); } public int getRule() { return rule; } public float getAlpha() { return alpha; } public boolean equals(Object o) { return o instanceof AlphaComposite && ((AlphaComposite) o).rule == rule && ((AlphaComposite) o).alpha == alpha; } public int hashCode() { return rule * 31 + Float.floatToIntBits(alpha); }
}
