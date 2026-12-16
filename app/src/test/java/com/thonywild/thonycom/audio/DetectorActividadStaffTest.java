package com.thonywild.thonycom.audio;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DetectorActividadStaffTest {

    @Test
    public void inactivoAntesDeCualquierActividad() {
        assertFalse(new DetectorActividadStaff().activo());
    }

    @Test
    public void activoJustoDespuesDeMarcarActividad() {
        DetectorActividadStaff detector = new DetectorActividadStaff();
        detector.marcarActividad();
        assertTrue(detector.activo());
    }

    @Test
    public void yaNoEstaActivoPasadaLaVentana() throws InterruptedException {
        DetectorActividadStaff detector = new DetectorActividadStaff();
        detector.marcarActividad();
        Thread.sleep(850);
        assertFalse(detector.activo());
    }
}
