// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
/** Sound that lies in a file of its own beside the picture: some menus are one still picture with music that goes round. */
final class Music {
    private Udf fs; private BdFiles.Music now; private AudioPump pump; private long done, since; private boolean moving, away; private volatile long stopAt;
    private synchronized long time() { return done + (moving && !away ? System.nanoTime() / 1000000 - since : 0); }
    private void turn(boolean m, boolean a) { done = time(); since = System.nanoTime() / 1000000; moving = m; away = a; }
    /** The same music goes on when only the page of the menu has changed. first = time stamp of the clip's start, 45 kHz. */
    synchronized void play(Udf fs, final BdFiles.Music m, final long first, boolean moves, AudioPump.Mix mix, AudioPump.Raw raw, AudioPump.Log log) {
        if (now != null && this.fs == fs && now.same(m)) { stopAt = 0; turn(moves, away); return; } stop(); this.fs = fs; now = m; done = 0; since = System.nanoTime() / 1000000; moving = moves; final AudioPump[] me = new AudioPump[1];
        me[0] = pump = new AudioPump(fs, "BDMV/STREAM/" + m.clip + ".m2ts", m.pid, m.code, first, mix, new AudioPump.Clock() {
            public long position() { long s = stopAt; if (s > 0 && System.nanoTime() > s) { me[0].stop(); gone(me[0]); return -1; } return place(m, first, time()); }
            public boolean moving() { synchronized (Music.this) { return moving && !away && (m.repeat || time() < (m.out - m.in) / 45); } } }, new TrackOut(), log); pump.raw = raw;
        log.line("music " + m.clip + (m.repeat ? ", again and again" : "")); Thread t = new Thread(pump, "disc-music"); t.setPriority(Thread.MAX_PRIORITY); t.start();
    }
    /** Place in the clip after so much time, in ms. */
    static long place(BdFiles.Music m, long first, long ms) { long len = Math.max(1, (m.out - m.in) / 45); return Math.max(0, m.in - first) / 45 + (m.repeat ? ms % len : Math.min(ms, len)); }
    private synchronized void gone(AudioPump p) { if (pump == p) { pump = null; now = null; stopAt = 0; } }
    synchronized void moving(boolean on) { if (on != moving) turn(on, away); }
    /** The app is in the background. */ synchronized void away(boolean on) { if (on != away) turn(moving, on); }
    /** The next page may go on with it. */ synchronized void stopSoon() { if (pump != null && stopAt == 0) stopAt = System.nanoTime() + 800000000L; }
    synchronized void stop() { if (pump != null) pump.stop(); pump = null; now = null; stopAt = 0; }
}
