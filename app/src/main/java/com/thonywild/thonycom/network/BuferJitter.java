package com.thonywild.thonycom.network;

import java.util.TreeMap;
import java.util.TreeSet;

/** Guarda tramas de un emisor por número de secuencia y las entrega en orden, con ~60 ms de margen. */
public class BuferJitter {

    private static final int PROFUNDIDAD_OBJETIVO = 3; // ~60 ms a 20 ms por trama

    private final TreeMap<Integer, byte[]> tramas = new TreeMap<>();
    private final TreeSet<Integer> secuenciasNoVoz = new TreeSet<>();
    private Integer siguienteSecuenciaEsperada;

    public synchronized void agregar(int numeroSecuencia, byte[] datos) {
        if (siguienteSecuenciaEsperada != null && numeroSecuencia < siguienteSecuenciaEsperada) {
            return; // llegó tarde o es un duplicado de algo que ya se entregó
        }
        tramas.put(numeroSecuencia, datos);
    }

    /** Evita interpretar un paquete de control como una trama de voz perdida. */
    public synchronized void registrarNoVoz(int numeroSecuencia) {
        if (siguienteSecuenciaEsperada != null && numeroSecuencia < siguienteSecuenciaEsperada) {
            return;
        }
        secuenciasNoVoz.add(numeroSecuencia);
        while (secuenciasNoVoz.size() > 512) {
            secuenciasNoVoz.pollFirst();
        }
    }

    /**
     * Se llama una vez por cada pulso de reproducción (cada 20 ms), haya o no datos nuevos:
     * así una trama no se queda esperando a que llegue más audio para soltarse (ver RedRodada).
     * Si lo que falta no llegó a tiempo, se marca PERDIDA para que el receptor aplique PLC
     * en vez de frenar el resto de la cola.
     */
    public synchronized TramaEntregada siguiente() {
        boolean buferLlenandoseTodavia = siguienteSecuenciaEsperada == null && tramas.size() < PROFUNDIDAD_OBJETIVO;
        if (buferLlenandoseTodavia || tramas.isEmpty()) {
            return TramaEntregada.NADA;
        }
        if (siguienteSecuenciaEsperada == null) {
            siguienteSecuenciaEsperada = tramas.firstKey();
            secuenciasNoVoz.headSet(siguienteSecuenciaEsperada).clear();
        }
        while (secuenciasNoVoz.remove(siguienteSecuenciaEsperada)) {
            siguienteSecuenciaEsperada++;
        }
        Integer primeraClave = tramas.firstKey();
        if (siguienteSecuenciaEsperada != null && primeraClave > siguienteSecuenciaEsperada) {
            siguienteSecuenciaEsperada++;
            return TramaEntregada.PERDIDA;
        }
        byte[] datos = tramas.remove(primeraClave);
        siguienteSecuenciaEsperada = primeraClave + 1;
        return TramaEntregada.deDatos(datos);
    }
}
