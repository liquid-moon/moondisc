// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.util.*;

/** The commands on a DVD, 8 bytes each: they count in registers, compare, and say where to go next. */
final class DvdVm {
    /** Where to go. Below 32 are places near the present one; the rest name them. */
    static final int NONE = 0, TOP_CELL = 1, NEXT_CELL = 2, PREV_CELL = 3, TOP_PROGRAM = 5, NEXT_PROGRAM = 6, PREV_PROGRAM = 7, TOP_CHAIN = 9, NEXT_CHAIN = 10, PREV_CHAIN = 11, UP_CHAIN = 12, TAIL = 13, RESUME = 16,
        CHAIN = 32, CHAPTER = 33, PROGRAM = 34, CELL = 35, EXIT = 36, TITLE = 37, SET_TITLE = 38, SET_CHAPTER = 39, FIRST = 40, DISC_MENU = 41, SET_MENU = 42, DISC_CHAIN = 43;
    static final class Go {
        final int what, a, b, c; /** Keep the place in the film; back = cell to return to. */ boolean call; int back;
        Go(int what, int a, int b, int c) { this.what = what; this.a = a; this.b = b; this.c = c; }
        @Override public String toString() { return what + "(" + a + "," + b + "," + c + (call ? ",call)" : ")"); }
    }

    /** General registers. */ final int[] g = new int[16];
    /** The player's registers: 1 sound, 2 subtitle, 3 angle, 4 to 7 place, 8 button, 9 and 10 timer, 20 region. */ final int[] s = new int[24];
    /** General registers that count seconds. */ private final boolean[] counts = new boolean[16];
    private final Random random = new Random();

    void second() { for (int i = 0; i < 16; i++) if (counts[i]) g[i] = g[i] + 1 & 0xffff; }

    /** Runs commands until one of them leads somewhere; null when none does. */
    Go run(long[] list) {
        for (int at = 0, guard = 0; at < list.length && guard < 100000; guard++) {
            line = -1;
            Go go = step(list[at]);
            if (go != null) return go;
            at = line >= 0 ? line : at + 1;
        }
        return null;
    }
    /** Next command: a line, or -1 for the one that follows. */ private int line;

    private static int bits(long c, int high, int n) { return (int) (c >>> high - n + 1 & (1L << n) - 1); }
    private int reg(int r) { return (r & 0x80) != 0 ? (r & 31) < 24 ? s[r & 31] : 0 : g[r & 15]; }
    /** A 16 bit number, or the register named in its low byte. */
    private int value(long c, boolean number, int high) { return number ? bits(c, high, 16) : reg(bits(c, high - 8, 8)); }
    private static boolean compare(int op, int a, int b) {
        switch (op) { case 1: return (a & b) != 0; case 2: return a == b; case 3: return a != b; case 4: return a >= b; case 5: return a > b; case 6: return a <= b; case 7: return a < b; default: return true; }
    }
    private void set(int op, int r, int other, int v) {
        int x = g[r];
        switch (op) {
            case 1: x = v; break; case 2: g[other] = x; x = v; break;
            case 3: x = Math.min(0xffff, x + v); break; case 4: x = Math.max(0, x - v); break; case 5: x = (int) Math.min(0xffffL, (long) x * v); break;
            case 6: x = v == 0 ? 0xffff : x / v; break; case 7: x = v == 0 ? 0xffff : x % v; break; case 8: x = v <= 0 ? 0 : 1 + random.nextInt(v); break;
            case 9: x &= v; break; case 10: x |= v; break; case 11: x ^= v; break; default: return;
        }
        g[r] = x & 0xffff;
    }
    /** Commands of kinds 0, 1 compare one way, 1 (jumps) and 2 another. */
    private boolean plainTest(long c) { return compare(bits(c, 54, 3), reg(bits(c, 39, 8)), value(c, bits(c, 55, 1) != 0, 31)); }
    private boolean registerTest(long c) { return compare(bits(c, 54, 3), reg(bits(c, 15, 8)), reg(bits(c, 7, 8))); }

    private Go near(long c) { int button = bits(c, 15, 6), op = bits(c, 4, 5); if (button != 0) s[8] = button << 10; return op == 0 || op == 4 || op == 8 || op > 16 || op == 14 || op == 15 ? null : new Go(op, 0, 0, 0); }
    private Go link(long c) {
        int button = bits(c, 15, 6);
        switch (bits(c, 51, 4)) {
            case 1: return near(c);
            case 4: return new Go(CHAIN, bits(c, 14, 15), 0, 0);
            case 5: if (button != 0) s[8] = button << 10; return new Go(CHAPTER, bits(c, 9, 10), 0, 0);
            case 6: if (button != 0) s[8] = button << 10; return new Go(PROGRAM, bits(c, 6, 7), 0, 0);
            case 7: if (button != 0) s[8] = button << 10; return new Go(CELL, bits(c, 7, 8), 0, 0);
            default: return null;
        }
    }
    private Go jump(long c) {
        int op = bits(c, 51, 4);
        switch (op) {
            case 1: return new Go(EXIT, 0, 0, 0);
            case 2: return new Go(TITLE, bits(c, 22, 7), 0, 0);
            case 3: return new Go(SET_TITLE, bits(c, 22, 7), 0, 0);
            case 5: return new Go(SET_CHAPTER, bits(c, 22, 7), bits(c, 41, 10), 0);
            case 6: case 8: {
                int kind = bits(c, 23, 2); Go go;
                if (kind == 0) go = new Go(FIRST, 0, 0, 0);
                else if (kind == 1) go = new Go(DISC_MENU, bits(c, 19, 4), 0, 0);
                else if (kind == 2) go = new Go(SET_MENU, bits(c, 19, 4), op == 6 ? bits(c, 31, 8) : 0, op == 6 ? bits(c, 39, 8) : 0);
                else go = new Go(DISC_CHAIN, bits(c, 46, 15), 0, 0);
                if (op == 8) { go.call = true; go.back = bits(c, 31, 8); }
                return go;
            }
            default: return null;
        }
    }
    private void system(long c) {
        boolean number = bits(c, 60, 1) != 0;
        switch (bits(c, 59, 4)) {
            case 1: for (int i = 1; i <= 3; i++) if (bits(c, 47 - i * 8, 1) != 0) s[i] = number ? bits(c, 46 - i * 8, 7) : g[bits(c, 43 - i * 8, 4)]; break;
            case 2: s[9] = value(c, number, 47); s[10] = bits(c, 30, 15); break;
            case 3: { int r = bits(c, 19, 4); g[r] = value(c, number, 47); counts[r] = bits(c, 23, 1) != 0; break; }
            case 6: s[8] = value(c, number, 31); break;
        }
    }

    private Go step(long c) {
        boolean number = bits(c, 60, 1) != 0; int op = bits(c, 59, 4);
        switch (bits(c, 63, 3)) {
            case 0: {
                if (!plainTest(c)) return null;
                int k = bits(c, 51, 4);
                if (k == 1) line = Math.max(0, bits(c, 7, 8) - 1); else if (k == 2) line = Integer.MAX_VALUE; else if (k == 3) { s[13] = bits(c, 11, 4); line = Math.max(0, bits(c, 7, 8) - 1); }
                return null;
            }
            case 1: return number ? registerTest(c) ? jump(c) : null : plainTest(c) ? link(c) : null;
            case 2: { if (!registerTest(c)) return null; system(c); return link(c); }
            case 3: {
                if (!compare(bits(c, 54, 3), reg(bits(c, 47, 8)), value(c, bits(c, 55, 1) != 0, 15))) return null;
                set(op, bits(c, 35, 4), bits(c, 19, 4), value(c, number, 31));
                return link(c);
            }
            case 4: {
                int r = bits(c, 51, 4);
                set(op, r, bits(c, 35, 4), value(c, number, 47));
                return compare(bits(c, 54, 3), g[r], value(c, bits(c, 55, 1) != 0, 31)) ? near(c) : null;
            }
            case 5: case 6: {
                boolean yes = number ? compare(bits(c, 54, 3), reg(bits(c, 31, 8)), reg(bits(c, 23, 8))) : compare(bits(c, 54, 3), reg(bits(c, 39, 8)), value(c, bits(c, 55, 1) != 0, 31));
                if (yes) set(op, bits(c, 51, 4), bits(c, 35, 4), value(c, number, 47));
                return yes || bits(c, 63, 3) == 6 ? near(c) : null;
            }
            default: return null;
        }
    }
}
