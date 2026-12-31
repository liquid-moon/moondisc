/*
 * This file is part of libbluray
 * Copyright (C) 2010  William Hahne
 * Copyright (C) 2013  Petri Hintukainen <phintuka@users.sourceforge.net>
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

package org.havi.ui;

import java.io.IOException;
import java.net.URL;

import javax.media.ControllerEvent;
import javax.media.ControllerListener;
import javax.media.EndOfMediaEvent;
import javax.media.Manager;
import javax.media.NoPlayerException;
import javax.media.Player;
import javax.media.Time;

import org.videolan.Logger;

public class HSound {
    boolean isLooping = false;
    Player player = null;
    ControllerListenerImpl listener;

    public HSound() {
        listener = new ControllerListenerImpl();
    }

    /** Number of a sound in the disc's sound file, or -1. Discs name those "bd://SOUND:" and a number in hexadecimal. */
    private int effect = -1;
    public void load(String location) throws IOException, SecurityException {
        if (location != null && location.startsWith("bd://SOUND:")) {
            dispose();
            try { effect = Integer.parseInt(location.substring(11).trim(), 16); } catch (NumberFormatException e) { throw new IOException(location); }
            return;
        }
        load(new URL("file:" + location));
    }

    public void load(URL contents) throws IOException, SecurityException {
        if (contents != null && contents.toString().startsWith("bd://SOUND:")) { load(contents.toString()); return; }
        dispose();
        try {
            player = Manager.createPlayer(contents);
        } catch (NoPlayerException e) {
            IOException ioe = new IOException();
            ioe.initCause(e);
            throw ioe;
        }
    }

    public void set(byte data[]) {
        logger.unimplemented("set");
    }

    public void play() {
        if (effect >= 0) { org.videolan.Libbluray.soundEffect(effect); return; }
        if (player != null) {
            isLooping = false;
            player.addControllerListener(listener);
            player.start();
        }
    }

    public void stop() {
        if (player != null) {
            player.removeControllerListener(listener);
            player.stop();
        }
    }

    public void loop() {
        if (effect >= 0) { org.videolan.Libbluray.soundEffect(effect); return; }
        if (player != null) {
            isLooping = true;
            player.removeControllerListener(listener);
            player.start();
        }
    }

    public void dispose() {
        effect = -1;
        if (player != null) {
            player.removeControllerListener(listener);
            player.stop();
            player.close();
            player = null;
        }
    }


    private class ControllerListenerImpl implements ControllerListener {
        private ControllerListenerImpl() {
        }

        public void controllerUpdate(ControllerEvent event) {
            if (event instanceof EndOfMediaEvent) {
                if (isLooping) {
                    player.setMediaTime(new Time(0L));
                    player.start();
                } else {
                    stop();
                }
            }
        }
    }

    private static final Logger logger = Logger.getLogger(HSound.class.getName());
}
