package com.thonywild.thonycom.network;

/** Lo que entrega el búfer de jitter en cada pulso de reproducción (cada 20 ms). */
public final class TramaEntregada {

    public enum Estado { NADA, PERDIDA, DATOS }

    public final Estado estado;
    public final byte[] datos;

    private TramaEntregada(Estado estado, byte[] datos) {
        this.estado = estado;
        this.datos = datos;
    }

    static final TramaEntregada NADA = new TramaEntregada(Estado.NADA, null);
    static final TramaEntregada PERDIDA = new TramaEntregada(Estado.PERDIDA, null);

    static TramaEntregada deDatos(byte[] datos) {
        return new TramaEntregada(Estado.DATOS, datos);
    }
}
