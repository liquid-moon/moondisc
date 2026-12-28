// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.net;
import java.io.IOException;
import java.net.InetAddress;
/** What disc programs get in place of java.net.ServerSocket: there is no network. */
public class ServerSocket {
    private static void no() throws IOException { throw new java.net.ConnectException("no network"); }
    public ServerSocket() throws IOException { no(); } public ServerSocket(int p) throws IOException { no(); } public ServerSocket(int p, int b) throws IOException { no(); }
    public void close() throws IOException { }
}
