// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.rmi;
public class AccessException extends RemoteException {
    private static final long serialVersionUID = 6314925228044966088L;
    public AccessException(String s) { super(s); }
    public AccessException(String s, Exception ex) { super(s, ex); }
}
