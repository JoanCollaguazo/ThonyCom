package com.thonywild.thonycom.metricas;

import android.annotation.SuppressLint;
import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.BatteryManager;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import com.thonywild.thonycom.network.FormatoPaquete;
import com.thonywild.thonycom.network.RedRodada;
import com.thonywild.thonycom.network.ComprobadorEnlace;

import java.net.InetAddress;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Cada 5 s hace ping/pong y comparte ubicación, y anota pérdida/latencia/distancia/batería. */
public class MetricasRodada {

    public interface OyenteEnlace {
        void onCompanerosConfirmados(int cantidad);
    }

    private static final String ETIQUETA = "MetricasRodada";
    private static final long INTERVALO_MS = 5000;

    private final Context contexto;
    private final RedRodada red;
    private final int idPropio;
    private final InetAddress destinoBroadcast;
    private final RegistradorMetricas registrador;
    private final ComprobadorEnlace comprobador = new ComprobadorEnlace();
    private final OyenteEnlace oyenteEnlace;
    // El envío UDP es I/O de red: no puede correr en el hilo principal (NetworkOnMainThreadException).
    private final ScheduledExecutorService ejecutor = Executors.newSingleThreadScheduledExecutor();
    private final Map<Integer, Long> latenciaPorEmisorMs = new ConcurrentHashMap<>();
    private final Map<Integer, double[]> ubicacionPorEmisor = new ConcurrentHashMap<>();

    private LocationManager administradorUbicacion;
    private LocationListener listenerUbicacion;
    private volatile double[] ubicacionPropia;
    private volatile boolean activo;

    public MetricasRodada(Context contexto, RedRodada red, int idPropio, InetAddress destinoBroadcast,
                          OyenteEnlace oyenteEnlace) {
        this.contexto = contexto.getApplicationContext();
        this.red = red;
        this.idPropio = idPropio;
        this.destinoBroadcast = destinoBroadcast;
        this.registrador = new RegistradorMetricas(this.contexto);
        this.oyenteEnlace = oyenteEnlace;
    }

    @SuppressLint("MissingPermission")
    public void iniciar() {
        activo = true;
        administradorUbicacion = contexto.getSystemService(LocationManager.class);
        listenerUbicacion = new LocationListener() {
            @Override
            public void onLocationChanged(Location ubicacion) {
                ubicacionPropia = new double[]{ubicacion.getLatitude(), ubicacion.getLongitude()};
            }
        };
        try {
            administradorUbicacion.requestLocationUpdates(
                    LocationManager.FUSED_PROVIDER, 4000, 5, listenerUbicacion, Looper.getMainLooper());
        } catch (SecurityException | IllegalArgumentException error) {
            // Sin permiso o sin proveedor disponible: la distancia se reporta vacía, el resto sigue.
            Log.w(ETIQUETA, "No se pudo pedir la ubicación", error);
        }
        ejecutor.scheduleWithFixedDelay(this::cicloDeMedicion, 0, INTERVALO_MS, TimeUnit.MILLISECONDS);
    }

    public void detener() {
        activo = false;
        ejecutor.shutdownNow();
        if (administradorUbicacion != null && listenerUbicacion != null) {
            administradorUbicacion.removeUpdates(listenerUbicacion);
        }
    }

    public Set<Integer> participantesConfirmados() {
        return comprobador.participantesConfirmados(SystemClock.elapsedRealtime());
    }

    public void onPaqueteControl(FormatoPaquete paquete) {
        if (!activo || paquete.tipo != FormatoPaquete.Tipo.CONTROL) return;
        PaqueteControl.Subtipo subtipo = PaqueteControl.subtipoDe(paquete.payload);
        if (subtipo == null) {
            return;
        }
        try {
            switch (subtipo) {
                case PING:
                    long marcaPing = PaqueteControl.marcaTiempoDePing(paquete.payload);
                    red.enviarControl(PaqueteControl.pong(paquete.idEmisor, marcaPing), destinoBroadcast);
                    break;
                case PONG:
                    procesarPong(paquete);
                    break;
                case UBICACION:
                    double lat = PaqueteControl.latitudDeUbicacion(paquete.payload);
                    double lon = PaqueteControl.longitudDeUbicacion(paquete.payload);
                    ubicacionPorEmisor.put(paquete.idEmisor, new double[]{lat, lon});
                    break;
                default:
                    break;
            }
        } catch (RuntimeException error) {
            Log.w(ETIQUETA, "Paquete de control con formato inesperado", error);
        }
    }

    private void procesarPong(FormatoPaquete paquete) {
        int idOriginal = PaqueteControl.idEmisorOriginalDePong(paquete.payload);
        if (idOriginal != idPropio) {
            return; // el ping era de otro emisor, no nuestro
        }
        long marcaOriginal = PaqueteControl.marcaTiempoDePong(paquete.payload);
        long idaYVuelta = comprobador.registrarPong(paquete.idEmisor, marcaOriginal, SystemClock.elapsedRealtime());
        if (idaYVuelta < 0) return;
        latenciaPorEmisorMs.put(paquete.idEmisor, idaYVuelta / 2);
        oyenteEnlace.onCompanerosConfirmados(comprobador.companerosConfirmados(SystemClock.elapsedRealtime()));
    }

    private void cicloDeMedicion() {
        if (!activo) {
            return;
        }

        long marca = System.currentTimeMillis();
        comprobador.registrarPing(marca, SystemClock.elapsedRealtime());
        red.enviarControl(PaqueteControl.ping(marca), destinoBroadcast);
        oyenteEnlace.onCompanerosConfirmados(comprobador.companerosConfirmados(SystemClock.elapsedRealtime()));
        double[] ubicacionActual = ubicacionPropia;
        if (ubicacionActual != null) {
            red.enviarControl(PaqueteControl.ubicacion(ubicacionActual[0], ubicacionActual[1]), destinoBroadcast);
        }

        int bateria = bateriaActual();
        Set<Integer> emisores = new HashSet<>(red.emisoresConocidos());
        if (emisores.isEmpty()) {
            registrador.registrar(-1, Double.NaN, -1, Double.NaN, bateria);
        }
        for (int idEmisor : emisores) {
            double perdida = red.perdidaPorcentaje(idEmisor);
            Long latencia = latenciaPorEmisorMs.get(idEmisor);
            double distancia = calcularDistanciaMetros(ubicacionActual, ubicacionPorEmisor.get(idEmisor));
            registrador.registrar(idEmisor, perdida, latencia != null ? latencia : -1, distancia, bateria);
        }
    }

    private int bateriaActual() {
        BatteryManager administrador = contexto.getSystemService(BatteryManager.class);
        return administrador.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }

    /** Fórmula de Haversine; NaN si falta la ubicación propia o la del otro emisor. */
    private static double calcularDistanciaMetros(double[] propia, double[] remota) {
        if (propia == null || remota == null) {
            return Double.NaN;
        }
        double radioTierraMetros = 6371000;
        double deltaLat = Math.toRadians(remota[0] - propia[0]);
        double deltaLon = Math.toRadians(remota[1] - propia[1]);
        double a = Math.sin(deltaLat / 2) * Math.sin(deltaLat / 2)
                + Math.cos(Math.toRadians(propia[0])) * Math.cos(Math.toRadians(remota[0]))
                * Math.sin(deltaLon / 2) * Math.sin(deltaLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return radioTierraMetros * c;
    }

    public String rutaArchivoMetricas() {
        return registrador.rutaArchivo();
    }
}
