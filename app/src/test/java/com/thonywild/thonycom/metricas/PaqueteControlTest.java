package com.thonywild.thonycom.metricas;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class PaqueteControlTest {

    @Test
    public void pingConservaLaMarcaDeTiempo() {
        byte[] datos = PaqueteControl.ping(123456789L);
        assertEquals(PaqueteControl.Subtipo.PING, PaqueteControl.subtipoDe(datos));
        assertEquals(123456789L, PaqueteControl.marcaTiempoDePing(datos));
    }

    @Test
    public void pongConservaElIdOriginalYLaMarcaDeTiempo() {
        byte[] datos = PaqueteControl.pong(42, 987654321L);
        assertEquals(PaqueteControl.Subtipo.PONG, PaqueteControl.subtipoDe(datos));
        assertEquals(42, PaqueteControl.idEmisorOriginalDePong(datos));
        assertEquals(987654321L, PaqueteControl.marcaTiempoDePong(datos));
    }

    @Test
    public void ubicacionConservaLatitudYLongitud() {
        byte[] datos = PaqueteControl.ubicacion(-0.180653, -78.467834);
        assertEquals(PaqueteControl.Subtipo.UBICACION, PaqueteControl.subtipoDe(datos));
        assertEquals(-0.180653, PaqueteControl.latitudDeUbicacion(datos), 0.000001);
        assertEquals(-78.467834, PaqueteControl.longitudDeUbicacion(datos), 0.000001);
    }

    @Test
    public void payloadVacioOIncompletoNoTieneSubtipo() {
        assertNull(PaqueteControl.subtipoDe(null));
        assertNull(PaqueteControl.subtipoDe(new byte[0]));
        assertNull(PaqueteControl.subtipoDe(new byte[]{99}));
    }
}
