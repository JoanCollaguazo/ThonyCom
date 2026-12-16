package com.thonywild.thonycom.network;

import android.annotation.SuppressLint;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.wifi.SoftApConfiguration;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.io.IOException;
import java.util.Set;

/** El líder abre un hotspot propio (sin internet) para que el resto del grupo se conecte. */
public class AnfitrionRodada {

    public interface OyenteAnfitrion {
        void onHotspotListo(String ssid, String contrasena, DireccionRed direccion);
        void onHotspotFallo(int motivo);
        void onHotspotDetenido();
        void onError(Exception error);
    }

    private static final String ETIQUETA = "AnfitrionRodada";

    private final WifiManager administradorWifi;
    private final ConnectivityManager conectividad;
    private final Handler principal = new Handler(Looper.getMainLooper());
    private WifiManager.LocalOnlyHotspotReservation reserva;
    private boolean cancelado;

    public AnfitrionRodada(Context contexto) {
        administradorWifi = (WifiManager) contexto.getApplicationContext()
                .getSystemService(Context.WIFI_SERVICE);
        conectividad = contexto.getSystemService(ConnectivityManager.class);
    }

    @SuppressLint("MissingPermission")
    public void iniciar(OyenteAnfitrion oyente) {
        cancelado = false;
        try {
            Set<DireccionRed> anteriores = InterfacesRodada.listar();
            administradorWifi.startLocalOnlyHotspot(new WifiManager.LocalOnlyHotspotCallback() {
                @Override
                public void onStarted(WifiManager.LocalOnlyHotspotReservation reservacion) {
                    if (cancelado) {
                        reservacion.close();
                        return;
                    }
                    reserva = reservacion;
                    esperarInterfaz(anteriores, SystemClock.elapsedRealtime() + 10000, oyente);
                }

                @Override
                public void onStopped() {
                    Log.d(ETIQUETA, "Hotspot detenido");
                    if (!cancelado) {
                        detener();
                        oyente.onHotspotDetenido();
                    }
                }

                @Override
                public void onFailed(int motivo) {
                    if (cancelado) return;
                    Log.e(ETIQUETA, "No se pudo iniciar el hotspot: " + motivo);
                    oyente.onHotspotFallo(motivo);
                }
            }, principal);
        } catch (IOException | SecurityException | IllegalStateException error) {
            detener();
            oyente.onError(error);
        }
    }

    private void esperarInterfaz(Set<DireccionRed> anteriores, long limite, OyenteAnfitrion oyente) {
        if (cancelado || reserva == null) return;
        try {
            // LocalOnlyHotspot no expone su interfaz mediante la API pública. Solo se acepta
            // una dirección nueva que no pertenezca a otra conexión (Wi-Fi cliente, VPN, etc.).
            // Una Network Wi-Fi marcada LOCAL_NETWORK puede ser el propio hotspot.
            Set<DireccionRed> actuales = InterfacesRodada.listar();
            Set<String> otrasRedes = InterfacesRodada.interfacesDeOtrasRedes(conectividad);
            DireccionRed direccion = DireccionRed.seleccionarHotspot(anteriores, actuales, otrasRedes);
            if (direccion != null) {
                SoftApConfiguration configuracion = reserva.getSoftApConfiguration();
                oyente.onHotspotListo(configuracion.getSsid(), configuracion.getPassphrase(), direccion);
            } else if (SystemClock.elapsedRealtime() < limite) {
                principal.postDelayed(() -> esperarInterfaz(anteriores, limite, oyente), this, 250);
            } else {
                throw new IOException("No se pudo identificar la interfaz nueva del hotspot: antes="
                        + anteriores + "; ahora=" + actuales + "; otras redes=" + otrasRedes);
            }
        } catch (IOException | SecurityException error) {
            detener();
            oyente.onError(error);
        }
    }

    public void detener() {
        cancelado = true;
        principal.removeCallbacksAndMessages(this);
        if (reserva != null) {
            reserva.close();
            reserva = null;
        }
    }
}
