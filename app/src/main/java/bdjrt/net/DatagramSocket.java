// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.net;
import java.io.IOException;
import java.net.InetAddress;
/** What disc programs get in place of java.net.DatagramSocket: there is no network. */
public class DatagramSocket {
    private static void no() throws IOException { throw new java.net.ConnectException("no network"); }
    public DatagramSocket() throws IOException { no(); } public DatagramSocket(int p) throws IOException { no(); }
    public void close() throws IOException { }
}
