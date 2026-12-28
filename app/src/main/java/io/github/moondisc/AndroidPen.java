// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.graphics.*; import java.util.*;
/** Pen on an Android canvas. */
final class AndroidPen implements Pen {
    private Canvas c; private float d, w, h; private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), type = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG), pic = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); private final Typeface bold = Typeface.create("sans-serif-medium", Typeface.NORMAL), plain = Typeface.create("sans-serif", Typeface.NORMAL); private final RectF r = new RectF(); private final Path path = new Path(); private final Map<String, Bitmap> pictures = new HashMap<String, Bitmap>();
    AndroidPen() { line.setStyle(Paint.Style.STROKE); } AndroidPen on(Canvas c, float density, int pw, int ph) { this.c = c; d = density; w = pw / d; h = ph / d; c.scale(d, d); return this; }
    public float width() { return w; } public float height() { return h; } public void rect(float x, float y, float rw, float rh, float rad, int col) { fill.setShader(null); fill.setColor(col); r.set(x, y, x + rw, y + rh); if (rad > 0) c.drawRoundRect(r, rad, rad, fill); else c.drawRect(r, fill); }
    public void fade(float x, float y, float fw, float fh, int a, int b) { fill.setColor(0xFF000000); fill.setShader(new LinearGradient(0, y, 0, y + fh, a, b, Shader.TileMode.CLAMP)); c.drawRect(x, y, x + fw, y + fh, fill); fill.setShader(null); }
    private Paint type(float s, boolean b) { type.setTextSize(s); type.setTypeface(b ? bold : plain); return type; } public float measure(String s, float size, boolean b) { return type(size, b).measureText(s); } public void text(String s, float x, float y, float size, int col, int al, boolean b) { Paint p = type(size, b); p.setColor(col); c.drawText(s, al == 0 ? x : x - p.measureText(s) / (al == 1 ? 2 : 1), y, p); }
    public void poly(float[] p, int col) { path.reset(); path.moveTo(p[0], p[1]); for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]); path.close(); fill.setShader(null); fill.setColor(col); c.drawPath(path, fill); } public void ring(float x, float y, float rad, float s, int col) { line.setStrokeWidth(s); line.setColor(col); c.drawCircle(x, y, rad, line); }
    public boolean image(String f, float x, float y, float iw, float ih, float rad) {
        if (!pictures.containsKey(f)) { Bitmap b = null; try { BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f, o); o.inJustDecodeBounds = false; o.inSampleSize = Math.max(1, Math.min(o.outWidth, o.outHeight) / 400); b = BitmapFactory.decodeFile(f, o); } catch (RuntimeException ignored) { } pictures.put(f, b); } Bitmap b = pictures.get(f); if (b == null) return false;
        path.reset(); r.set(x, y, x + iw, y + ih); path.addRoundRect(r, rad, rad, Path.Direction.CW); c.save(); c.clipPath(path); float k = Math.max(iw / b.getWidth(), ih / b.getHeight()), bw = b.getWidth() * k, bh = b.getHeight() * k; r.set(x + (iw - bw) / 2, y + (ih - bh) / 2, x + (iw + bw) / 2, y + (ih + bh) / 2); c.drawBitmap(b, null, r, pic); c.restore(); return true;
    }
    public void clip(float x, float y, float cw, float ch) { c.save(); c.clipRect(x, y, x + cw, y + ch); } public void unclip() { c.restore(); }
}
