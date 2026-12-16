package com.thonywild.thonycom.alertas;

import java.nio.ByteBuffer;

/**
 * El ACK de una alerta: viaja como paquete CONTROL, con su propio subtipo (10) para no
 * confundirse con los subtipos 0-2 de ping/pong/ubicación de {@code metricas.PaqueteControl}.
 */
public class ConfirmacionAlerta {

    private static final int SUBTIPO = 10;
    private static final int TAMANO_BYTES = 9;

    public static byte[] serializar(int idEmisorOriginal, int numeroSecuenciaOriginal) {
        ByteBuffer buffer = ByteBuffer.allocate(TAMANO_BYTES);
        buffer.put((byte) SUBTIPO);
        buffer.putInt(idEmisorOriginal);
        buffer.putInt(numeroSecuenciaOriginal);
        return buffer.array();
    }

    public static boolean esConfirmacionAlerta(byte[] payload) {
        return payload != null && payload.length == TAMANO_BYTES && payload[0] == SUBTIPO;
    }

    public static int idEmisorOriginal(byte[] payload) {
        return ByteBuffer.wrap(payload, 1, 4).getInt();
    }

    public static int numeroSecuenciaOriginal(byte[] payload) {
        return ByteBuffer.wrap(payload, 5, 4).getInt();
    }

    private ConfirmacionAlerta() {
    }
}
