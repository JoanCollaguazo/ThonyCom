package com.thonywild.thonycom.network;

import org.junit.Test;
import static org.junit.Assert.*;

public class ComprobadorEnlaceTest {
    @Test public void participantesSonUnaCopiaQueExcluyeEnlacesCaducados() {
        ComprobadorEnlace enlace = new ComprobadorEnlace();
        enlace.registrarPing(1, 100);
        enlace.registrarPong(2, 1, 120);
        java.util.Set<Integer> copia = enlace.participantesConfirmados(120);
        assertEquals(java.util.Set.of(2), copia);
        copia.clear();
        assertEquals(java.util.Set.of(2), enlace.participantesConfirmados(121));
        assertTrue(enlace.participantesConfirmados(15120).isEmpty());
    }

    @Test public void recibirUnPongDesconocidoNoConfirmaElEnlace() {
        ComprobadorEnlace enlace = new ComprobadorEnlace();
        assertEquals(-1, enlace.registrarPong(2, 1000, 20));
        assertEquals(0, enlace.companerosConfirmados(20));
    }

    @Test public void mideRttMonotonicoYConfirmaVariosTelefonos() {
        ComprobadorEnlace enlace = new ComprobadorEnlace();
        enlace.registrarPing(5000000, 100);
        assertEquals(40, enlace.registrarPong(2, 5000000, 140));
        assertEquals(80, enlace.registrarPong(3, 5000000, 180));
        assertEquals(2, enlace.companerosConfirmados(180));
    }

    @Test public void duplicadosNoProlonganUnaConfirmacion() {
        ComprobadorEnlace enlace = new ComprobadorEnlace();
        enlace.registrarPing(1000, 100);
        enlace.registrarPong(2, 1000, 200);
        assertEquals(-1, enlace.registrarPong(2, 1000, 14000));
        assertEquals(0, enlace.companerosConfirmados(15200));
    }

    @Test public void respuestasFueraDePlazoNoConfirman() {
        ComprobadorEnlace enlace = new ComprobadorEnlace();
        enlace.registrarPing(1000, 100);
        assertEquals(-1, enlace.registrarPong(2, 1000, 15100));
    }

    @Test public void unaRespuestaViejaNoReemplazaLaMasReciente() {
        ComprobadorEnlace enlace = new ComprobadorEnlace();
        enlace.registrarPing(2000, 100);
        // El reloj de pared puede retroceder: la comparación usa el reloj monotónico local.
        enlace.registrarPing(1000, 5100);
        assertEquals(40, enlace.registrarPong(2, 1000, 5140));
        assertEquals(-1, enlace.registrarPong(2, 2000, 5200));
    }

    @Test public void nuevasRespuestasRecuperanElEstadoTrasUnCorte() {
        ComprobadorEnlace enlace = new ComprobadorEnlace();
        enlace.registrarPing(1, 100);
        enlace.registrarPong(2, 1, 120);
        assertEquals(0, enlace.companerosConfirmados(16000));
        enlace.registrarPing(2, 17000);
        enlace.registrarPong(2, 2, 17040);
        assertEquals(1, enlace.companerosConfirmados(17040));
    }
}
