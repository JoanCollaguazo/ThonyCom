package com.thonywild.thonycom.audio;

import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

/** Optativa: requiere un motor y voz española instalados; reproduce una alerta real. */
@RunWith(AndroidJUnit4.class)
public class AnunciadorVozTest {
    @Test public void reproduceAlertaHastaCompletarla() throws Exception {
        org.junit.Assume.assumeTrue("true".equals(
                InstrumentationRegistry.getArguments().getString("probarVoz")));
        AnunciadorVoz anunciador = new AnunciadorVoz();
        Field listo = AnunciadorVoz.class.getDeclaredField("listo");
        listo.setAccessible(true);
        Field motor = AnunciadorVoz.class.getDeclaredField("motor");
        motor.setAccessible(true);
        CountDownLatch terminado = new CountDownLatch(1);
        AtomicReference<String> fallo = new AtomicReference<>();
        try {
            anunciador.iniciar(InstrumentationRegistry.getInstrumentation().getTargetContext());
            long limite = SystemClock.elapsedRealtime() + 15000;
            while (!listo.getBoolean(anunciador) && SystemClock.elapsedRealtime() < limite) {
                SystemClock.sleep(100);
            }
            assertTrue("No se pudo preparar la voz española; revisar AnunciadorVoz en Logcat", listo.getBoolean(anunciador));
            ((TextToSpeech) motor.get(anunciador)).setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) {}
                @Override public void onDone(String id) { terminado.countDown(); }
                @Override public void onError(String id) { fallo.set("Error de síntesis"); terminado.countDown(); }
                @Override public void onError(String id, int codigo) {
                    fallo.set("Error de síntesis: " + codigo);
                    terminado.countDown();
                }
            });
            anunciador.anunciar("Bache");
            assertTrue("La reproducción no terminó", terminado.await(15, TimeUnit.SECONDS));
            assertNull(fallo.get(), fallo.get());
        } finally {
            anunciador.detener();
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        }
    }
}
