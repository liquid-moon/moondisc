// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
public class FontMetrics implements java.io.Serializable {
    protected Font font; private int[] m; protected FontMetrics(Font f) { font = f; } private int[] m() { if (m == null) m = Toolkit.host.fontMetrics(font); return m; }
    public Font getFont() { return font; } public int getAscent() { return m()[0]; } public int getDescent() { return m()[1]; } public int getLeading() { return m()[2]; } public int getMaxAscent() { return getAscent(); } public int getMaxDescent() { return getDescent(); } public int getHeight() { return getAscent() + getDescent() + getLeading(); } public int getMaxAdvance() { return charWidth('W'); }
    public int stringWidth(String s) { return s.length() == 0 ? 0 : Toolkit.host.textWidth(font, s); } public int charWidth(char c) { return stringWidth(String.valueOf(c)); } public int charWidth(int c) { return charWidth((char) c); } public int charsWidth(char[] c, int o, int n) { return stringWidth(new String(c, o, n)); } public int bytesWidth(byte[] b, int o, int n) { return stringWidth(new String(b, 0, o, n)); } public int[] getWidths() { int[] w = new int[256]; for (int i = 0; i < 256; i++) w[i] = charWidth((char) i); return w; }
}
