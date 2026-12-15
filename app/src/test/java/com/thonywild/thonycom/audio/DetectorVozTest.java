package com.thonywild.thonycom.audio;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DetectorVozTest {

    @Test
    public void silencioNoSeMarcaComoVoz() {
        short[] silencio = new short[320];
        assertFalse(new DetectorVoz().hayVoz(silencio));
    }

    @Test
    public void tonoFuerteSeMarcaComoVoz() {
        short[] tono = new short[320];
        for (int i = 0; i < tono.length; i++) {
            tono[i] = (short) (Short.MAX_VALUE * Math.sin(2 * Math.PI * i / 32.0));
        }
        assertTrue(new DetectorVoz().hayVoz(tono));
    }

    @Test
    public void ruidoDeBajoNivelNoSeMarcaComoVoz() {
        short[] ruido = new short[320];
        for (int i = 0; i < ruido.length; i++) {
            ruido[i] = (short) (i % 7 - 3); // ruido mínimo, muy por debajo del umbral
        }
        assertFalse(new DetectorVoz().hayVoz(ruido));
    }
}
