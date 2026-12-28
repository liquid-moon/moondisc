// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
import bdjrt.awt.geom.AffineTransform; import bdjrt.awt.image.ImageObserver; import java.util.*; import org.dvb.ui.*;
/** Graphics that only writes down what to draw. A backend runs the list later, on the GPU or the CPU. */
public final class Recorder extends DVBGraphics {
    private static ArrayList<Op> pending = new ArrayList<Op>(); private static final Font DEFAULT = new Font("Default", 0, 12);
    private final Image target; private Color color = Color.black; private Font font; private int dx, dy, cx1, cy1, cx2, cy2; private final int bx1, by1, bx2, by2; private boolean clipped; private float alpha = 1; private int rule = AlphaComposite.SRC_OVER; private Composite composite = AlphaComposite.SrcOver;
    Recorder(Image t) { this(t, 0, 0, t.w, t.h); }
    /** Drawing limited to a component's area. */
    Recorder(Image t, int x1, int y1, int x2, int y2) { target = t; bx1 = Math.max(0, x1); by1 = Math.max(0, y1); bx2 = Math.min(t.w, x2); by2 = Math.min(t.h, y2); cx1 = bx1; cy1 = by1; cx2 = bx2; cy2 = by2; }
    /** Everything drawn since the last call, in order. */
    public static ArrayList<Op> take() { synchronized (Recorder.class) { ArrayList<Op> p = pending; pending = new ArrayList<Op>(); return p; } }
    private void add(Op o) { if (cx1 >= cx2 || cy1 >= cy2) return; o.target = target; o.alpha = alpha; o.replace = rule == AlphaComposite.SRC; o.cx1 = cx1; o.cy1 = cy1; o.cx2 = cx2; o.cy2 = cy2; boolean full; synchronized (Recorder.class) { pending.add(o); full = pending.size() >= 10000; } if (full) Toolkit.host.show(); /* programs that time their own drawing must feel how long it takes */ if (target == Component.screen) BDRootWindow.changed(); }
    public Graphics create() { Recorder r = new Recorder(target, bx1, by1, bx2, by2); r.type = type; r.color = color; r.font = font; r.dx = dx; r.dy = dy; r.cx1 = cx1; r.cy1 = cy1; r.cx2 = cx2; r.cy2 = cy2; r.clipped = clipped; r.alpha = alpha; r.rule = rule; r.composite = composite; return r; }
    public void translate(int x, int y) { dx += x; dy += y; } public void setTransform(AffineTransform t) { dx = (int) t.tx; dy = (int) t.ty; } public AffineTransform getTransform() { return AffineTransform.getTranslateInstance(dx, dy); }
    public void setColor(Color c) { if (c != null) color = c; } public Color getColor() { return color; } public Font getFont() { return font == null ? DEFAULT : font; } public void setFont(Font f) { if (f != null) font = f; } public FontMetrics getFontMetrics(Font f) { return BDFontMetrics.getFontMetrics(f == null ? DEFAULT : f); }
    public void setPaintMode() { setComposite(AlphaComposite.SrcOver); } public void setXORMode(Color c) { }
    public Rectangle getClipBounds() { return clipped ? new Rectangle(cx1 - dx, cy1 - dy, cx2 - cx1, cy2 - cy1) : null; } public Shape getClip() { return getClipBounds(); }
    public void clipRect(int x, int y, int w, int h) { cx1 = Math.max(cx1, x + dx); cy1 = Math.max(cy1, y + dy); cx2 = Math.max(cx1, Math.min(cx2, x + dx + Math.max(0, w))); cy2 = Math.max(cy1, Math.min(cy2, y + dy + Math.max(0, h))); clipped = true; }
    public void setClip(int x, int y, int w, int h) { cx1 = bx1; cy1 = by1; cx2 = bx2; cy2 = by2; clipRect(x, y, w, h); } public void setClip(Shape s) { if (s == null) { cx1 = bx1; cy1 = by1; cx2 = bx2; cy2 = by2; clipped = false; } else { Rectangle r = s.getBounds(); setClip(r.x, r.y, r.width, r.height); } }
    public void setComposite(Composite c) { if (c instanceof AlphaComposite) { set(((AlphaComposite) c).getRule(), ((AlphaComposite) c).getAlpha()); composite = c; } else throw new IllegalArgumentException("composite " + c); } public Composite getComposite() { return composite; }
    public int[] getAvailableCompositeRules() { return new int[]{DVBAlphaComposite.CLEAR, DVBAlphaComposite.SRC, DVBAlphaComposite.SRC_OVER}; } public DVBAlphaComposite getDVBComposite() { AlphaComposite a = (AlphaComposite) composite; return DVBAlphaComposite.getInstance(a.getRule(), a.getAlpha()); }
    public void setDVBComposite(DVBAlphaComposite c) throws UnsupportedDrawingOperationException { int r = c.getRule(); if (r < 1 || r > 3) throw new UnsupportedDrawingOperationException("rule " + r); setComposite(AlphaComposite.getInstance(r, c.getAlpha())); }
    private void set(int r, float a) { if (r == AlphaComposite.CLEAR) { rule = AlphaComposite.SRC; alpha = 0; } else { rule = r == AlphaComposite.SRC ? r : AlphaComposite.SRC_OVER; alpha = a; } }
    public void fillRect(int x, int y, int w, int h) { if (w <= 0 || h <= 0) return; Op o = new Op(); o.x1 = x + dx; o.y1 = y + dy; o.x2 = o.x1 + w; o.y2 = o.y1 + h; o.color = Image.premultiply(color.getRGB()); add(o); }
    public void clearRect(int x, int y, int w, int h) { Color c = color; int r = rule; float a = alpha; color = new Color(0, 0, 0, 0); rule = AlphaComposite.SRC; alpha = 1; fillRect(x, y, w, h); color = c; rule = r; alpha = a; }
    public void copyArea(int x, int y, int w, int h, int a, int b) { Image t = new Image(w, h); Graphics2D g = (Graphics2D) t.getGraphics(); g.setComposite(AlphaComposite.Src); g.drawImage(target, 0, 0, w, h, x + dx, y + dy, x + dx + w, y + dy + h, null); int r = rule; float al = alpha; rule = AlphaComposite.SRC; alpha = 1; drawImage(t, x + a, y + b, null); rule = r; alpha = al; }
    public void drawLine(int x1, int y1, int x2, int y2) { if (x1 == x2 || y1 == y2) { fillRect(Math.min(x1, x2), Math.min(y1, y2), Math.abs(x2 - x1) + 1, Math.abs(y2 - y1) + 1); return; } int n = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1)); for (int i = 0; i <= n; i++) fillRect(x1 + Math.round((x2 - x1) * i / (float) n), y1 + Math.round((y2 - y1) * i / (float) n), 1, 1); }
    private static int inset(int i, int h, int aw, int ah) { int e = i < ah / 2 ? ah / 2 - i : i >= h - ah / 2 ? i - (h - ah / 2) + 1 : 0; if (e == 0 || ah == 0) return 0; double k = (e - .5) / (ah / 2.0); return (int) Math.round(aw / 2.0 * (1 - Math.sqrt(Math.max(0, 1 - k * k)))); }
    public void fillRoundRect(int x, int y, int w, int h, int aw, int ah) { aw = Math.min(aw, w); ah = Math.min(ah, h); for (int i = 0; i < h; ) { int d = inset(i, h, aw, ah), j = i + 1; while (j < h && inset(j, h, aw, ah) == d) j++; fillRect(x + d, y + i, w - 2 * d, j - i); i = j; } }
    public void drawRoundRect(int x, int y, int w, int h, int aw, int ah) { aw = Math.min(aw, w); ah = Math.min(ah, h); int p = inset(0, h, aw, ah); fillRect(x + p, y, w - 2 * p, 1); fillRect(x + p, y + h, w - 2 * p, 1); for (int i = 0; i < h; i++) { int d = inset(i, h, aw, ah), t = Math.max(1, Math.abs(d - p)); fillRect(x + d, y + i, t, 1); fillRect(x + w - d - t, y + i, t, 1); p = d; } }
    public void fillPolygon(int[] px, int[] py, int n) { Rectangle r = new Polygon(px, py, n).getBounds(); double[] xs = new double[n]; for (int y = r.y; y < r.y + r.height; y++) { int k = 0; double c = y + .5; for (int i = 0, j = n - 1; i < n; j = i++) if (py[i] <= c != py[j] <= c) xs[k++] = px[i] + (c - py[i]) * (px[j] - px[i]) / (py[j] - py[i]); Arrays.sort(xs, 0, k); for (int i = 0; i + 1 < k; i += 2) { int a = (int) Math.round(xs[i]); fillRect(a, y, (int) Math.round(xs[i + 1]) - a, 1); } } }
    public void drawString(String s, int x, int y) { if (s == null || s.length() == 0) return; Font f = getFont(); Image t = Toolkit.host.text(f, s, color.getRGB()); if (t != null) { int r = rule; rule = AlphaComposite.SRC_OVER; drawImage(t, x - pad(f), y - getFontMetrics(f).getAscent(), null); rule = r; } }
    /** Room left of the first letter in the pictures that Toolkit.Host.text makes. */
    public static int pad(Font f) { return 2 + f.getSize() / 4; }
    public boolean drawImage(Image i, int dx1, int dy1, int dx2, int dy2, int sx1, int sy1, int sx2, int sy2, ImageObserver ob) {
        if (i instanceof DVBBufferedImage) i = ((DVBBufferedImage) i).getImage(); if (i == null || dx1 == dx2 || dy1 == dy2 || sx1 == sx2 || sy1 == sy2) return true; Op o = new Op(); o.src = i;
        if (dx2 < dx1) { int t = dx1; dx1 = dx2; dx2 = t; t = sx1; sx1 = sx2; sx2 = t; } if (dy2 < dy1) { int t = dy1; dy1 = dy2; dy2 = t; t = sy1; sy1 = sy2; sy2 = t; }
        o.x1 = dx1 + dx; o.y1 = dy1 + dy; o.x2 = dx2 + dx; o.y2 = dy2 + dy; o.u1 = sx1; o.v1 = sy1; o.u2 = sx2; o.v2 = sy2; add(o); return true;
    }
}
