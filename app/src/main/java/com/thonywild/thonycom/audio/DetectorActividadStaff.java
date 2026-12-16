package com.thonywild.thonycom.audio;

/** Si el staff (líder, correcaminos o barredor) habló hace poco, el canal general suena más bajo. */
public class DetectorActividadStaff {

    private static final long VENTANA_MS = 800;

    private volatile long ultimaActividadMs;

    public void marcarActividad() {
        ultimaActividadMs = System.currentTimeMillis();
    }

    public boolean activo() {
        return System.currentTimeMillis() - ultimaActividadMs < VENTANA_MS;
    }
}
