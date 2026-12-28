/*
 * This file is part of libbluray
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

package org.videolan.media.content.audio;

import java.io.IOException;

import javax.media.Control;
import javax.media.ControllerErrorEvent;
import javax.media.IncompatibleSourceException;
import javax.media.Time;
import javax.media.protocol.DataSource;

import org.videolan.media.content.control.MediaTimePositionControlImpl;
import org.videolan.media.content.control.OverallGainControlImpl;
import org.videolan.media.content.control.PanningControlImpl;

import org.videolan.media.content.BDHandler;

public class Handler extends BDHandler {
    public Handler() {
        controls = new Control[3];
        controls[0] = new MediaTimePositionControlImpl(this);
        controls[1] = new OverallGainControlImpl(this);
        controls[2] = new PanningControlImpl(this);
    }

    public void setSource(DataSource source) throws IOException, IncompatibleSourceException {
        this.source = new org.videolan.media.protocol.dripfeed.DataSource(source.getLocator());
        if (source.getLocator() == null)
            throw new IncompatibleSourceException();
        location = source.getLocator().toExternalForm();
        /*
          can be ex. file:/mnt/bluray/BDMV/JAR/00000/Sub_switch.pcm

        try {
            locator = new BDLocator(source.getLocator().toExternalForm());
        } catch (org.davic.net.InvalidLocatorException e) {
            throw new IncompatibleSourceException();
        }
        */
    }

    public Time getDuration() {
        org.videolan.Logger.unimplemented("Handler", "getDuration");
        long duration = 1; // pi.getDuration() ;
        return new Time(duration * TO_SECONDS);
    }

    protected ControllerErrorEvent doPrefetch() {
        return super.doPrefetch();
    }

    /** Plays the file; the end is reported once its length has passed. */
    protected ControllerErrorEvent doStart(Time at) {
        ControllerErrorEvent err = super.doStart(at);
        if (err != null) return err;
        final int ms = org.videolan.Libbluray.host.playSound(file());
        final int id = ++serial;
        new java.util.Timer("sound-end", true).schedule(new EndTask(id), Math.max(1, ms));
        return null;
    }

    protected ControllerErrorEvent doStop(boolean eof) {
        serial++;
        if (!eof) org.videolan.Libbluray.host.stopSound();
        return super.doStop(eof);
    }

    private java.io.File file() {
        String s = location;
        if (s.startsWith("file:")) s = s.substring(5);
        while (s.startsWith("//")) s = s.substring(1);
        java.io.File f = new java.io.File(s);
        try { if (!f.isFile()) f = new java.io.File(java.net.URLDecoder.decode(s, "UTF-8")); } catch (Exception e) { }
        return f;
    }

    private class EndTask extends java.util.TimerTask {
        EndTask(int id) { this.id = id; }
        public void run() {
            if (id == serial) statusEvent(org.videolan.Libbluray.BDJ_EVENT_END_OF_PLAYLIST, 0);
            cancel();
        }
        private final int id;
    }

    private String location;
    private volatile int serial;
    private org.videolan.media.protocol.dripfeed.DataSource source = null;
}
