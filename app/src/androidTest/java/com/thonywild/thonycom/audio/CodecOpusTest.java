package com.thonywild.thonycom.audio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

/** Corre en el dispositivo/emulador porque necesita cargar libaudio_nativo.so real. */
@RunWith(AndroidJUnit4.class)
public class CodecOpusTest {

    @Test
    public void codificarYDecodificarUnTonoDevuelveUnaTramaCompleta() {
        short[] tono = new short[CodecOpus.MUESTRAS_POR_TRAMA];
        for (int i = 0; i < tono.length; i++) {
            tono[i] = (short) (10000 * Math.sin(2 * Math.PI * i / 32.0));
        }

        CodecOpus codec = new CodecOpus();
        try {
            byte[] paquete = codec.codificar(tono);
            assertNotNull("el codificador debe producir un paquete Opus", paquete);
            assertTrue("el paquete Opus no debería estar vacío", paquete.length > 0);

            short[] reconstruido = codec.decodificar(paquete);
            assertNotNull("el decodificador debe devolver muestras PCM", reconstruido);
            assertEquals(CodecOpus.MUESTRAS_POR_TRAMA, reconstruido.length);
        } finally {
            codec.liberar();
        }
    }

    @Test
    public void decodificarSinPaqueteAplicaOcultamientoDePerdida() {
        CodecOpus codec = new CodecOpus();
        try {
            short[] reconstruido = codec.decodificar(null);
            assertNotNull("sin paquete, Opus debe rellenar con PLC en vez de fallar", reconstruido);
            assertEquals(CodecOpus.MUESTRAS_POR_TRAMA, reconstruido.length);
        } finally {
            codec.liberar();
        }
    }
}
