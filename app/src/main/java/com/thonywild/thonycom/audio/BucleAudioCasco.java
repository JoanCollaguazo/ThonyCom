package com.thonywild.thonycom.audio;

import android.annotation.SuppressLint;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.util.Log;

/** Día 2: la trama pasa por el VAD y, si hay voz, por Opus antes de sonar en el casco. */
public class BucleAudioCasco {

    private static final String ETIQUETA = "BucleAudioCasco";
    private static final int FRECUENCIA_MUESTREO = CodecOpus.FRECUENCIA_MUESTREO;
    private static final int MUESTRAS_POR_TRAMA = CodecOpus.MUESTRAS_POR_TRAMA;
    private static final int RETRASO_MS = 300;
    private static final int BYTES_POR_MUESTRA = 2; // PCM de 16 bits

    private Thread hiloBucle;
    private volatile boolean activo;

    @SuppressLint("MissingPermission")
    public void iniciar() {
        if (activo) {
            return;
        }
        activo = true;
        hiloBucle = new Thread(this::ejecutarBucle, "bucle-audio-casco");
        hiloBucle.start();
    }

    public void detener() {
        activo = false;
        if (hiloBucle != null) {
            hiloBucle.interrupt();
            hiloBucle = null;
        }
    }

    private void ejecutarBucle() {
        int tamanoTramaEnBytes = MUESTRAS_POR_TRAMA * BYTES_POR_MUESTRA;
        int tamanoMinimoAudioRecord = AudioRecord.getMinBufferSize(
                FRECUENCIA_MUESTREO, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (tamanoMinimoAudioRecord <= 0) {
            activo = false;
            return;
        }
        int tamanoBuferAudioRecord = Math.max(tamanoMinimoAudioRecord, tamanoTramaEnBytes * 4);

        AudioRecord grabador = new AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                FRECUENCIA_MUESTREO,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                tamanoBuferAudioRecord);

        AudioTrack reproductor = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setSampleRate(FRECUENCIA_MUESTREO)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build())
                .setBufferSizeInBytes(tamanoBuferAudioRecord)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build();

        DetectorVoz detectorVoz = new DetectorVoz();
        CodecOpus codec = new CodecOpus();

        int bytesPorMs = (FRECUENCIA_MUESTREO * BYTES_POR_MUESTRA) / 1000;
        ColaRetraso cola = new ColaRetraso(bytesPorMs * RETRASO_MS);

        short[] muestrasTrama = new short[MUESTRAS_POR_TRAMA];
        short[] tramaSilencio = new short[MUESTRAS_POR_TRAMA];
        long tramasTransmitidas = 0;
        long tramasEnSilencio = 0;

        grabador.startRecording();
        reproductor.play();
        try {
            while (activo && !Thread.currentThread().isInterrupted()) {
                int leidos = grabador.read(muestrasTrama, 0, MUESTRAS_POR_TRAMA);
                if (leidos <= 0) {
                    continue;
                }

                short[] muestrasListas;
                if (detectorVoz.hayVoz(muestrasTrama)) {
                    byte[] paqueteOpus = codec.codificar(muestrasTrama);
                    muestrasListas = paqueteOpus != null ? codec.decodificar(paqueteOpus) : tramaSilencio;
                    tramasTransmitidas++;
                } else {
                    // Sin voz no hay paquete Opus: en la red real esto significa no transmitir nada.
                    muestrasListas = tramaSilencio;
                    tramasEnSilencio++;
                }

                byte[] bytesListos = aBytes(muestrasListas);
                byte[] bloqueListo = cola.empujarYObtener(bytesListos, bytesListos.length);
                if (bloqueListo != null) {
                    reproductor.write(bloqueListo, 0, bloqueListo.length);
                }

                long totalTramas = tramasTransmitidas + tramasEnSilencio;
                if (totalTramas % 100 == 0) {
                    Log.d(ETIQUETA, "Transmitidas=" + tramasTransmitidas + " Silencio=" + tramasEnSilencio);
                }
            }
        } finally {
            codec.liberar();
            grabador.stop();
            grabador.release();
            reproductor.stop();
            reproductor.release();
        }
    }

    private static byte[] aBytes(short[] muestras) {
        byte[] bytes = new byte[muestras.length * BYTES_POR_MUESTRA];
        for (int i = 0; i < muestras.length; i++) {
            bytes[i * 2] = (byte) (muestras[i] & 0xFF);
            bytes[i * 2 + 1] = (byte) ((muestras[i] >> 8) & 0xFF);
        }
        return bytes;
    }
}
