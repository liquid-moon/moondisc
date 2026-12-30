// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.io.File;
import java.util.*;

/** Notes what the interface asks for, in place of a real player. */
final class FakeHost implements Ui.Host {
    final StringBuilder log = new StringBuilder();
    long t = 100000;
    boolean menu;
    DiscCore.State s = new DiscCore.State();
    List<Ui.Recent> r = new ArrayList<Ui.Recent>();
    void l(String x) { log.append(x).append(' '); }
    public void pickFolder() { l("folder"); } public void pick() { l("pick"); }
    public void openRecent(Ui.Recent x) { l("open:" + x.name); }
    public void openFile(File f) { l("file"); }
    public void forget(Ui.Recent x) { r.remove(x); l("forget"); }
    Net net;
    public Net net() { return net; }
    public void addNet(Net.Server o) { l("addnet"); }
    public void openNet(Net.Server a, String b, String c) { l("net:" + b + ":" + c); }
    public List<Ui.Recent> recents() { return r; }
    String trouble; public String trouble() { return trouble; }
    boolean three; int eyes = 1;
    public boolean disc3d() { return three; }
    boolean weak; public boolean weak3d() { return weak; }
    public int eyes() { return eyes; }
    public void eyes(int m) { eyes = m; l("eyes" + m); }
    public int hdrNow() { return 0; }
    public String hdrText() { return L.t("auto"); }
    public void hdrSwitch() { l("hdr"); }
    public boolean needFiles() { return false; }
    public void askFiles() { }
    public File[] roots() { return new File[]{new File("/tmp")}; }
    String drive;
    public String driveName() { return drive; } boolean sure = true; public boolean driveSure() { return sure; }
    public void openDrive() { l("drive"); }
    public DiscCore.State state() { return s; }
    public boolean menuShown() { return menu; }
    int drawn; public int drawn() { return drawn; } boolean places = true; public boolean places() { return places; } public void buzz(boolean s) { }
    long before; public long before() { return before; }
    public boolean point(float x, float y) { return false; }
    public void disc(int k) { l("disc" + k); }
    public void pause(boolean o) { s.playing = !o; l(o ? "pause" : "play"); }
    public void seek(long m) { s.pos = m; l("seek" + m); }
    public void audio(int n) { s.audioNow = n; l("audio" + n); }
    public void subtitle(int n) { s.subNow = n; l("sub" + n); }
    public void closeDisc() { l("close"); }
    public void quit() { l("quit"); }
    public void share() { l("share"); }
    public void set(Settings.Item i) { l("set:" + i.key + "=" + i.now()); }
    public String cleanable(boolean p) { return p ? "12.3 MB" : "4"; }
    public void clean(boolean p) { l("clean" + p); }
    public String about() { return "0.13"; }
    public void changed() { }
    public long now() { return t; }
}
