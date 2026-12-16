package com.thonywild.thonycom.network;

import android.annotation.SuppressLint;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiNetworkSpecifier;
import android.os.Handler;
import android.os.Looper;

import java.io.IOException;

/** El resto del grupo se conecta al hotspot del líder sin tocar el Wi-Fi general del teléfono. */
public class ClienteRodada {

    public interface OyenteCliente {
        void onConectado(Network red, DireccionRed direccion);
        void onNoDisponible();
        void onDesconectado();
        void onError(Exception error);
    }

    private final ConnectivityManager administradorConectividad;
    private ConnectivityManager.NetworkCallback callbackRed;
    private volatile boolean activo;
    private final Handler principal = new Handler(Looper.getMainLooper());
    private Network redActual;
    private DireccionRed direccionActual;

    public ClienteRodada(Context contexto) {
        administradorConectividad = (ConnectivityManager) contexto.getApplicationContext()
                .getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    @SuppressLint("MissingPermission")
    public void unirse(String ssid, String contrasena, OyenteCliente oyente) {
        activo = true;
        try {
            WifiNetworkSpecifier especificador = new WifiNetworkSpecifier.Builder()
                    .setSsid(ssid)
                    .setWpa2Passphrase(contrasena)
                    .build();

            NetworkRequest solicitud = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .setNetworkSpecifier(especificador)
                    .build();

            callbackRed = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network red) {
                    if (!activo) return;
                    if (redActual != null && !redActual.equals(red)) {
                        oyente.onDesconectado();
                        return;
                    }
                    redActual = red;
                }

                @Override
                public void onLinkPropertiesChanged(Network red, LinkProperties propiedades) {
                    if (!activo || !red.equals(redActual)) return;
                    try {
                        DireccionRed direccion = InterfacesRodada.deEnlace(propiedades);
                        if (direccionActual != null && !direccionActual.equals(direccion)) {
                            oyente.onDesconectado();
                        } else if (direccionActual == null && direccion != null) {
                            direccionActual = direccion;
                            principal.removeCallbacksAndMessages(ClienteRodada.this);
                            oyente.onConectado(red, direccion);
                        }
                    } catch (IOException | IllegalArgumentException error) {
                        oyente.onError(error);
                    }
                }

                @Override
                public void onLost(Network red) {
                    if (activo && red.equals(redActual)) oyente.onDesconectado();
                }

                @Override
                public void onUnavailable() {
                    if (!activo) return;
                    oyente.onNoDisponible();
                }
            };
            administradorConectividad.requestNetwork(solicitud, callbackRed, principal, 30000);
            principal.postDelayed(() -> {
                if (activo && direccionActual == null) oyente.onNoDisponible();
            }, this, 30000);
        } catch (SecurityException | IllegalArgumentException | IllegalStateException error) {
            salir();
            oyente.onError(error);
        }
    }

    public void salir() {
        activo = false;
        principal.removeCallbacksAndMessages(this);
        if (callbackRed != null) {
            try {
                administradorConectividad.unregisterNetworkCallback(callbackRed);
            } catch (IllegalArgumentException ignorado) {
                // La solicitud pudo fallar antes de registrarse o expirar en el sistema.
            }
            callbackRed = null;
        }
        redActual = null;
        direccionActual = null;
    }
}
