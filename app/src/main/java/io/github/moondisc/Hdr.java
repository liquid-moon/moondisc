// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.app.Activity; import android.content.SharedPreferences; import android.os.Build; import android.view.Display; import java.util.*;
/** Whether the screen in use can show HDR, and whether the user wants it. The video layer goes to the screen as HDR by itself once it is marked so; TVs switch over HDMI. */
final class Hdr {
    private final Activity a; private final SharedPreferences store; private String types = ""; private boolean can; Hdr(Activity a) { this.a = a; store = a.getSharedPreferences("player", 0); look(); }
    /** Asks the screen again: another TV may be connected. */
    void look() { StringBuilder b = new StringBuilder(); boolean ok = false; try { if (Build.VERSION.SDK_INT >= 24) { Display.HdrCapabilities c = a.getWindowManager().getDefaultDisplay().getHdrCapabilities(); if (c != null) for (int t : c.getSupportedHdrTypes()) { if (t == 2 || t == 4) ok = true; b.append(b.length() > 0 ? ", " : "").append(t == 1 ? "Dolby Vision" : t == 2 ? "HDR10" : t == 3 ? "HLG" : t == 4 ? "HDR10+" : "" + t); } } } catch (RuntimeException ignored) { } can = ok; types = b.toString(); }
    boolean can() { return can; } String types() { return types; } boolean auto() { return store.getBoolean("hdr", true); } boolean use() { return can && auto(); } void auto(boolean on) { store.edit().putBoolean("hdr", on).apply(); }
    /** How much brighter than normal white the screen goes right now; 0 = the device does not say. */
    float ratio() { if (Build.VERSION.SDK_INT >= 34) try { Display d = a.getWindowManager().getDefaultDisplay(); if ((Boolean) Display.class.getMethod("isHdrSdrRatioAvailable").invoke(d)) return (Float) Display.class.getMethod("getHdrSdrRatio").invoke(d); } catch (Exception ignored) { } return 0; }
}
