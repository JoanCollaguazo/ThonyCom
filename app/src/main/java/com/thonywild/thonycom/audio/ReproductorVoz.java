package com.thonywild.thonycom.audio;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

/** Decodifica tramas Opus de un emisor remoto (o aplica PLC si se perdió una) y las reproduce. */
public class ReproductorVoz {

    private static final int FRECUENCIA_MUESTREO = CodecOpus.FRECUENCIA_MUESTREO;
    private static final int BYTES_POR_MUESTRA = 2;

    private final AudioTrack reproductor;
    private final CodecOpus codec = new CodecOpus();

    public ReproductorVoz() {
        int tamanoMinimo = AudioTrack.getMinBufferSize(
                FRECUENCIA_MUESTREO, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        reproductor = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setSampleRate(FRECUENCIA_MUESTREO)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build())
                .setBufferSizeInBytes(Math.max(tamanoMinimo, 4096))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build();
        reproductor.play();
    }

    public void setVolumen(float volumen) {
        reproductor.setVolume(volumen);
    }

    /** datosOpus en null significa "se perdió esta trama": Opus la rellena con PLC en vez de cortar la voz. */
    public void reproducirTramaOpus(byte[] datosOpus) {
        short[] muestras = codec.decodificar(datosOpus);
        if (muestras == null) {
            return;
        }
        byte[] bytes = aBytes(muestras);
        reproductor.write(bytes, 0, bytes.length);
    }

    public void detener() {
        codec.liberar();
        reproductor.stop();
        reproductor.release();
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
