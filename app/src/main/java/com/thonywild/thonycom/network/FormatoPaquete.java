package com.thonywild.thonycom.network;

import java.nio.ByteBuffer;

/** Cabecera común de todo lo que viaja por la red de la rodada: 23 bytes + el payload. */
public class FormatoPaquete {

    public enum Tipo { VOZ, ALERTA, CONTROL }

    public enum Canal { GENERAL, STAFF }

    public static final int TAMANO_CABECERA = 23;

    public final int idRodada;
    public final int idEmisor;
    public final int numeroSecuencia;
    public final long marcaTiempoMs;
    public final Tipo tipo;
    public final Canal canal;
    public final int ttl;
    public final byte[] payload;

    public FormatoPaquete(int idRodada, int idEmisor, int numeroSecuencia, long marcaTiempoMs,
                           Tipo tipo, Canal canal, int ttl, byte[] payload) {
        this.idRodada = idRodada;
        this.idEmisor = idEmisor;
        this.numeroSecuencia = numeroSecuencia;
        this.marcaTiempoMs = marcaTiempoMs;
        this.tipo = tipo;
        this.canal = canal;
        this.ttl = ttl;
        this.payload = payload;
    }

    public byte[] aBytes() {
        ByteBuffer buffer = ByteBuffer.allocate(TAMANO_CABECERA + payload.length);
        buffer.putInt(idRodada);
        buffer.putInt(idEmisor);
        buffer.putInt(numeroSecuencia);
        buffer.putLong(marcaTiempoMs);
        buffer.put((byte) tipo.ordinal());
        buffer.put((byte) canal.ordinal());
        buffer.put((byte) ttl);
        buffer.put(payload);
        return buffer.array();
    }

    public static FormatoPaquete desdeBytes(byte[] datos, int longitud) {
        if (longitud < TAMANO_CABECERA) {
            return null;
        }
        ByteBuffer buffer = ByteBuffer.wrap(datos, 0, longitud);
        int idRodada = buffer.getInt();
        int idEmisor = buffer.getInt();
        int numeroSecuencia = buffer.getInt();
        long marcaTiempoMs = buffer.getLong();
        int indiceTipo = buffer.get();
        int indiceCanal = buffer.get();
        int ttl = buffer.get() & 0xFF;
        if (indiceTipo < 0 || indiceTipo >= Tipo.values().length
                || indiceCanal < 0 || indiceCanal >= Canal.values().length) {
            return null;
        }
        byte[] payload = new byte[longitud - TAMANO_CABECERA];
        buffer.get(payload);
        return new FormatoPaquete(idRodada, idEmisor, numeroSecuencia, marcaTiempoMs,
                Tipo.values()[indiceTipo], Canal.values()[indiceCanal], ttl, payload);
    }
}
