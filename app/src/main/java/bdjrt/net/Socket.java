// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.net;
import java.io.IOException;
import java.net.InetAddress;
/** What disc programs get in place of java.net.Socket: there is no network. */
public class Socket {
    private static void no() throws IOException { throw new java.net.ConnectException("no network"); }
    public Socket() throws IOException { no(); } public Socket(String h, int p) throws IOException { no(); } public Socket(InetAddress h, int p) throws IOException { no(); } public Socket(String h, int p, InetAddress a, int b) throws IOException { no(); } public Socket(InetAddress h, int p, InetAddress a, int b) throws IOException { no(); }
    public void close() throws IOException { }
}
