// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;

/** Draws the player's interface on a PC. */
final class Screen implements Pen {
    static Font regular, bold;
    static final Set<String> shortened = new TreeSet<>();
    private final Graphics2D g; private final float w, h; private final Deque<Shape> clips = new ArrayDeque<>();

    Screen(Graphics2D g, float w, float h) { this.g = g; this.w = w; this.h = h; }

    static Font font(String file) throws Exception {
        Font[] l = Font.createFonts(new File(file));
        for (Font f : l) { String n = f.getFontName(Locale.ENGLISH); if (n.contains(" TC") && !n.contains("Mono")) return f; }
        return l[0];
    }

    /** Draws twice, as the first pass may still settle the scroll position. */
    static void shot(Ui u, int w, int h, File to) throws Exception {
        BufferedImage i = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = i.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setPaint(new GradientPaint(0, 0, new Color(0x35506B), w, h, new Color(0xB97A56)));
        g.fillRect(0, 0, w, h);
        u.draw(new Screen(g, w, h));
        u.draw(new Screen(g, w, h));
        if (to != null) { to.getParentFile().mkdirs(); javax.imageio.ImageIO.write(i, "png", to); }
    }

    private Font f(float size, boolean b) { return (b ? bold : regular).deriveFont(size); }
    public float width() { return w; }
    public float height() { return h; }
    public void rect(float x, float y, float w, float h, float r, int c) { g.setColor(new Color(c, true)); g.fill(new RoundRectangle2D.Float(x, y, w, h, 2 * r, 2 * r)); }
    public void fade(float x, float y, float w, float h, int a, int b) { g.setPaint(new GradientPaint(0, y, new Color(a, true), 0, y + h, new Color(b, true))); g.fill(new Rectangle2D.Float(x, y, w, h)); }
    public float measure(String s, float size, boolean b) { return (float) f(size, b).getStringBounds(s, g.getFontRenderContext()).getWidth(); }
    public void text(String s, float x, float y, float size, int c, int align, boolean b) {
        if (s.endsWith("…")) shortened.add(s);
        g.setFont(f(size, b)); g.setColor(new Color(c, true)); g.drawString(s, x - (align == 0 ? 0 : measure(s, size, b) / (align == 1 ? 2 : 1)), y);
    }
    public void poly(float[] p, int c) { Path2D.Float q = new Path2D.Float(); q.moveTo(p[0], p[1]); for (int i = 2; i < p.length; i += 2) q.lineTo(p[i], p[i + 1]); q.closePath(); g.setColor(new Color(c, true)); g.fill(q); }
    public void ring(float x, float y, float r, float s, int c) { g.setColor(new Color(c, true)); g.setStroke(new BasicStroke(s)); g.draw(new Ellipse2D.Float(x - r, y - r, 2 * r, 2 * r)); }
    public boolean image(String p, float x, float y, float w, float h, float r) { return false; }
    public void clip(float x, float y, float w, float h) { clips.push(g.getClip() == null ? new Rectangle2D.Float(0, 0, this.w, this.h) : g.getClip()); g.clip(new Rectangle2D.Float(x, y, w, h)); }
    public void unclip() { g.setClip(clips.pop()); }
}
