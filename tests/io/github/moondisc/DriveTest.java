package io.github.moondisc;

import java.io.IOException;
import java.util.*;

/** A made-up optical drive on USB, with the troubles real ones have, and the commands of DVD menus. */
public class DriveTest {
    static int bad;
    static void check(String what, boolean ok) { if (!ok) bad++; System.out.println((ok ? "ok   " : "FAIL ") + what); }

    /** Answers like a drive: spins up slowly, reports a changed disc once, and may stall or refuse. */
    static class Drive implements Optical.Pipe {
        final byte[] disc; int kind = 5, spinning = 2, attention = 1, reads, resets, drop = -1; boolean empty, locked;
        private byte[] data; private int at; private byte[] result; private int[] sense = {0, 0, 0}; private boolean stalled;
        Drive(byte[] d) { disc = d; }
        public int send(byte[] b, int n, int ms) {
            if (n != 31 || b[0] != 'U') return -1;
            int want = (b[8] & 255) | (b[9] & 255) << 8 | (b[10] & 255) << 16, c = b[15] & 255, status = 0;
            data = new byte[0]; at = 0;
            if (c == 0x12) { data = new byte[36]; data[0] = (byte) kind; byte[] name = "ACME    BD Writer X1    ".getBytes(); System.arraycopy(name, 0, data, 8, name.length); }
            else if (c == 3) { data = new byte[18]; data[2] = (byte) sense[0]; data[12] = (byte) sense[1]; data[13] = (byte) sense[2]; }
            else if (attention > 0) { attention--; status = 1; sense = new int[]{6, 0x28, 0}; }
            else if (empty) { status = 1; sense = new int[]{2, 0x3A, 0}; }
            else if (spinning > 0) { spinning--; status = 1; sense = new int[]{2, 4, 1}; }
            else if (c == 0x25) { int last = disc.length / 2048 - 1; data = new byte[]{(byte) (last >> 24), (byte) (last >> 16), (byte) (last >> 8), (byte) last, 0, 0, 8, 0}; }
            else if (c == 0x28) {
                reads++;
                int first = (b[17] & 255) << 24 | (b[18] & 255) << 16 | (b[19] & 255) << 8 | b[20] & 255, k = (b[22] & 255) << 8 | b[23] & 255;
                if (locked) { status = 1; sense = new int[]{5, 0x6F, 3}; }
                else if (reads == drop) { result = null; return 31; }
                else if ((first + k) * 2048 > disc.length) { status = 1; sense = new int[]{5, 0x21, 0}; }
                else data = Arrays.copyOfRange(disc, first * 2048, (first + k) * 2048);
            }
            stalled = status != 0 && want > 0;
            result = new byte[13]; System.arraycopy(b, 0, result, 0, 8); result[3] = 'S'; result[12] = (byte) status;
            return 31;
        }
        public int receive(byte[] b, int o, int n, int ms) {
            if (result == null || stalled) return -1;
            if (at < data.length) { int k = Math.min(n, data.length - at); System.arraycopy(data, at, b, o, k); at += k; return k; }
            System.arraycopy(result, 0, b, o, 13); return 13;
        }
        public void clear(boolean in) { stalled = false; }
        public void reset() { resets++; stalled = false; }
        public void close() { }
    }
    static String fails(Drive d) { try { Optical o = new Optical(d); o.read(0, new byte[10], 0, 10); return null; } catch (IOException e) { return e.getMessage(); } }

    static long command(String hex) { return new java.math.BigInteger(hex.replace(" ", ""), 16).longValue(); }

    public static void main(String[] a) throws Exception {
        byte[] d = new byte[2048 * 300]; new Random(1).nextBytes(d);
        Drive v = new Drive(d); Optical o = new Optical(v);
        check("drive found: " + o.name, o.name.equals("ACME BD Writer X1") && o.size() == d.length);
        byte[] b = new byte[200000]; o.read(70001, b, 0, b.length);
        check("reads across pieces", Arrays.equals(b, Arrays.copyOfRange(d, 70001, 270001)));
        int n = v.reads; o.read(70001, b, 0, 1000); check("reads nothing twice", v.reads == n);
        byte[] end = new byte[100]; o.read(d.length - 100, end, 0, 100); check("the last sector", Arrays.equals(end, Arrays.copyOfRange(d, d.length - 100, d.length)));
        boolean past = false; try { o.read(d.length - 10, b, 0, 100); } catch (IOException e) { past = true; } check("nothing after the end", past);
        v = new Drive(d); v.drop = 2; o = new Optical(v); o.read(0, b, 0, 200000); check("goes on after a lost answer", v.resets == 1 && Arrays.equals(b, Arrays.copyOf(d, 200000)));
        v = new Drive(d); v.empty = true; check("no disc", "usb_no_disc".equals(fails(v)));
        v = new Drive(d); v.locked = true; check("a protected disc is left alone", "e_locked_disc".equals(fails(v)));
        v = new Drive(d); v.kind = 0; check("a memory stick is no drive", "usb_not_optical".equals(fails(v)));

        DvdVm m = new DvdVm();
        check("set and jump", (m.run(new long[]{command("71 00 00 03 00 05 00 00"), command("30 02 00 00 00 02 00 00")}) + "").startsWith(DvdVm.TITLE + "(2") && m.g[3] == 5);
        check("compare, true", m.run(new long[]{command("20 A4 00 03 00 05 00 07")}).a == 7);
        check("compare, false", m.run(new long[]{command("20 A4 00 03 00 06 00 07")}) == null);
        check("goto passes over a line", m.run(new long[]{command("00 01 00 00 00 00 00 03"), command("71 00 00 03 00 09 00 00"), command("20 04 00 00 00 00 00 04")}).a == 4 && m.g[3] == 5);
        check("a loop without end stops", m.run(new long[]{command("00 01 00 00 00 00 00 01")}) == null);
        m.run(new long[]{command("56 00 00 00 08 00 00 00")}); check("choose a button", m.s[8] == 0x0800);
        m.run(new long[]{command("51 00 00 81 C2 00 00 00")}); check("choose tracks", m.s[1] == 1 && m.s[2] == 0x42);
        DvdVm.Go g = m.run(new long[]{command("30 08 00 00 02 42 00 00")}); check("call a menu and come back to cell 2: " + g, g.call && g.what == DvdVm.DISC_MENU && g.a == 2 && g.back == 2);
        System.out.println("failed: " + bad);
        System.exit(bad == 0 ? 0 : 1);
    }
}
