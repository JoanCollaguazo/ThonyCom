package com.thonywild.thonycom.alertas;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ConfirmacionAlertaTest {

    @Test
    public void conservaElEmisorYLaSecuenciaOriginales() {
        byte[] datos = ConfirmacionAlerta.serializar(77, 12345);
        assertTrue(ConfirmacionAlerta.esConfirmacionAlerta(datos));
        assertEquals(77, ConfirmacionAlerta.idEmisorOriginal(datos));
        assertEquals(12345, ConfirmacionAlerta.numeroSecuenciaOriginal(datos));
    }

    @Test
    public void noConfundeUnPingDeMetricasConUnaConfirmacion() {
        byte[] ping = {0, 0, 0, 0, 0, 0, 0, 0, 0};
        assertFalse(ConfirmacionAlerta.esConfirmacionAlerta(ping));
    }

    @Test
    public void payloadNuloOCortoNoEsConfirmacion() {
        assertFalse(ConfirmacionAlerta.esConfirmacionAlerta(null));
        assertFalse(ConfirmacionAlerta.esConfirmacionAlerta(new byte[]{10, 1, 2}));
    }
}
