// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.io.*;
/** The menu's button sounds (AUXDATA/sound.bdmv), 48 kHz 16-bit. */
final class SoundBank {
    final short[][] pcm; final int[] channels;
    SoundBank(byte[] b) throws IOException {
        if (b.length < 46 || b[0] != 'B' || b[1] != 'C' || b[2] != 'L' || b[3] != 'K') throw new IOException("sound.bdmv format"); int start = i32(b, 8), n = b[45] & 255; pcm = new short[n][]; channels = new int[n]; long all = 0;
        for (int i = 0; i < n; i++) { int o = 46 + i * 10; channels[i] = (b[o] >> 4 & 15) == 3 ? 2 : 1; long at = start + (i32(b, o + 2) & 0xFFFFFFFFL); int len = (int) Math.max(0, Math.min(i32(b, o + 6) & 0xFFFFFFFFL, b.length - at)) / 2; if ((all += len) > b.length * 2L) throw new IOException("sound.bdmv size"); /* damaged lists can name the same samples again and again */ short[] s = pcm[i] = new short[len]; for (int k = 0; k < len; k++) s[k] = (short) (b[(int) at + 2 * k] << 8 | b[(int) at + 2 * k + 1] & 255); }
    }
    /** A single sound: the disc's own format, WAV, or bare 48 kHz stereo samples. */
    static SoundBank file(byte[] b) throws IOException {
        if (b.length > 46 && b[0] == 'B' && b[1] == 'C') return new SoundBank(b); boolean wav = b.length > 44 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F'; int o = 0, n = b.length, ch = 2; /* the length of the last part may be wrong */
        if (wav) { for (o = 12; o + 8 <= b.length; ) { int len = b[o + 4] & 255 | (b[o + 5] & 255) << 8 | (b[o + 6] & 255) << 16 | b[o + 7] << 24; if (b[o] == 'f' && b[o + 1] == 'm') { ch = b[o + 10]; if (b[o + 8] != 1 || b[o + 22] != 16 || ch < 1 || ch > 2) throw new IOException("WAV"); } if (b[o] == 'd' && b[o + 1] == 'a') { o += 8; n = len < 0 ? b.length : (int) Math.min(b.length, (long) o + len); break; } if (len < 0) break; o += 8 + len + (len & 1); } } else if (b.length > 1 && (b[0] == 0x0B && b[1] == 0x77 || b[0] == 0x7F && b[1] == (byte) 0xFE)) throw new IOException("compressed audio");
        short[] s = new short[Math.max(0, n - o) / 2]; for (int k = 0; k < s.length; k++) { int x = o + 2 * k; s[k] = (short) (wav ? b[x] & 255 | b[x + 1] << 8 : b[x] << 8 | b[x + 1] & 255); } return new SoundBank(s, ch);
    }
    private SoundBank(short[] s, int ch) { pcm = new short[][]{s}; channels = new int[]{ch}; }
    int ms(int i) { return pcm[i].length / channels[i] / 48; }
    private static int i32(byte[] b, int o) { return b[o] << 24 | (b[o + 1] & 255) << 16 | (b[o + 2] & 255) << 8 | b[o + 3] & 255; }
}
