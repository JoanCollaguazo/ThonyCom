package com.thonywild.thonycom.network;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.wifi.WifiManager;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.thonywild.thonycom.ui.ActividadPrincipal;
import com.thonywild.thonycom.R;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.net.NetworkInterface;
import java.net.InterfaceAddress;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

/** Prueba optativa en hardware: -e probarHotspot true. Restaura el Wi-Fi al terminar. */
@RunWith(AndroidJUnit4.class)
public class HotspotRodadaTest {
    @Test public void creaHotspotYEncuentraSuInterfaz() throws Exception {
        org.junit.Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("probarHotspot")));
        Context contexto = InstrumentationRegistry.getInstrumentation().getTargetContext();
        WifiManager wifi = contexto.getSystemService(WifiManager.class);
        boolean wifiEncendido = wifi.isWifiEnabled();
        AnfitrionRodada anfitrion = new AnfitrionRodada(contexto);
        CountDownLatch terminado = new CountDownLatch(1);
        AtomicReference<DireccionRed> direccion = new AtomicReference<>();
        AtomicReference<String> fallo = new AtomicReference<>();
        try (ActivityScenario<ActividadPrincipal> actividad = ActivityScenario.launch(ActividadPrincipal.class)) {
            if (!"false".equals(InstrumentationRegistry.getArguments().getString("apagarWifi"))) {
                cambiarWifi(false);
                long limite = SystemClock.elapsedRealtime() + 10000;
                while (wifi.getWifiState() != WifiManager.WIFI_STATE_DISABLED && SystemClock.elapsedRealtime() < limite) {
                    SystemClock.sleep(100);
                }
                assertEquals("No se pudo apagar Wi-Fi para aislar la prueba", WifiManager.WIFI_STATE_DISABLED, wifi.getWifiState());
            }
            if ("true".equals(InstrumentationRegistry.getArguments().getString("probarPantalla"))) {
                probarCreacionDesdePantalla(actividad);
                return;
            }
            String antes = describirInterfaces(contexto);
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> anfitrion.iniciar(new AnfitrionRodada.OyenteAnfitrion() {
                @Override public void onHotspotListo(String ssid, String clave, DireccionRed seleccionada) {
                    direccion.set(seleccionada);
                    terminado.countDown();
                }
                @Override public void onHotspotFallo(int motivo) {
                    fallo.set("Fallo de hotspot: " + motivo);
                    terminado.countDown();
                }
                @Override public void onHotspotDetenido() {}
                @Override public void onError(Exception error) {
                    fallo.set(error.toString() + "\nAntes: " + antes + "\nDespués: " + describirInterfaces(contexto));
                    terminado.countDown();
                }
            }));
            assertTrue("El hotspot no respondió", terminado.await(20, TimeUnit.SECONDS));
            assertNull(fallo.get(), fallo.get());
            assertNotNull(direccion.get());
            android.os.Bundle resultado = new android.os.Bundle();
            resultado.putString("interfaz_hotspot", direccion.get().interfaz + " "
                    + direccion.get().local.getHostAddress() + "/" + direccion.get().prefijo);
            InstrumentationRegistry.getInstrumentation().sendStatus(2, resultado);
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(anfitrion::detener);
            cambiarWifi(wifiEncendido);
        }
    }

    private static void probarCreacionDesdePantalla(ActivityScenario<ActividadPrincipal> actividad) {
        actividad.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
        AtomicReference<String> estado = new AtomicReference<>("");
        java.util.concurrent.atomic.AtomicBoolean codigoListo = new java.util.concurrent.atomic.AtomicBoolean();
        try {
            java.util.concurrent.atomic.AtomicBoolean botonListo = new java.util.concurrent.atomic.AtomicBoolean();
            long limiteServicio = SystemClock.elapsedRealtime() + 10000;
            do {
                actividad.onActivity(pantalla -> botonListo.set(pantalla.findViewById(R.id.boton_crear_rodada).isEnabled()));
                if (botonListo.get()) break;
                SystemClock.sleep(100);
            } while (SystemClock.elapsedRealtime() < limiteServicio);
            assertTrue("El servicio no quedó disponible", botonListo.get());
            actividad.onActivity(pantalla -> pantalla.findViewById(R.id.boton_crear_rodada).performClick());
            long limite = SystemClock.elapsedRealtime() + 15000;
            do {
                actividad.onActivity(pantalla -> {
                    estado.set(((android.widget.TextView) pantalla.findViewById(R.id.texto_estado_rodada)).getText().toString());
                    codigoListo.set(((android.widget.TextView) pantalla.findViewById(R.id.texto_codigo)).length() > 0);
                });
                if (codigoListo.get() || estado.get().startsWith("No se pudo")) break;
                SystemClock.sleep(100);
            } while (SystemClock.elapsedRealtime() < limite);
            assertTrue("Crear rodada desde la pantalla falló: " + estado.get(), codigoListo.get());
            // Esperar al menos otro ping para detectar un transporte que falla tras mostrar el QR.
            SystemClock.sleep(6000);
            actividad.onActivity(pantalla -> {
                estado.set(((android.widget.TextView) pantalla.findViewById(R.id.texto_estado_rodada)).getText().toString());
                codigoListo.set(((android.widget.TextView) pantalla.findViewById(R.id.texto_codigo)).length() > 0);
            });
            assertTrue("La rodada se cerró después de crearla: " + estado.get(), codigoListo.get());
        } finally {
            actividad.onActivity(pantalla -> pantalla.findViewById(R.id.boton_finalizar_rodada).performClick());
        }
    }

    private static void cambiarWifi(boolean encendido) throws Exception {
        try (ParcelFileDescriptor comando = InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .executeShellCommand("svc wifi " + (encendido ? "enable" : "disable"));
             java.io.InputStream salida = new ParcelFileDescriptor.AutoCloseInputStream(comando)) {
            byte[] datos = new byte[256];
            while (salida.read(datos) != -1) { /* Esperar a que el comando termine. */ }
        }
    }

    private static String describirInterfaces(Context contexto) {
        try {
            StringBuilder detalle = new StringBuilder();
            for (NetworkInterface interfaz : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                detalle.append(interfaz.getName()).append(" arriba=").append(interfaz.isUp());
                for (InterfaceAddress direccion : interfaz.getInterfaceAddresses()) {
                    detalle.append(" ").append(direccion.getAddress().getHostAddress())
                            .append("/").append(direccion.getNetworkPrefixLength())
                            .append(" broadcast=").append(direccion.getBroadcast());
                }
                detalle.append("; ");
            }
            detalle.append("otras=").append(InterfacesRodada.interfacesDeOtrasRedes(
                    contexto.getSystemService(ConnectivityManager.class)));
            return detalle.toString();
        } catch (Exception error) {
            return error.toString();
        }
    }
}
