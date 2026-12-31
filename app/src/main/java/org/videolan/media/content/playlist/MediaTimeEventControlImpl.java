/*
 * This file is part of libbluray
 * Copyright (C) 2010  William Hahne
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library. If not, see
 * <http://www.gnu.org/licenses/>.
 */

package org.videolan.media.content.playlist;

import bdjrt.awt.Component;

import org.davic.media.MediaTimeEventControl;
import org.davic.media.MediaTimeEventListener;

public class MediaTimeEventControlImpl implements MediaTimeEventControl {

    public Component getControlComponent() {
        return null;
    }

    private final javax.media.Player player; private final java.util.ArrayList waiting = new java.util.ArrayList(); private Thread watch;
    public MediaTimeEventControlImpl(javax.media.Player p) { player = p; }
    /** Tells the listener once when the film passes the given time (in nanoseconds). */
    public void notifyWhen(MediaTimeEventListener listener, long mediaTime, int id) {
        if (listener == null || player == null) return;
        synchronized (waiting) {
            waiting.add(new Object[]{listener, new Long(mediaTime), new Integer(id)});
            if (watch != null) return;
            watch = new Thread("media time events") { public void run() { watch(); } }; watch.setDaemon(true); watch.start();
        }
    }
    public void notifyWhen(MediaTimeEventListener listener, long mediaTime) { notifyWhen(listener, mediaTime, 0); }
    private void watch() {
        long before = now();
        for (int idle = 0; ; ) {
            try { Thread.sleep(50); } catch (InterruptedException e) { }
            long t = now(); java.util.ArrayList due = new java.util.ArrayList();
            synchronized (waiting) {
                // gone, or standing still for ten minutes: give up, so that no thread outlives its disc
                idle = t == before ? idle + 1 : 0; if (t < 0 || idle > 12000) waiting.clear();
                for (int i = waiting.size() - 1; i >= 0; i--) { Object[] w = (Object[]) waiting.get(i); long at = ((Long) w[1]).longValue(); if (before < at && t >= at && t - before < 2000000000L) { due.add(w); waiting.remove(i); } }
                if (waiting.isEmpty()) watch = null;
            }
            for (int i = 0; i < due.size(); i++) { Object[] w = (Object[]) due.get(i); try { ((MediaTimeEventListener) w[0]).receiveMediaTimeEvent(new org.davic.media.MediaTimeEvent(player, ((Long) w[1]).longValue(), ((Integer) w[2]).intValue())); } catch (Throwable e) { org.videolan.Logger.getLogger("MediaTimeEventControlImpl").error("listener failed: " + e); } }
            synchronized (waiting) { if (watch == null) return; }
            before = t;
        }
    }
    private long now() { try { return player.getState() == javax.media.Controller.Unrealized ? -1 : player.getMediaNanoseconds(); } catch (Throwable e) { return -1; } }

}
