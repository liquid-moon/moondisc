// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.net;
import java.security.*; import java.util.Locale;
/** Stand-in for java.net.SocketPermission, which looks up hosts when compared. Discs only name it; there is no network. */
public final class SocketPermission extends Permission {
    private final String actions;
    public SocketPermission(String host, String action) { super(host); actions = action == null ? "" : action.toLowerCase(Locale.ENGLISH); }
    public boolean implies(Permission p) { return equals(p); }
    public boolean equals(Object o) { return o instanceof SocketPermission && ((SocketPermission) o).getName().equals(getName()) && ((SocketPermission) o).actions.equals(actions); }
    public int hashCode() { return getName().hashCode(); }
    public String getActions() { return actions; }
}
