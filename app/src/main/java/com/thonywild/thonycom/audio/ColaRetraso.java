package com.thonywild.thonycom.audio;

import java.util.ArrayDeque;

/** Guarda bloques de audio y los libera solo cuando ya se acumuló el retraso pedido. */
class ColaRetraso {

    private final ArrayDeque<byte[]> bloques = new ArrayDeque<>();
    private final int bytesObjetivo;
    private int bytesAcumulados;

    ColaRetraso(int bytesObjetivo) {
        this.bytesObjetivo = bytesObjetivo;
    }

    byte[] empujarYObtener(byte[] origen, int longitud) {
        byte[] copia = new byte[longitud];
        System.arraycopy(origen, 0, copia, 0, longitud);
        bloques.addLast(copia);
        bytesAcumulados += longitud;

        if (bytesAcumulados < bytesObjetivo) {
            return null;
        }
        byte[] masAntiguo = bloques.removeFirst();
        bytesAcumulados -= masAntiguo.length;
        return masAntiguo;
    }
}
