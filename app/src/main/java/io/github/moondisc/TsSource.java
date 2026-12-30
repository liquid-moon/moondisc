// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import android.media.MediaDataSource; import java.io.IOException; import java.util.*;
/** A disc clip as a plain transport stream with one video and one chosen audio track, which is all Android's player can be told to play. Subtitle packets are copied to Subs on the way. */
final class TsSource extends MediaDataSource {
    private final Udf fs; private final Udf.Node file; private final byte[] buf = new byte[192 * 512]; private final Subs subs; private int pmtPid = -1, audio, audioType; private byte[] pmt; private final Set<Integer> pg = new HashSet<Integer>(); private final boolean silent; private byte[] pat; private long base; private int extra; private boolean sized = true; private int video = -1;
    TsSource(Udf fs, String path, int audioPid, Subs subs, boolean silent) throws IOException { this.silent = silent; this.fs = fs; this.subs = subs; file = fs.find(path); if (file == null) throw new IOException(L.t("e_missing", path)); audio = audioPid; scan(); }
    /** A DVD clip, which says itself what is in it. */
    TsSource(DvdClip c, int audioPid) { silent = true; fs = null; subs = null; file = null; video = DvdClip.VIDEO; videoType = 2; tones.addAll(c.sounds.keySet()); if (c.sounds.containsKey(audioPid)) { audio = audioPid; audioType = c.sounds.get(audioPid); } }
    /** Stream type of the audio track in use, as written on the disc; 0 = none. */
    int videoPid() { return video; } int videoType() { return videoType; } Set<Integer> subtitles() { return pg; } /** All sound tracks. */ Set<Integer> sounds() { return tones; } private final Set<Integer> tones = new HashSet<Integer>(); private int videoType;
    int audioType() { return audioType; } int audioPid() { return audio; }
    private static int pid(byte[] b, int o) { return (b[o + 1] & 31) << 8 | b[o + 2] & 255; }
    private static int payload(byte[] b, int o) { int c = b[o + 3] >> 4 & 3; return (c & 1) == 0 ? 188 : c == 3 ? 5 + (b[o + 4] & 255) : 4; }
    /** Reads the program table and writes a shorter one. */
    private void scan() throws IOException {
        byte[] sec = null; int have = 0; search: for (long p = 0; p < 20480; p += 512) { int got = fs.read(file, p * 192, buf, 0, buf.length); if (got < 192) return; for (int i = 0; i < got / 192; i++) {
            int o = i * 192 + 4, id = pid(buf, o), q = payload(buf, o); if (q >= 187) continue; boolean start = (buf[o + 1] & 0x40) != 0;
            if (id == 0 && start && pmtPid < 0) { pat = Arrays.copyOfRange(buf, o, o + 188); q += 1 + (buf[o + q] & 255); int end = q + 3 + ((buf[o + q + 1] & 15) << 8 | buf[o + q + 2] & 255) - 4; for (q += 8; q + 4 <= end && q + 4 <= 188; q += 4) if ((buf[o + q] | buf[o + q + 1]) != 0) { pmtPid = pid(buf, o + q + 1); break; } }
            else if (id == pmtPid && pmtPid > 0) { if (start) { q += 1 + (buf[o + q] & 255); if (q > 185) continue; sec = new byte[3 + ((buf[o + q + 1] & 15) << 8 | buf[o + q + 2] & 255)]; have = 0; } else if (sec == null) continue; int n = Math.min(188 - q, sec.length - have); System.arraycopy(buf, o + q, sec, have, n); have += n; if (have == sec.length) break search; }
        } }
        if (sec == null || have < sec.length || sec.length < 16) return; int q = 12 + ((sec[10] & 15) << 8 | sec[11] & 255), end = sec.length - 4, vt = 0, first = 0, ft = 0; boolean found = false;
        for (int l; q + 5 <= end; q += 5 + l) { int t = sec[q] & 255, id = (sec[q + 1] & 31) << 8 | sec[q + 2] & 255; l = (sec[q + 3] & 15) << 8 | sec[q + 4] & 255; if (t == 1 || t == 2 || t == 0x1b || t == 0x24 || t == 0xea) { if (video < 0) { video = id; vt = videoType = t; } } else if (t >= 0x80 && t <= 0x86) { tones.add(id); if (first == 0) { first = id; ft = t; } if (id == audio) { found = true; audioType = t; } } else if (t == 0x90) pg.add(id); }
        if (!found) { audio = audio < 0 ? 0 : first; audioType = audio == 0 ? 0 : ft; } /* below 0: no sound wanted from this clip */ int n = audio > 0 && !silent ? 2 : 1; byte[] s = new byte[12 + 5 * n + 4]; System.arraycopy(sec, 0, s, 0, 10); s[1] = (byte) (sec[1] & 0xF0); s[2] = (byte) (s.length - 3); s[10] = (byte) 0xF0; entry(s, 12, vt, video); if (n == 2) entry(s, 17, audioType == 0x83 ? 0x81 : audioType == 0x84 ? 0x87 : audioType == 0x82 || audioType == 0x85 || audioType == 0x86 ? 0x8A : audioType, audio);
        int crc = -1; for (int i = 0; i < s.length - 4; i++) { crc ^= s[i] << 24; for (int k = 0; k < 8; k++) crc = crc < 0 ? crc << 1 ^ 0x04C11DB7 : crc << 1; } for (int i = 0; i < 4; i++) s[s.length - 4 + i] = (byte) (crc >> 24 - 8 * i);
        byte[] p = new byte[188]; Arrays.fill(p, (byte) 255); p[0] = 0x47; p[1] = (byte) (0x40 | pmtPid >> 8); p[2] = (byte) pmtPid; p[3] = 0x10; p[4] = 0; System.arraycopy(s, 0, p, 5, s.length); if (video >= 0) pmt = p;
    }
    private static void entry(byte[] s, int o, int type, int pid) { s[o] = (byte) type; s[o + 1] = (byte) (0xE0 | pid >> 8); s[o + 2] = (byte) pid; s[o + 3] = (byte) 0xF0; }
    /** Changes one packet in place. Depends only on the packet, so any part of the file can be read in any order. */
    private void edit(byte[] b, int o, long index) {
        int id = pid(b, o); if (id == pmtPid && pmt != null) { if ((b[o + 1] & 0x40) != 0) { int cc = b[o + 3] & 15; System.arraycopy(pmt, 0, b, o, 188); b[o + 3] |= cc; } else { b[o + 1] = 0x1F; b[o + 2] = (byte) 0xFF; } return; }
        if (!silent && id == audio && (audioType == 0x83 || audioType == 0x85 || audioType == 0x86) && (b[o + 1] & 0x40) != 0) { // the plain AC-3 or DTS part shares the track with a part Android cannot decode; without its start flag that part counts as padding
            int q = payload(b, o); if (q > 176) return; q += 9 + (b[o + q + 8] & 255); if (q > 184) return; int sync = (b[o + q] & 255) << 8 | b[o + q + 1] & 255; if (sync != (audioType == 0x83 ? 0x0B77 : 0x7FFE)) b[o + 1] &= ~0x40; return;
        }
        if (subs != null && pg.contains(id)) subs.packet(id, index, b, o, payload(b, o));
    }
    /** Serves the clip from a later packet on, with the program tables put in front. Returns the time stamp (45 kHz) of the first picture there, or -1 when there is none and nothing was changed. */
    long startAt(long packet) throws IOException {
        if (pat == null || pmt == null || packet <= 0 || packet >= file.size / 192) return -1;
        for (long p = packet; p < packet + 20480; p += 512) { int got = fs.read(file, p * 192, buf, 0, buf.length); if (got < 192) return -1; for (int i = 0; i < got / 192; i++) {
            int o = i * 192 + 4; if (pid(buf, o) != video || (buf[o + 1] & 0x40) == 0) continue; int q = o + payload(buf, o); if (q - o > 174 || (buf[q + 7] & 0x80) == 0) continue;
            long t = (buf[q + 9] >> 1 & 7L) << 30 | (buf[q + 10] & 255L) << 22 | (buf[q + 11] >> 1 & 127L) << 15 | (buf[q + 12] & 255L) << 7 | buf[q + 13] >> 1 & 127L; base = p + i; extra = 2; return t >> 1;
        } }
        return -1;
    }
    /** Without a size Android skips guessing the length, which can take two seconds each time. */
    void hideSize() { sized = false; }
    private long size() { return (file.size / 192 - base + extra) * 188; }
    public synchronized int readAt(long pos, byte[] out, int off, int size) throws IOException {
        if (size == 0) return 0; long end = size(); if (pos >= end) return -1; size = (int) Math.min(size, end - pos); int done = 0;
        while (pos < extra * 188L && done < size) { byte[] t = pos < 188 ? pat : pmt; int in = (int) (pos % 188), n = Math.min(188 - in, size - done); System.arraycopy(t, in, out, off + done, n); done += n; pos += n; }
        while (done < size) {
            long pkt = pos / 188 - extra + base; int in = (int) (pos % 188); int want = Math.min(512, (in + size - done + 187) / 188), got = fs.read(file, pkt * 192, buf, 0, want * 192); if (got <= 0) break;
            for (int i = 0; i < got / 192 && done < size; i++) { edit(buf, i * 192 + 4, pkt + i); int n = Math.min(188 - in, size - done); System.arraycopy(buf, i * 192 + 4 + in, out, off + done, n); done += n; pos += n; in = 0; }
        }
        return done == 0 ? -1 : done;
    }
    public long getSize() { return sized ? size() : -1; }
    public void close() { }
}
