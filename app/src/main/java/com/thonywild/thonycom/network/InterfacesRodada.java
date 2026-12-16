package com.thonywild.thonycom.network;

import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.ext.SdkExtensions;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Adapta las interfaces del sistema sin asumir nombres como wlan0 ni máscaras /24. */
final class InterfacesRodada {
    static Set<DireccionRed> listar() throws IOException {
        Set<DireccionRed> direcciones = new HashSet<>();
        for (NetworkInterface interfaz : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!interfaz.isUp() || interfaz.isLoopback() || interfaz.isPointToPoint()) continue;
            for (InterfaceAddress direccion : interfaz.getInterfaceAddresses()) {
                if (direccion.getAddress() instanceof Inet4Address && direccion.getBroadcast() != null
                        && direccion.getNetworkPrefixLength() > 0 && direccion.getNetworkPrefixLength() <= 30) {
                    direcciones.add(new DireccionRed(interfaz.getName(),
                            (Inet4Address) direccion.getAddress(), direccion.getNetworkPrefixLength()));
                }
            }
        }
        return direcciones;
    }

    static Set<String> interfacesDeOtrasRedes(ConnectivityManager conectividad) {
        Set<String> nombres = new HashSet<>();
        for (Network red : conectividad.getAllNetworks()) {
            // Android 15+ también publica el hotspot propio como Network local. No es
            // una conexión cliente que deba excluirse: aún se exige que su IP sea nueva.
            if (esHotspotLocal(conectividad.getNetworkCapabilities(red))) continue;
            LinkProperties propiedades = conectividad.getLinkProperties(red);
            if (propiedades != null) nombres.add(propiedades.getInterfaceName());
        }
        return nombres;
    }

    static boolean esHotspotLocal(NetworkCapabilities capacidades) {
        boolean admiteRedLocal = Build.VERSION.SDK_INT >= 35
                || (Build.VERSION.SDK_INT >= 34 && SdkExtensions.getExtensionVersion(34) >= 12);
        return admiteRedLocal && capacidades != null
                && capacidades.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                && capacidades.hasCapability(NetworkCapabilities.NET_CAPABILITY_LOCAL_NETWORK);
    }

    static DireccionRed deEnlace(LinkProperties propiedades) throws IOException {
        if (propiedades.getInterfaceName() == null) return null;
        DireccionRed encontrada = null;
        for (LinkAddress direccion : propiedades.getLinkAddresses()) {
            if (!(direccion.getAddress() instanceof Inet4Address)) continue;
            if (direccion.getPrefixLength() < 1 || direccion.getPrefixLength() > 30) continue;
            DireccionRed actual = new DireccionRed(propiedades.getInterfaceName(),
                    (Inet4Address) direccion.getAddress(), direccion.getPrefixLength());
            if (encontrada != null && !encontrada.equals(actual)) {
                throw new IOException("La red Wi-Fi tiene varias direcciones IPv4");
            }
            encontrada = actual;
        }
        return encontrada;
    }

    private InterfacesRodada() {}
}
