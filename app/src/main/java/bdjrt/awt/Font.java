// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
import java.io.File; import java.util.Map;
public class Font implements java.io.Serializable {
    public static final int PLAIN = 0, BOLD = 1, ITALIC = 2, TRUETYPE_FONT = 0; protected String name; protected int style, size; /** Font from the disc, or null for a system font. */ public transient File file;
    public Font(String n, int st, int sz) { name = n == null ? "Default" : n; style = st; size = sz; } public Font(Map m) { this("Default", 0, 12); }
    public static Font createFont(int type, File f) throws FontFormatException { String[] n = Toolkit.host.fontName(f); if (n == null) throw new FontFormatException("cannot read " + f); Font r = new Font(n[0], Integer.parseInt(n[1]), 1); r.file = f; return r; }
    public Font deriveFont(int st, float sz) { Font r = new Font(name, st, Math.round(sz)); r.file = file; return r; } public Font deriveFont(int st, int sz) { return deriveFont(st, (float) sz); } public Font deriveFont(float sz) { return deriveFont(style, sz); } public Font deriveFont(int st) { return deriveFont(st, (float) size); }
    public static Font decode(String s) { return new Font(s, 0, 12); } public static Font getFont(String s) { return null; } public static Font getFont(String s, Font f) { return f; } public String getName() { return name; } public String getFamily() { return name; } public String getFontName() { return name; } public int getSize() { return size; } public float getSize2D() { return size; } public int getStyle() { return style; } public boolean isBold() { return (style & 1) != 0; } public boolean isItalic() { return (style & 2) != 0; } public boolean isPlain() { return style == 0; }
    public boolean equals(Object o) { if (!(o instanceof Font)) return false; Font f = (Font) o; return f.size == size && f.style == style && f.name.equals(name) && (file == null ? f.file == null : file.equals(f.file)); } public int hashCode() { return name.hashCode() ^ style ^ size << 4; } public String toString() { return getClass().getName() + "[name=" + name + ",style=" + style + ",size=" + size + "]"; }
}
