// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.io.*; import java.util.*;
/** Which way a box should send the picture to the TV. Boxes on a 4K TV send 4K all the time and enlarge everything themselves; the TV then has nothing left to enlarge, though it often does so better. So discs below 4K can go out in 1080p. */
final class Output {
    /** The film of a Blu-ray: {height, pictures in 1000 seconds or 0}. Null = not known. */
    static int[] film(File root) {
        File[] f = new File(root, "BDMV/PLAYLIST").listFiles(); if (f == null) return null; List<BdFiles.Playlist> all = new ArrayList<BdFiles.Playlist>();
        for (File x : f) { String n = x.getName().toLowerCase(Locale.ROOT); if (n.matches("\\d{5}\\.mpls")) try { all.add(BdFiles.playlist(BdFiles.read(x), Integer.parseInt(n.substring(0, 5)))); } catch (IOException ignored) { } catch (RuntimeException ignored) { } }
        BdFiles.Playlist l = BdFiles.film(all); if (l == null || l.items[0].streams[0].length == 0 || l.items[0].streams[0][0] == null) return null; org.videolan.StreamInfo s = l.items[0].streams[0][0];
        int k = s.getFormat(), r = s.getRate(); int[] high = {0, 480, 576, 480, 1080, 720, 1080, 576, 2160}, rate = {0, 23976, 24000, 25000, 29970, 0, 50000, 59940}; return k < 1 || k >= high.length ? null : new int[]{high[k], r < 0 || r >= rate.length ? 0 : rate[r]};
    }
    /** The way out for a film, or null to leave everything as it is. Ways are {id, width, height, 1000 x Hz}; now is the one in use without this setting. Rate 0 = keep the one in use. */
    static int[] pick(int[][] ways, int[] now, int[] film, boolean follow) {
        if (film == null || film[0] > 1080 || now[2] < 2160) return null; int want = follow && film[1] > 0 ? film[1] : 0; int[] best = null; long least = Long.MAX_VALUE;
        for (int[] w : ways) { if (w[1] != 1920 || w[2] != 1080) continue; long d = want == 0 ? Math.abs(w[3] - now[3]) : off(w[3], want); if (d < least) { least = d; best = w; } } return best;
    }
    /** How badly a screen rate suits a film: the same is best for 24 pictures; faster films look the same at twice their rate, and menus move better. */
    private static long off(int hz, int film) { boolean slow = film < 24500; int[] times = slow ? new int[]{1, 2, 5} : film < 40000 ? new int[]{2, 1, 4} : new int[]{1, 2}; for (int i = 0; i < times.length; i++) { long d = Math.abs(hz - (long) film * times[i]); if (d <= 30L * times[i]) return i * 1000L + d; } return 100000 + Math.abs(hz - 60000); }
}
