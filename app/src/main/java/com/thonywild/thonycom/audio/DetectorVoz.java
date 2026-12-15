package com.thonywild.thonycom.audio;

/** VAD simple por energía: compara el volumen RMS de la trama contra un umbral fijo. */
public class DetectorVoz {

    private static final double UMBRAL_ENERGIA_RMS = 500.0;

    public boolean hayVoz(short[] muestras) {
        long sumaCuadrados = 0;
        for (short muestra : muestras) {
            sumaCuadrados += (long) muestra * muestra;
        }
        double energiaRms = Math.sqrt((double) sumaCuadrados / muestras.length);
        return energiaRms > UMBRAL_ENERGIA_RMS;
    }
}
