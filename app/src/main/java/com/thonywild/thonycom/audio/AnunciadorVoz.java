package com.thonywild.thonycom.audio;

import android.content.Context;
import android.media.AudioManager;
import android.media.AudioDeviceInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;

import java.util.Locale;

/** Anuncia por el canal del casco conectado, o por multimedia cuando no hay casco. */
public class AnunciadorVoz {

    private static final String ETIQUETA = "AnunciadorVoz";

    private volatile TextToSpeech motor;
    private volatile boolean listo;
    private final Handler principal = new Handler(Looper.getMainLooper());
    private AudioManager audio;
    private int generacion;
    private int siguienteAnuncio;

    public void iniciar(Context contexto) {
        principal.post(() -> {
            cerrarMotor();
            int solicitud = ++generacion;
            audio = contexto.getSystemService(AudioManager.class);
            // Encolar el callback garantiza que motor ya esté asignado, incluso con un motor inmediato.
            motor = new TextToSpeech(contexto.getApplicationContext(), estado -> principal.post(() -> {
                if (solicitud != generacion || motor == null) return;
                if (estado != TextToSpeech.SUCCESS) {
                    Log.w(ETIQUETA, "No se pudo iniciar el sintetizador de voz");
                    return;
                }
                int idioma = motor.setLanguage(new Locale("es", "ES"));
                listo = idioma >= TextToSpeech.LANG_AVAILABLE;
                if (!listo) {
                    Log.w(ETIQUETA, "Voz española no disponible: " + idioma);
                    return;
                }
                motor.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) { Log.d(ETIQUETA, "Reproduciendo " + id); }
                    @Override public void onDone(String id) { Log.d(ETIQUETA, "Reproducción terminada: " + id); }
                    @Override public void onError(String id) { Log.w(ETIQUETA, "Error de síntesis: " + id); }
                    @Override public void onError(String id, int codigo) {
                        Log.w(ETIQUETA, "Error de síntesis " + codigo + ": " + id);
                    }
                });
                Log.i(ETIQUETA, "Sintetizador de voz preparado");
            }));
        });
    }

    public void anunciar(String texto) {
        principal.post(() -> {
            if (!listo) {
                Log.w(ETIQUETA, "Alerta recibida sin voz: sintetizador no disponible");
                return;
            }
            AudioDeviceInfo salida = audio.getCommunicationDevice();
            boolean casco = salida != null && (salida.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                    || salida.getType() == AudioDeviceInfo.TYPE_BLE_HEADSET);
            Bundle parametros = new Bundle();
            parametros.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM,
                    casco ? AudioManager.STREAM_VOICE_CALL : AudioManager.STREAM_MUSIC);
            if (motor.speak(texto, TextToSpeech.QUEUE_ADD, parametros,
                    "alerta-" + (++siguienteAnuncio)) == TextToSpeech.ERROR) {
                Log.w(ETIQUETA, "El sintetizador rechazó la alerta");
            }
        });
    }

    public void detener() {
        principal.post(() -> {
            ++generacion;
            cerrarMotor();
        });
    }

    private void cerrarMotor() {
        if (motor != null) {
            motor.stop();
            motor.shutdown();
            motor = null;
        }
        listo = false;
    }
}
