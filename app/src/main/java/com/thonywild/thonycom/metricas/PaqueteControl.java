package com.thonywild.thonycom.metricas;

import java.nio.ByteBuffer;

/** Los tres mensajes de control que miden la rodada: ping, pong (su respuesta) y ubicación. */
public class PaqueteControl {

    public enum Subtipo { PING, PONG, UBICACION }

    public static byte[] ping(long marcaTiempoEnvio) {
        ByteBuffer buffer = ByteBuffer.allocate(9);
        buffer.put((byte) Subtipo.PING.ordinal());
        buffer.putLong(marcaTiempoEnvio);
        return buffer.array();
    }

    /** idEmisorOriginal es quien mandó el ping: así nadie más confunde esta respuesta con la suya. */
    public static byte[] pong(int idEmisorOriginal, long marcaTiempoOriginal) {
        ByteBuffer buffer = ByteBuffer.allocate(13);
        buffer.put((byte) Subtipo.PONG.ordinal());
        buffer.putInt(idEmisorOriginal);
        buffer.putLong(marcaTiempoOriginal);
        return buffer.array();
    }

    public static byte[] ubicacion(double latitud, double longitud) {
        ByteBuffer buffer = ByteBuffer.allocate(17);
        buffer.put((byte) Subtipo.UBICACION.ordinal());
        buffer.putDouble(latitud);
        buffer.putDouble(longitud);
        return buffer.array();
    }

    /** Null si el payload no alcanza para traer siquiera el subtipo, o no es uno conocido. */
    public static Subtipo subtipoDe(byte[] payload) {
        if (payload == null || payload.length == 0) {
            return null;
        }
        int indice = payload[0];
        Subtipo[] valores = Subtipo.values();
        return indice >= 0 && indice < valores.length ? valores[indice] : null;
    }

    public static long marcaTiempoDePing(byte[] payload) {
        return ByteBuffer.wrap(payload, 1, 8).getLong();
    }

    public static int idEmisorOriginalDePong(byte[] payload) {
        return ByteBuffer.wrap(payload, 1, 4).getInt();
    }

    public static long marcaTiempoDePong(byte[] payload) {
        return ByteBuffer.wrap(payload, 5, 8).getLong();
    }

    public static double latitudDeUbicacion(byte[] payload) {
        return ByteBuffer.wrap(payload, 1, 8).getDouble();
    }

    public static double longitudDeUbicacion(byte[] payload) {
        return ByteBuffer.wrap(payload, 9, 8).getDouble();
    }

    private PaqueteControl() {
    }
}
