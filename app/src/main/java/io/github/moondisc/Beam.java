// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.app.*; import android.content.*; import android.graphics.Color; import android.hardware.display.DisplayManager; import android.os.*; import android.view.*; import android.widget.FrameLayout; import java.util.*;
/** A 3D disc on a TV at a phone's HDMI cable. The system would copy the phone's screen, which is longer than 16:9: with black sides the TV cuts the two halves in the wrong place. So picture and menu get the whole TV, and the phone keeps the buttons. */
final class Beam {
    interface Log { void line(String s); }
    private final Activity a; private final FrameLayout home; private final View[] views; private final Log log; private Presentation now; private int tries; private final Handler main = new Handler(Looper.getMainLooper());
    /** The views are the lowest ones in home, in this order. */ Beam(Activity a, FrameLayout home, View[] views, Log log) { this.a = a; this.home = home; this.views = views; this.log = log; }
    boolean on() { return now != null; }
    private Display find() { Display[] d = ((DisplayManager) a.getSystemService(Context.DISPLAY_SERVICE)).getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION); return d.length == 0 ? null : d[0]; }
    /** How the eyes have to be placed on the screen in use, see Stereo; 0 = as the user likes. */
    int layout() { int w = views[0].getWidth(), h = views[0].getHeight(); return now == null || !Stereo.whole(w, h) ? 0 : Stereo.gap(w, h) > 0 ? Stereo.TOP : Stereo.SIDE; }
    /** False when there is no other screen. */
    boolean show() { tries = 0; return open(); }
    private boolean open() {
        if (now != null) return true; final Display d = find(); if (d == null) { log.line("no screen on a cable"); return false; }
        Display.Mode[] all = d.getSupportedModes(); int[][] m = new int[all.length][]; for (int i = 0; i < m.length; i++) m[i] = new int[]{all[i].getModeId(), all[i].getPhysicalWidth(), all[i].getPhysicalHeight(), Math.round(all[i].getRefreshRate() * 1000)}; int[] way = Stereo.pick(m); int want = way == null || way[1] == d.getMode().getPhysicalWidth() && way[2] == d.getMode().getPhysicalHeight() ? 0 : way[0];
        log.line("screen on a cable: " + d.getName() + ", " + d.getMode() + " of " + Arrays.toString(all) + ", asking for " + want);
        final Presentation p = new Presentation(a, d); Window w = p.getWindow(); w.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS); if (want != 0) { WindowManager.LayoutParams l = w.getAttributes(); l.preferredDisplayModeId = want; w.setAttributes(l); }
        FrameLayout f = new FrameLayout(a); f.setBackgroundColor(Color.BLACK); for (View v : views) { home.removeView(v); f.addView(v); } p.setContentView(f); now = p;
        p.setOnDismissListener(new DialogInterface.OnDismissListener() { public void onDismiss(DialogInterface i) { if (now != p) return; back(); final boolean there = find() != null; log.line("the other screen closed" + (there ? ", still connected" : "")); if (there && tries++ < 2) main.postDelayed(new Runnable() { public void run() { if (!a.isDestroyed()) open(); } }, 300); } });
        try { p.show(); w.setLayout(-1, -1); } catch (RuntimeException e) { log.line("other screen: " + e); back(); return false; }
        main.postDelayed(new Runnable() { public void run() { if (now == p) log.line("on the other screen: " + d.getMode() + ", picture " + views[0].getWidth() + "x" + views[0].getHeight()); } }, 3000); return true;
    }
    private void back() { now = null; for (int i = 0; i < views.length; i++) { ViewGroup g = (ViewGroup) views[i].getParent(); if (g != null) g.removeView(views[i]); home.addView(views[i], i); } }
    void hide() { main.removeCallbacksAndMessages(null); Presentation p = now; if (p == null) return; back(); p.dismiss(); }
}
