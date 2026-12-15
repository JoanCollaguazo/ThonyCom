package com.thonywild.thonycom.audio;

/** Codec Opus de banda ancha vía JNI: una trama de 20 ms entra y sale igual de PCM. */
public class CodecOpus {

    public static final int FRECUENCIA_MUESTREO = 16000;
    public static final int CANALES = 1;
    public static final int MUESTRAS_POR_TRAMA = FRECUENCIA_MUESTREO / 50; // 20 ms
    private static final int BITRATE_BPS = 16000;

    static {
        System.loadLibrary("audio_nativo");
    }

    private final long punteroCodificador;
    private final long punteroDecodificador;

    public CodecOpus() {
        punteroCodificador = crearCodificadorNativo(FRECUENCIA_MUESTREO, CANALES, BITRATE_BPS);
        punteroDecodificador = crearDecodificadorNativo(FRECUENCIA_MUESTREO, CANALES);
    }

    public byte[] codificar(short[] muestrasPcm) {
        return codificarNativo(punteroCodificador, muestrasPcm, muestrasPcm.length);
    }

    public short[] decodificar(byte[] paqueteOpus) {
        return decodificarNativo(punteroDecodificador, paqueteOpus, MUESTRAS_POR_TRAMA);
    }

    public void liberar() {
        liberarCodificadorNativo(punteroCodificador);
        liberarDecodificadorNativo(punteroDecodificador);
    }

    private static native long crearCodificadorNativo(int frecuenciaMuestreo, int canales, int bitrateBps);
    private static native long crearDecodificadorNativo(int frecuenciaMuestreo, int canales);
    private static native byte[] codificarNativo(long puntero, short[] pcm, int numeroMuestras);
    private static native short[] decodificarNativo(long puntero, byte[] datos, int tamanoTrama);
    private static native void liberarCodificadorNativo(long puntero);
    private static native void liberarDecodificadorNativo(long puntero);
}
