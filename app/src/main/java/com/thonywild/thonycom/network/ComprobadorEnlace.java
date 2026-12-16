package com.thonywild.thonycom.network;

import java.util.HashMap;
import java.util.Map;

/** Confirma ida y vuelta solo con respuestas a pings propios recientes. Tiempos monotónicos. */
public final class ComprobadorEnlace {
    private static final long VIGENCIA_MS = 15000;
    private final Map<Long, Long> pings = new HashMap<>();
    private final Map<Integer, Long> respuestas = new HashMap<>();
    private final Map<Integer, Long> ultimoPingRespondido = new HashMap<>();

    public synchronized void registrarPing(long marca, long ahora) {
        limpiar(ahora);
        pings.put(marca, ahora);
    }

    /** RTT, o -1 si es un pong desconocido, repetido, viejo o recibido fuera de plazo. */
    public synchronized long registrarPong(int emisor, long marca, long ahora) {
        limpiar(ahora);
        Long inicio = pings.get(marca);
        Long anterior = ultimoPingRespondido.get(emisor);
        if (inicio == null || ahora < inicio || (anterior != null && inicio <= anterior)) return -1;
        ultimoPingRespondido.put(emisor, inicio);
        respuestas.put(emisor, ahora);
        return ahora - inicio;
    }

    public synchronized int companerosConfirmados(long ahora) {
        limpiar(ahora);
        return respuestas.size();
    }

    public synchronized java.util.Set<Integer> participantesConfirmados(long ahora) {
        limpiar(ahora);
        return new java.util.HashSet<>(respuestas.keySet());
    }

    private void limpiar(long ahora) {
        pings.entrySet().removeIf(entrada -> ahora - entrada.getValue() >= VIGENCIA_MS);
        respuestas.entrySet().removeIf(entrada -> ahora - entrada.getValue() >= VIGENCIA_MS);
        ultimoPingRespondido.keySet().retainAll(respuestas.keySet());
    }
}
