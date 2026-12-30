// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import android.hardware.usb.*;
import java.io.IOException;
import java.util.*;

/** Finds optical drives among the USB devices and talks to them. */
final class UsbDrives {
    private UsbDrives() { }
    /** The storage part of a device, null when it has none. */
    private static UsbInterface storage(UsbDevice d) { for (int i = 0; i < d.getInterfaceCount(); i++) { UsbInterface f = d.getInterface(i); if (f.getInterfaceClass() == UsbConstants.USB_CLASS_MASS_STORAGE && f.getInterfaceProtocol() == 0x50) return f; } return null; }

    /** What devices said when they were asked, by their place on the bus, which is new each time one is plugged in. */
    private static final Map<String, Boolean> asked = new java.util.concurrent.ConcurrentHashMap<String, Boolean>();
    static void gone(UsbDevice d) { if (d != null) asked.remove(d.getDeviceName()); }
    /** Whether it calls itself a disc drive, or was found to be one. */
    static boolean sure(UsbDevice d) {
        Boolean b = asked.get(d.getDeviceName()); if (b != null) return b; UsbInterface f = storage(d); int kind = f == null ? 0 : f.getInterfaceSubclass();
        return kind == 2 || kind == 5 || name(d).toUpperCase(Locale.ROOT).matches(".*(DVD|BLU-?RAY|OPTICAL|CD-?ROM|\\bBD|\\bODD|MULTI RECORDER).*");
    }
    /** The drive to offer, or null: one that is surely a drive, else a storage device that may be one. Those are left out when Android has mounted something, which it never does with discs. */
    static UsbDevice find(UsbManager m, boolean mounted) {
        if (m == null) return null; UsbDevice maybe = null;
        for (UsbDevice d : m.getDeviceList().values()) {
            if (storage(d) == null || Boolean.FALSE.equals(asked.get(d.getDeviceName()))) continue;
            if (sure(d)) return d;
            if (!mounted) maybe = d;
        }
        return maybe;
    }
    static String name(UsbDevice d) { String a = d.getManufacturerName(), b = d.getProductName(); return ((a == null ? "" : a.trim() + " ") + (b == null ? "" : b.trim())).trim(); }

    static Optical open(UsbManager m, UsbDevice d) throws IOException {
        try { Optical o = ask(m, d); asked.put(d.getDeviceName(), true); return o; } catch (Optical.Other e) { asked.put(d.getDeviceName(), false); throw e; }
    }
    private static Optical ask(UsbManager m, UsbDevice d) throws IOException {
        final UsbInterface f = storage(d); if (f == null) throw new IOException(L.t("usb_broken"));
        UsbEndpoint in = null, out = null;
        for (int i = 0; i < f.getEndpointCount(); i++) { UsbEndpoint e = f.getEndpoint(i); if (e.getType() != UsbConstants.USB_ENDPOINT_XFER_BULK) continue; if (e.getDirection() == UsbConstants.USB_DIR_IN) in = e; else out = e; }
        final UsbDeviceConnection c = m.openDevice(d);
        if (c == null || in == null || out == null || !c.claimInterface(f, true)) { if (c != null) c.close(); throw new IOException(L.t("usb_broken")); }
        final UsbEndpoint from = in, to = out;
        Optical.Pipe p = new Optical.Pipe() {
            public int send(byte[] b, int n, int ms) { return c.bulkTransfer(to, b, n, ms); }
            public int receive(byte[] b, int o, int n, int ms) { return c.bulkTransfer(from, b, o, n, ms); }
            public void clear(boolean in) { c.controlTransfer(0x02, 1, 0, (in ? from : to).getAddress(), null, 0, 2000); }
            public void reset() { c.controlTransfer(0x21, 0xFF, 0, f.getId(), null, 0, 5000); clear(true); clear(false); }
            public void close() { c.releaseInterface(f); c.close(); }
        };
        try { return new Optical(p); } catch (IOException e) { p.close(); throw e; }
    }
}
