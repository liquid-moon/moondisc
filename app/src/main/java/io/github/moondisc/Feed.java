// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.util.*;
/** The sound packets of the clip being played, taken along while the picture is read ahead. Sound then needs no second pass over the file, which on a network drive would double the load. Holds every track, so changing tracks is immediate. */
final class Feed {
    /** Some packets in a row. us = place in the clip, by the picture, when they were read. */
    static final class Group { long no, us; byte[] b = new byte[192 * 170]; int count; }
    interface Place { /** Milliseconds shown so far, negative = nothing yet. */ long ms(); }
    private final Place place; private final ArrayDeque<Group> groups = new ArrayDeque<Group>(); private Group now; private long next; private boolean end, closed; private long bytes;
    Feed(Place p) { place = p; }
    /** From the reading thread. */
    void add(byte[] b, int o, long us) { Group g = now; if (g == null) { g = now = new Group(); g.no = next; g.us = us; } System.arraycopy(b, o, g.b, g.count * 192, 192); g.count++; next++; if (g.count == 170 || us > g.us + 80000) seal(); }
    private void seal() { Group g = now; now = null; if (g == null) return; if (g.count < 150) g.b = Arrays.copyOf(g.b, g.count * 192); long ms = place.ms(); synchronized (this) { groups.add(g); bytes += g.b.length; while (ms >= 0 && groups.size() > 2 && groups.peek().us < (ms - 2500) * 1000) bytes -= groups.poll().b.length; notifyAll(); } }
    void end() { seal(); synchronized (this) { end = true; notifyAll(); } }
    synchronized void close() { closed = true; groups.clear(); notifyAll(); }
    synchronized long size() { return bytes; }
    /** The group holding a packet, or the first one after it that is still here. Waits for it to be read; null at the end. */
    synchronized Group at(long no) { while (true) { if (closed) return null; for (Group g : groups) if (g.no + g.count > no) return g; if (end) return null; try { wait(); } catch (InterruptedException e) { return null; } } }
    /** A packet from which the sound of a moment can be collected. Sound is stored after the picture it belongs to. */
    synchronized long before(long us) { long no = 0; boolean any = false; for (Group g : groups) if (!any || g.us <= us) { no = g.no; any = true; } else break; return no; }
}
