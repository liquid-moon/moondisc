// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
import java.util.*; import org.videolan.Logger;
/** The BD-J graphics plane. Drawing shows up on sync(), or by itself shortly after the menu stops drawing. */
public class BDRootWindow extends Frame {
    private static volatile BDRootWindow current; private Font defaultFont; private Timer timer = new Timer("menu-refresh", true); private TimerTask task; private int count; private static final Logger logger = Logger.getLogger("BDRootWindow");
    public BDRootWindow() { setBackground(new Color(0, 0, 0, 0)); current = this; }
    static void changed() { BDRootWindow w = current; if (w != null) w.notifyChanged(); }
    public Font getDefaultFont() { return defaultFont; } public void setDefaultFont(String id) { defaultFont = null; if (id != null && !id.equals("*****")) try { defaultFont = new org.dvb.ui.FontFactory().createFont(id); } catch (Exception e) { logger.error("default font " + id + ": " + e); } setFont(defaultFont); }
    public void notifyChanged() { synchronized (this) { count++; if (timer == null || task != null) return; task = new TimerTask() { private int seen = count; public void run() { synchronized (BDRootWindow.this) { if (task != this) return; if (seen != count) { seen = count; return; } } sync(); } }; timer.schedule(task, 40, 40); } }
    public void sync() { synchronized (this) { if (task != null) { task.cancel(); task = null; } } Toolkit.host.show(); }
    public void setVisible(boolean v) { super.setVisible(v); org.videolan.Libbluray.host.planeVisible(v); }
    public void clearOverlay() { Graphics g = new Recorder(screen); g.clearRect(0, 0, screen.w, screen.h); if (isVisible()) return; sync(); }
    public void repaint(long t, int x, int y, int w, int h) { }
    public void dispose() { synchronized (this) { if (timer != null) timer.cancel(); timer = null; task = null; } super.dispose(); org.videolan.Libbluray.host.planeVisible(false); if (current == this) current = null; }
}
