// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.rmi.registry;
import bdjrt.rmi.*;
/** Stands in for java.rmi.registry.Registry, which Android lacks. Discs implement it themselves on top of IxcRegistry. */
public interface Registry extends Remote {
    int REGISTRY_PORT = 1099;
    Remote lookup(String name) throws RemoteException, NotBoundException, AccessException;
    void bind(String name, Remote obj) throws RemoteException, AlreadyBoundException, AccessException;
    void unbind(String name) throws RemoteException, NotBoundException, AccessException;
    void rebind(String name, Remote obj) throws RemoteException, AccessException;
    String[] list() throws RemoteException, AccessException;
}
