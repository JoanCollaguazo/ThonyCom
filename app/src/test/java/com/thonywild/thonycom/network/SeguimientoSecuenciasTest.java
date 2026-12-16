package com.thonywild.thonycom.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SeguimientoSecuenciasTest {

    @Test
    public void cuentaPaquetesQueLleganFueraDeOrdenSinMarcarPerdida() {
        SeguimientoSecuencias seguimiento = new SeguimientoSecuencias();

        assertTrue(seguimiento.registrar(10));
        assertTrue(seguimiento.registrar(12));
        assertEquals(33.333, seguimiento.perdidaPorcentaje(), 0.01);
        assertTrue(seguimiento.registrar(11));

        assertEquals(0.0, seguimiento.perdidaPorcentaje(), 0.001);
    }

    @Test
    public void noCuentaDosVecesUnaRetransmision() {
        SeguimientoSecuencias seguimiento = new SeguimientoSecuencias();
        seguimiento.registrar(20);
        seguimiento.registrar(21);

        assertFalse(seguimiento.registrar(20));
        assertEquals(0.0, seguimiento.perdidaPorcentaje(), 0.001);
    }

    @Test
    public void aceptaNumerosDeSecuenciaAlCruzarElDesbordamiento() {
        SeguimientoSecuencias seguimiento = new SeguimientoSecuencias();
        seguimiento.registrar(Integer.MAX_VALUE);

        assertTrue(seguimiento.registrar(Integer.MIN_VALUE));
        assertEquals(0.0, seguimiento.perdidaPorcentaje(), 0.001);
    }

    @Test
    public void corrigePerdidaCuandoUnaSecuenciaAtrasadaLlegaDentroDeLaVentana() {
        SeguimientoSecuencias seguimiento = new SeguimientoSecuencias();
        seguimiento.registrar(30);
        seguimiento.registrar(32);
        assertEquals(33.333, seguimiento.perdidaPorcentaje(), 0.01);

        assertTrue(seguimiento.registrar(31));
        assertEquals(0.0, seguimiento.perdidaPorcentaje(), 0.001);
    }
}
