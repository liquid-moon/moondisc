// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.net;
import java.io.IOException;
import java.net.InetAddress;
/** What disc programs get in place of java.net.MulticastSocket: there is no network. */
public class MulticastSocket {
    private static void no() throws IOException { throw new java.net.ConnectException("no network"); }
    public MulticastSocket() throws IOException { no(); } public MulticastSocket(int p) throws IOException { no(); }
    public void close() throws IOException { }
}
