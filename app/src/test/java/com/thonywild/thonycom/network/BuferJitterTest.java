package com.thonywild.thonycom.network;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class BuferJitterTest {

    @Test
    public void noEntregaNadaHastaLlenarElMargenInicial() {
        BuferJitter buffer = new BuferJitter();
        buffer.agregar(0, new byte[]{0});
        buffer.agregar(1, new byte[]{1});
        assertEquals(TramaEntregada.Estado.NADA, buffer.siguiente().estado);
    }

    @Test
    public void entregaEnOrdenAunqueLleguenDesordenadas() {
        BuferJitter buffer = new BuferJitter();
        buffer.agregar(2, new byte[]{2});
        buffer.agregar(0, new byte[]{0});
        buffer.agregar(1, new byte[]{1});

        assertArrayEquals(new byte[]{0}, buffer.siguiente().datos);
        assertArrayEquals(new byte[]{1}, buffer.siguiente().datos);
        assertArrayEquals(new byte[]{2}, buffer.siguiente().datos);
    }

    @Test
    public void descartaUnaTramaQueLlegaTardeComoDuplicada() {
        BuferJitter buffer = new BuferJitter();
        buffer.agregar(0, new byte[]{0});
        buffer.agregar(1, new byte[]{1});
        buffer.agregar(2, new byte[]{2});
        buffer.siguiente(); // entrega la 0 y fija la próxima esperada en 1

        buffer.agregar(0, new byte[]{99}); // duplicado tardío, debe ignorarse
        assertArrayEquals(new byte[]{1}, buffer.siguiente().datos);
    }

    @Test
    public void marcaComoPerdidaUnaTramaQueNuncaLlegaYSigueConLaSiguiente() {
        BuferJitter buffer = new BuferJitter();
        buffer.agregar(0, new byte[]{0});
        buffer.agregar(2, new byte[]{2});
        buffer.agregar(3, new byte[]{3});
        // La trama 1 nunca llega.

        assertArrayEquals(new byte[]{0}, buffer.siguiente().datos);
        assertEquals(TramaEntregada.Estado.PERDIDA, buffer.siguiente().estado);
        assertArrayEquals(new byte[]{2}, buffer.siguiente().datos);
        assertArrayEquals(new byte[]{3}, buffer.siguiente().datos);
    }

    @Test
    public void noEntregaNadaSiNoHayMasTramasEsperando() {
        BuferJitter buffer = new BuferJitter();
        buffer.agregar(0, new byte[]{0});
        buffer.agregar(1, new byte[]{1});
        buffer.agregar(2, new byte[]{2});
        buffer.siguiente();
        buffer.siguiente();
        buffer.siguiente();

        // El emisor se quedó callado (VAD): no hay nada más que soltar, no debe inventarse una pérdida.
        assertEquals(TramaEntregada.Estado.NADA, buffer.siguiente().estado);
    }

    @Test
    public void losPaquetesDeControlNoSeInterpretanComoVozPerdida() {
        BuferJitter buffer = new BuferJitter();
        buffer.agregar(10, new byte[]{10});
        buffer.registrarNoVoz(11);
        buffer.agregar(12, new byte[]{12});
        buffer.agregar(13, new byte[]{13});

        assertArrayEquals(new byte[]{10}, buffer.siguiente().datos);
        assertArrayEquals(new byte[]{12}, buffer.siguiente().datos);
        assertArrayEquals(new byte[]{13}, buffer.siguiente().datos);
    }
}
