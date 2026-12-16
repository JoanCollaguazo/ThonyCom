package com.thonywild.thonycom.network;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RolTest {

    @Test
    public void copilotoUsaElCanalGeneral() {
        assertEquals(FormatoPaquete.Canal.GENERAL, Rol.COPILOTO.canal());
    }

    @Test
    public void soloLosRolesDeStaffUsanElCanalPrioritario() {
        assertEquals(FormatoPaquete.Canal.STAFF, Rol.LIDER.canal());
        assertEquals(FormatoPaquete.Canal.STAFF, Rol.CORRECAMINOS.canal());
        assertEquals(FormatoPaquete.Canal.STAFF, Rol.BARREDOR.canal());
    }
}
