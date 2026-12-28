// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.graphics.*; import bdjrt.awt.Recorder; import bdjrt.awt.Toolkit; import java.io.*; import java.util.*;
/** Pictures and text for the menu, using Android's own decoders and fonts. */
final class AndroidDraw implements Toolkit.Host {
    private final MenuRenderer out; private final Map<String, Typeface> faces = new HashMap<String, Typeface>(); AndroidDraw(MenuRenderer r) { out = r; }
    public bdjrt.awt.Image decode(byte[] f) throws IOException { BitmapFactory.Options o = new BitmapFactory.Options(); o.inScaled = false; o.inPreferredConfig = Bitmap.Config.ARGB_8888; Bitmap m = BitmapFactory.decodeByteArray(f, 0, f.length, o); if (m == null) throw new IOException("unsupported picture"); int w = m.getWidth(), h = m.getHeight(); int[] p = new int[w * h]; m.getPixels(p, 0, w, 0, 0, w, h); m.recycle(); return new bdjrt.awt.Image(w, h, p); }
    public void show() { out.publish(); } public int[] read(bdjrt.awt.Image s) { return out.read(s); }
    private Paint paint(bdjrt.awt.Font f) {
        Typeface t; synchronized (faces) { String k = f.file == null ? "" : f.file.getPath(); t = faces.get(k); if (t == null) { try { t = f.file == null ? Typeface.SANS_SERIF : Typeface.createFromFile(f.file); } catch (RuntimeException e) { t = Typeface.SANS_SERIF; } faces.put(k, t); } }
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG); p.setTypeface(f.getStyle() == 0 ? t : Typeface.create(t, f.getStyle())); p.setTextSize(f.getSize()); return p;
    }
    public bdjrt.awt.Image text(bdjrt.awt.Font f, String s, int argb) { Paint p = paint(f); p.setColor(argb); int[] m = fontMetrics(f); int pad = Recorder.pad(f), w = textWidth(f, s) + 2 * pad, h = Math.max(1, m[0] + m[1] + pad); Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); new Canvas(b).drawText(s, pad, m[0], p); int[] q = new int[w * h]; b.getPixels(q, 0, w, 0, 0, w, h); b.recycle(); return new bdjrt.awt.Image(w, h, q); }
    public int[] fontMetrics(bdjrt.awt.Font f) { Paint.FontMetrics m = paint(f).getFontMetrics(); return new int[]{Math.round(-m.ascent), Math.round(m.descent), Math.round(m.leading)}; } public int textWidth(bdjrt.awt.Font f, String s) { return Math.round(paint(f).measureText(s)); }
    /** Family name from the font file's name table; null when it is not a font. */
    public String[] fontName(File f) {
        try { RandomAccessFile r = new RandomAccessFile(f, "r"); try { int sig = r.readInt(); if (sig != 0x00010000 && sig != 0x4F54544F && sig != 0x74727565) return null; int n = r.readUnsignedShort(); r.skipBytes(6); String name = null; for (int i = 0; i < n; i++) { int tag = r.readInt(); r.readInt(); long at = r.readInt() & 0xFFFFFFFFL; r.readInt(); if (tag != 0x6E616D65) continue; r.seek(at + 2); int c = r.readUnsignedShort(), base = r.readUnsignedShort(); for (int k = 0; k < c; k++) { r.seek(at + 6 + k * 12); int plat = r.readUnsignedShort(); r.readUnsignedShort(); r.readUnsignedShort(); int id = r.readUnsignedShort(), len = r.readUnsignedShort(), off = r.readUnsignedShort(); if (id != 1 || name != null && plat != 3) continue; byte[] b = new byte[len]; r.seek(at + base + off); r.readFully(b); name = new String(b, plat == 1 ? "ISO-8859-1" : "UTF-16BE"); if (plat == 3) break; } break; } return new String[]{name == null ? f.getName() : name, "0"}; } finally { r.close(); } } catch (IOException e) { return null; }
    }
}
