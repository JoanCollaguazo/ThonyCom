package com.thonywild.thonycom.network;

import org.junit.Test;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import static org.junit.Assert.*;

public class DireccionRedTest {
    private DireccionRed direccion(String nombre, String ip, int prefijo) throws Exception {
        return new DireccionRed(nombre, (Inet4Address) InetAddress.getByName(ip), prefijo);
    }

    @Test public void calculaBroadcastConPrefijoReal() throws Exception {
        assertEquals("192.168.31.255", direccion("ap0", "192.168.17.1", 20).broadcast().getHostAddress());
        assertEquals("10.42.255.255", direccion("ap0", "10.42.1.1", 16).broadcast().getHostAddress());
        assertEquals("192.168.1.7", direccion("ap0", "192.168.1.5", 30).broadcast().getHostAddress());
    }

    @Test public void ignoraWifiPrevioYRedesNuevasAjenas() throws Exception {
        DireccionRed wifi = direccion("wlan0", "192.168.1.30", 24);
        DireccionRed hotspot = direccion("ap0", "192.168.150.1", 24);
        DireccionRed otra = direccion("eth0", "10.1.1.2", 24);
        assertEquals(hotspot, DireccionRed.seleccionarHotspot(List.of(wifi),
                List.of(otra, wifi, hotspot), Set.of("wlan0", "eth0")));
    }

    @Test public void esperaSiElHotspotAunNoTieneDireccion() throws Exception {
        DireccionRed wifi = direccion("wlan0", "192.168.1.30", 24);
        assertNull(DireccionRed.seleccionarHotspot(List.of(wifi), List.of(wifi), Set.of("wlan0")));
    }

    @Test(expected = IOException.class)
    public void rechazaDosInterfacesNuevasEnVezDeElegirLaPrimera() throws Exception {
        DireccionRed ap = direccion("ap0", "192.168.150.1", 24);
        DireccionRed usb = direccion("usb0", "192.168.42.1", 24);
        DireccionRed.seleccionarHotspot(Collections.emptyList(), List.of(ap, usb), Collections.emptySet());
    }

    @Test public void detectaDireccionNuevaEnInterfazExistente() throws Exception {
        DireccionRed anterior = direccion("wlan0", "192.168.1.30", 24);
        DireccionRed ap = direccion("wlan0", "192.168.150.1", 24);
        assertEquals(ap, DireccionRed.seleccionarHotspot(List.of(anterior), List.of(ap), Collections.emptySet()));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rechazaRedSinBroadcast() throws Exception {
        direccion("ap0", "192.168.1.1", 32);
    }
}
