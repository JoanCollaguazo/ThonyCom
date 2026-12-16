package com.thonywild.thonycom.audio;

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

/** Captura el micrófono del casco, aplica el VAD y entrega una trama Opus solo cuando hay voz. */
public class CapturadorVoz {

    public interface OyenteCaptura {
        void onTramaVoz(byte[] datosOpus);
    }

    private static final int FRECUENCIA_MUESTREO = CodecOpus.FRECUENCIA_MUESTREO;
    private static final int MUESTRAS_POR_TRAMA = CodecOpus.MUESTRAS_POR_TRAMA;

    private Thread hiloCaptura;
    private volatile boolean activo;

    @SuppressLint("MissingPermission")
    public void iniciar(OyenteCaptura oyente) {
        if (activo) {
            return;
        }
        activo = true;
        hiloCaptura = new Thread(() -> ejecutarCaptura(oyente), "capturador-voz");
        hiloCaptura.start();
    }

    public void detener() {
        activo = false;
        if (hiloCaptura != null) {
            hiloCaptura.interrupt();
            hiloCaptura = null;
        }
    }

    private void ejecutarCaptura(OyenteCaptura oyente) {
        int tamanoMinimo = AudioRecord.getMinBufferSize(
                FRECUENCIA_MUESTREO, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (tamanoMinimo <= 0) {
            activo = false;
            return;
        }
        int tamanoBufer = Math.max(tamanoMinimo, MUESTRAS_POR_TRAMA * 2 * 4);

        AudioRecord grabador = new AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                FRECUENCIA_MUESTREO, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, tamanoBufer);

        DetectorVoz detectorVoz = new DetectorVoz();
        CodecOpus codec = new CodecOpus();
        short[] muestrasTrama = new short[MUESTRAS_POR_TRAMA];

        grabador.startRecording();
        try {
            while (activo && !Thread.currentThread().isInterrupted()) {
                int leidos = grabador.read(muestrasTrama, 0, MUESTRAS_POR_TRAMA);
                if (leidos > 0 && detectorVoz.hayVoz(muestrasTrama)) {
                    byte[] paqueteOpus = codec.codificar(muestrasTrama);
                    if (paqueteOpus != null) {
                        oyente.onTramaVoz(paqueteOpus);
                    }
                }
            }
        } finally {
            codec.liberar();
            grabador.stop();
            grabador.release();
        }
    }
}
