// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.rmi; public class RemoteException extends java.io.IOException { public Throwable detail; public RemoteException() { } public RemoteException(String s) { super(s); } public RemoteException(String s, Throwable t) { super(s); detail = t; } }
