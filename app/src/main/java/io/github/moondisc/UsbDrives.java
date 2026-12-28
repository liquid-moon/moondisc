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

    /** The drive to offer, or null. Whether a storage device reads discs is only certain after asking it, so memory sticks are told apart by name and by Android having mounted something. */
    static UsbDevice find(UsbManager m, boolean mounted) {
        if (m == null) return null; UsbDevice maybe = null;
        for (UsbDevice d : m.getDeviceList().values()) {
            UsbInterface f = storage(d); if (f == null) continue;
            String n = name(d).toUpperCase(Locale.ROOT); int kind = f.getInterfaceSubclass();
            if (kind == 2 || kind == 5 || n.matches(".*(DVD|BLU-?RAY|OPTICAL|CD-?ROM|WRITER|\\bBD|\\bODD|MULTI RECORDER).*")) return d;
            if (!mounted) maybe = d;
        }
        return maybe;
    }
    static String name(UsbDevice d) { String a = d.getManufacturerName(), b = d.getProductName(); return ((a == null ? "" : a.trim() + " ") + (b == null ? "" : b.trim())).trim(); }

    static Optical open(UsbManager m, UsbDevice d) throws IOException {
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
