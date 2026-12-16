package com.thonywild.thonycom.network;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Collection;
import java.util.Objects;
import java.util.Set;

/** Una dirección IPv4 de una interfaz concreta, con su prefijo real. */
public final class DireccionRed {
    public final String interfaz;
    public final Inet4Address local;
    public final int prefijo;

    public DireccionRed(String interfaz, Inet4Address local, int prefijo) {
        if (interfaz == null || interfaz.isEmpty() || local.isAnyLocalAddress()
                || local.isLoopbackAddress() || local.isMulticastAddress()
                || prefijo < 1 || prefijo > 30) {
            throw new IllegalArgumentException("La interfaz no tiene una subred IPv4 con broadcast");
        }
        this.interfaz = interfaz;
        this.local = local;
        this.prefijo = prefijo;
    }

    public InetAddress broadcast() {
        byte[] bytes = local.getAddress();
        int mascara = -1 << (32 - prefijo);
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) ((bytes[i] & 0xff) | ((~mascara >>> (24 - 8 * i)) & 0xff));
        }
        try {
            return InetAddress.getByAddress(bytes);
        } catch (UnknownHostException imposible) {
            throw new IllegalStateException(imposible);
        }
    }

    /** No adivina entre interfaces: espera si no hay ninguna nueva y rechaza la ambigüedad. */
    static DireccionRed seleccionarHotspot(Collection<DireccionRed> anteriores,
                                           Collection<DireccionRed> actuales,
                                           Set<String> interfacesOtrasRedes) throws IOException {
        DireccionRed candidata = null;
        for (DireccionRed direccion : actuales) {
            if (anteriores.contains(direccion) || interfacesOtrasRedes.contains(direccion.interfaz)) continue;
            if (candidata != null && !candidata.equals(direccion)) {
                throw new IOException("Hay varias interfaces nuevas; no se puede identificar el hotspot");
            }
            candidata = direccion;
        }
        return candidata;
    }

    @Override
    public String toString() {
        return interfaz + " " + local.getHostAddress() + "/" + prefijo;
    }

    @Override
    public boolean equals(Object otra) {
        if (!(otra instanceof DireccionRed)) return false;
        DireccionRed direccion = (DireccionRed) otra;
        return interfaz.equals(direccion.interfaz) && local.equals(direccion.local) && prefijo == direccion.prefijo;
    }

    @Override
    public int hashCode() {
        return Objects.hash(interfaz, local, prefijo);
    }
}
