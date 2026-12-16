package com.thonywild.thonycom.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.media.AudioDeviceInfo;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Binder;
import android.os.IBinder;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import com.thonywild.thonycom.R;
import com.thonywild.thonycom.alertas.Alerta;
import com.thonywild.thonycom.alertas.GestorAlertas;
import com.thonywild.thonycom.audio.AnunciadorVoz;
import com.thonywild.thonycom.audio.BucleAudioCasco;
import com.thonywild.thonycom.audio.CapturadorVoz;
import com.thonywild.thonycom.audio.DetectorActividadStaff;
import com.thonywild.thonycom.audio.ReproductorVoz;
import com.thonywild.thonycom.bluetooth.GestorIntercom;
import com.thonywild.thonycom.network.AnfitrionRodada;
import com.thonywild.thonycom.network.ClienteRodada;
import com.thonywild.thonycom.network.CodigoRodada;
import com.thonywild.thonycom.network.FormatoPaquete;
import com.thonywild.thonycom.network.DireccionRed;
import com.thonywild.thonycom.network.GeneradorQrRodada;
import com.thonywild.thonycom.network.RedRodada;
import com.thonywild.thonycom.network.Rol;
import com.thonywild.thonycom.metricas.MetricasRodada;

import java.io.IOException;
import java.net.InetAddress;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ServicioRodada extends Service {

    // Bucle local de prueba (Día 1-2): el casco se escucha a sí mismo, sin red.
    public static final String ACCION_INICIAR = "com.thonywild.thonycom.ACCION_INICIAR";
    public static final String ACCION_DETENER = "com.thonywild.thonycom.ACCION_DETENER";
    public static final String ACCION_SESION = "com.thonywild.thonycom.ACCION_SESION";

    private static final String ETIQUETA = "ServicioRodada";
    private static final String ID_CANAL = "canal_rodada";
    private static final int ID_NOTIFICACION = 1;

    private final IBinder enlaceLocal = new EnlaceLocal();
    private final Handler principal = new Handler(Looper.getMainLooper());

    private GestorIntercom gestorIntercom;
    private BucleAudioCasco bucleAudio;

    private AnfitrionRodada anfitrionRodada;
    private ClienteRodada clienteRodada;
    private RedRodada redRodada;
    private CapturadorVoz capturadorVoz;
    private volatile MetricasRodada metricasRodada;
    private volatile GestorAlertas gestorAlertas;
    private AnunciadorVoz anunciadorVoz;
    private final DetectorActividadStaff detectorStaff = new DetectorActividadStaff();
    private static final float VOLUMEN_ATENUADO = 0.25f;
    private final Map<Integer, ReproductorVoz> reproductoresPorEmisor = new ConcurrentHashMap<>();
    private volatile OyenteSesion oyenteSesion;
    private volatile boolean bucleSolicitado;
    private volatile boolean rodadaSolicitada;
    private volatile boolean vozConectada;
    private boolean redPreparada;
    private int companerosConfirmados;
    private volatile String codigoActual;
    private volatile Bitmap qrActual;
    private volatile String errorActual;
    private volatile int generacionSesion;

    public boolean estaBucleSolicitado() {
        return bucleSolicitado;
    }

    public boolean estaRodadaSolicitada() {
        return rodadaSolicitada;
    }

    public boolean estaVozConectada() {
        return vozConectada;
    }

    private String estadoAlertaActual;
    private boolean alertaConfirmada;
    private int ultimaSecuenciaAlerta = -1;

    /** Recupera el estado al volver a la pantalla sin retener la actividad anterior. */
    public void vincularOyenteSesion(OyenteSesion oyente) {
        oyenteSesion = oyente;
        if (oyente == null) {
            return;
        }
        if (codigoActual != null) {
            oyente.onCodigoListo(codigoActual, qrActual);
        }
        if (estadoAlertaActual != null) oyente.onEstadoAlerta(estadoAlertaActual, alertaConfirmada);
        if (errorActual != null) {
            oyente.onError(errorActual);
        } else if (redPreparada) {
            oyente.onEstadoConexion(companerosConfirmados, vozConectada);
        }
    }

    private OyenteSesion registrarSesion() {
        estadoAlertaActual = null;
        ultimaSecuenciaAlerta = -1;
        int generacion = ++generacionSesion;
        rodadaSolicitada = true;
        vozConectada = false;
        redPreparada = false;
        companerosConfirmados = 0;
        codigoActual = null;
        qrActual = null;
        errorActual = null;
        return new OyenteSesion() {
            @Override
            public void onCodigoListo(String codigo, Bitmap qr) {
                if (generacion != generacionSesion) return;
                codigoActual = codigo;
                qrActual = qr;
                OyenteSesion destino = oyenteSesion;
                if (destino != null) destino.onCodigoListo(codigo, qr);
            }

            @Override
            public void onEstadoConexion(int cantidad, boolean cascoConectado) {
                if (generacion != generacionSesion) return;
                boolean cambio = !redPreparada || companerosConfirmados != cantidad || vozConectada != cascoConectado;
                redPreparada = true;
                companerosConfirmados = cantidad;
                vozConectada = cascoConectado;
                OyenteSesion destino = oyenteSesion;
                if (destino != null) destino.onEstadoConexion(cantidad, cascoConectado);
                if (cambio) actualizarNotificacion(describirConexion(cantidad, cascoConectado));
            }

            @Override
            public void onError(String mensaje) {
                principal.post(() -> {
                    if (generacion != generacionSesion) return;
                    detenerTodo();
                    errorActual = mensaje;
                    // El fallo también debe ser visible si la actividad está en segundo plano.
                    getSystemService(NotificationManager.class).notify(ID_NOTIFICACION,
                            construirNotificacion(mensaje, false));
                    OyenteSesion destino = oyenteSesion;
                    if (destino != null) destino.onError(mensaje);
                });
            }
        };
    }

    private volatile OyenteSesion eventosSesion;

    public class EnlaceLocal extends Binder {
        public ServicioRodada obtenerServicio() {
            return ServicioRodada.this;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        gestorIntercom = new GestorIntercom(this);
        bucleAudio = new BucleAudioCasco();
        anunciadorVoz = new AnunciadorVoz();
        anunciadorVoz.iniciar(this);
        crearCanalNotificacion();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String accion = intent != null ? intent.getAction() : null;
        if (ACCION_DETENER.equals(accion)) {
            detenerTodo();
            return START_NOT_STICKY;
        }

        iniciarComoPrimerPlano();

        if (ACCION_INICIAR.equals(accion)) {
            bucleSolicitado = true;
            gestorIntercom.conectar(new GestorIntercom.OyenteEstadoCasco() {
                @Override
                public void onCascoConectado(AudioDeviceInfo dispositivo) {
                    bucleAudio.iniciar();
                    actualizarNotificacion(getString(R.string.estado_activo));
                }

                @Override
                public void onCascoDesconectado() {
                    bucleAudio.detener();
                    actualizarNotificacion(getString(R.string.estado_inactivo));
                }
            });
        }
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        // No se pasa a primer plano aquí: todavía podría no haber permiso de micrófono,
        // y FOREGROUND_SERVICE_TYPE_MICROPHONE exige tenerlo concedido antes de arrancar.
        return enlaceLocal;
    }

    @Override
    public void onDestroy() {
        bucleAudio.detener();
        gestorIntercom.desconectar();
        salirDeRodada();
        anunciadorVoz.detener();
        super.onDestroy();
    }

    // --- Día 3: crear o unirse a una rodada con voz por red ---

    public void crearRodada(Rol rol, OyenteSesion oyente) {
        iniciarComoPrimerPlano();
        if (oyente != null) this.oyenteSesion = oyente;
        OyenteSesion eventos = registrarSesion();
        eventosSesion = eventos;
        anfitrionRodada = new AnfitrionRodada(this);
        anfitrionRodada.iniciar(new AnfitrionRodada.OyenteAnfitrion() {
            @Override
            public void onHotspotListo(String ssid, String contrasena, DireccionRed direccion) {
                if (eventos != eventosSesion) return;
                int idRodadaGenerado = new Random().nextInt(Integer.MAX_VALUE);
                String claveGenerada = UUID.randomUUID().toString();
                CodigoRodada codigo = new CodigoRodada(idRodadaGenerado, ssid, contrasena, claveGenerada);

                if (!iniciarSesionDeVoz(idRodadaGenerado, claveGenerada, rol, eventos, null, direccion)) return;

                Bitmap qr = new GeneradorQrRodada().generar(codigo.aTexto(), 600);
                eventos.onCodigoListo(codigo.aTexto(), qr);
            }

            @Override
            public void onHotspotFallo(int motivo) {
                Log.e(ETIQUETA, "Fallo al crear el hotspot: " + motivo);
                if (hayWifiConectadoAOtraRed()) {
                    eventos.onError(getString(R.string.error_hotspot_wifi_conectado));
                } else {
                    eventos.onError(getString(R.string.error_hotspot));
                }
            }

            @Override
            public void onHotspotDetenido() {
                eventos.onError(getString(R.string.error_red_desconectada));
            }

            @Override
            public void onError(Exception error) {
                Log.e(ETIQUETA, "No se pudo preparar la interfaz del hotspot", error);
                eventos.onError(getString(R.string.error_interfaz_hotspot));
            }
        });
    }

    public void unirseRodada(String codigoTexto, Rol rol, OyenteSesion oyente) {
        iniciarComoPrimerPlano();
        if (oyente != null) this.oyenteSesion = oyente;
        OyenteSesion eventos = registrarSesion();
        eventosSesion = eventos;
        CodigoRodada codigo = CodigoRodada.desdeTexto(codigoTexto);
        if (codigo == null) {
            eventos.onError(getString(R.string.error_codigo_invalido));
            return;
        }

        clienteRodada = new ClienteRodada(this);
        clienteRodada.unirse(codigo.ssid, codigo.contrasena, new ClienteRodada.OyenteCliente() {
            @Override
            public void onConectado(Network red, DireccionRed direccion) {
                if (eventos != eventosSesion) return;
                iniciarSesionDeVoz(codigo.idRodada, codigo.claveRodada, rol, eventos, red, direccion);
            }

            @Override
            public void onNoDisponible() {
                eventos.onError(getString(R.string.error_union_rodada));
            }

            @Override
            public void onDesconectado() {
                eventos.onError(getString(R.string.error_red_desconectada));
            }

            @Override
            public void onError(Exception error) {
                Log.e(ETIQUETA, "No se pudo solicitar la red Wi-Fi", error);
                eventos.onError(getString(R.string.error_union_rodada));
            }
        });
    }

    public void salirDeRodada() {
        estadoAlertaActual = null;
        ultimaSecuenciaAlerta = -1;
        generacionSesion++;
        eventosSesion = null;
        rodadaSolicitada = false;
        vozConectada = false;
        redPreparada = false;
        companerosConfirmados = 0;
        codigoActual = null;
        qrActual = null;
        errorActual = null;
        if (capturadorVoz != null) {
            capturadorVoz.detener();
            capturadorVoz = null;
        }
        if (metricasRodada != null) {
            metricasRodada.detener();
            metricasRodada = null;
        }
        if (gestorAlertas != null) {
            gestorAlertas.detener();
            gestorAlertas = null;
        }
        if (redRodada != null) {
            redRodada.detener();
            redRodada = null;
        }
        synchronized (reproductoresPorEmisor) {
            for (ReproductorVoz reproductor : reproductoresPorEmisor.values()) {
                reproductor.detener();
            }
            reproductoresPorEmisor.clear();
        }
        if (anfitrionRodada != null) {
            anfitrionRodada.detener();
            anfitrionRodada = null;
        }
        if (clienteRodada != null) {
            clienteRodada.salir();
            clienteRodada = null;
        }
    }

    private boolean iniciarSesionDeVoz(int idRodada, String claveRodada, Rol rol, OyenteSesion eventos,
                                       Network redWifi, DireccionRed direccion) {
        int idPropio = new Random().nextInt(Integer.MAX_VALUE);
        InetAddress destinoBroadcast = direccion.broadcast();
        Log.i(ETIQUETA, "Red de rodada: interfaz=" + direccion.interfaz + " local="
                + direccion.local.getHostAddress() + "/" + direccion.prefijo
                + " broadcast=" + destinoBroadcast.getHostAddress());
        try {
            redRodada = new RedRodada(idRodada, idPropio, claveRodada, new RedRodada.OyenteRed() {
                @Override
                public void onTramaVozLista(int idEmisor, FormatoPaquete.Canal canal, byte[] datosOpus) {
                    synchronized (reproductoresPorEmisor) {
                        if (eventos != eventosSesion) return;
                        ReproductorVoz reproductor = reproductoresPorEmisor.computeIfAbsent(
                                idEmisor, id -> new ReproductorVoz());
                        if (canal == FormatoPaquete.Canal.STAFF) {
                            detectorStaff.marcarActividad();
                            reproductor.setVolumen(1f);
                        } else {
                            reproductor.setVolumen(detectorStaff.activo() ? VOLUMEN_ATENUADO : 1f);
                        }
                        reproductor.reproducirTramaOpus(datosOpus);
                    }
                }

                @Override
                public void onPaqueteControl(FormatoPaquete paquete) {
                    if (eventos != eventosSesion) return;
                    MetricasRodada metricas = metricasRodada;
                    GestorAlertas alertas = gestorAlertas;
                    if (metricas != null) metricas.onPaqueteControl(paquete);
                    if (alertas != null) alertas.onPaquete(paquete);
                }

                @Override
                public void onErrorRed(IOException error) {
                    Log.e(ETIQUETA, "Sesión detenida por fallo de transporte", error);
                    eventos.onError(getString(R.string.error_transporte_rodada));
                }
            });
            redRodada.iniciar(redWifi, direccion.local);
        } catch (IOException error) {
            Log.e(ETIQUETA, "No se pudo abrir el socket de la rodada", error);
            eventos.onError(getString(R.string.error_red));
            return false;
        }

        eventos.onEstadoConexion(0, false);
        metricasRodada = new MetricasRodada(this, redRodada, idPropio, destinoBroadcast,
                cantidad -> principal.post(() -> {
                    if (eventos == eventosSesion) eventos.onEstadoConexion(cantidad, vozConectada);
                }));
        metricasRodada.iniciar();

        gestorAlertas = new GestorAlertas(redRodada, idPropio, destinoBroadcast, anunciadorVoz,
                alerta -> principal.post(() -> {
                    if (eventos == eventosSesion) actualizarNotificacion(
                            getString(R.string.notif_alerta_recibida, alerta.frase()));
                }), metricasRodada::participantesConfirmados, estado -> principal.post(() -> {
                    if (eventos != eventosSesion || estado.secuencia < ultimaSecuenciaAlerta) return;
                    ultimaSecuenciaAlerta = estado.secuencia;
                    alertaConfirmada = estado.confirmadoPorTodos();
                    int texto = estado.total == 0 ? R.string.alerta_sin_participantes
                            : alertaConfirmada ? R.string.alerta_confirmada
                            : estado.terminado ? R.string.alerta_sin_confirmar : R.string.alerta_confirmando;
                    estadoAlertaActual = getString(texto, estado.alerta.frase(), estado.recibidos, estado.total);
                    if (oyenteSesion != null) oyenteSesion.onEstadoAlerta(estadoAlertaActual, alertaConfirmada);
                }));

        capturadorVoz = new CapturadorVoz();
        RedRodada transporte = redRodada;
        gestorIntercom.conectar(new GestorIntercom.OyenteEstadoCasco() {
            @Override
            public void onCascoConectado(AudioDeviceInfo dispositivo) {
                if (eventos != eventosSesion) return;
                capturadorVoz.iniciar(datosOpus ->
                        transporte.enviarVoz(datosOpus, rol.canal(), destinoBroadcast));
                eventos.onEstadoConexion(companerosConfirmados, dispositivo != null);
            }

            @Override
            public void onCascoDesconectado() {
                if (eventos != eventosSesion) return;
                if (capturadorVoz != null) capturadorVoz.detener();
                eventos.onEstadoConexion(companerosConfirmados, false);
            }
        });
        return true;
    }

    /** Lo llama la pantalla cuando el usuario toca una alerta de un toque. */
    public void enviarAlerta(Alerta alerta) {
        if (gestorAlertas != null) {
            gestorAlertas.enviar(alerta);
        }
    }

    /**
     * Algunos teléfonos (varios Samsung incluidos) no pueden mantener una conexión Wi-Fi
     * cliente activa al mismo tiempo que un hotspot local: el fallo de LocalOnlyHotspot es
     * genérico (motivo 2) en ese caso, así que lo detectamos por separado para dar un mensaje útil.
     */
    private boolean hayWifiConectadoAOtraRed() {
        ConnectivityManager administradorConectividad = getSystemService(ConnectivityManager.class);
        Network redActiva = administradorConectividad.getActiveNetwork();
        if (redActiva == null) {
            return false;
        }
        NetworkCapabilities capacidades = administradorConectividad.getNetworkCapabilities(redActiva);
        return capacidades != null && capacidades.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
    }

    public String describirConexion(int cantidad, boolean cascoConectado) {
        String red = cantidad == 0 ? getString(R.string.estado_red_sin_confirmar)
                : getString(R.string.estado_red_confirmada, cantidad);
        return red + "\n" + getString(cascoConectado ? R.string.estado_casco_conectado : R.string.estado_casco_esperando);
    }

    // --- Ciclo de vida del foreground service, común a ambos modos ---

    private void iniciarComoPrimerPlano() {
        startForeground(
                ID_NOTIFICACION,
                construirNotificacion(getString(R.string.estado_inactivo)),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                        | ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
    }

    private void detenerTodo() {
        bucleSolicitado = false;
        bucleAudio.detener();
        gestorIntercom.desconectar();
        salirDeRodada();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void crearCanalNotificacion() {
        NotificationChannel canal = new NotificationChannel(
                ID_CANAL, getString(R.string.notificacion_titulo), NotificationManager.IMPORTANCE_LOW);
        NotificationManager administrador = getSystemService(NotificationManager.class);
        administrador.createNotificationChannel(canal);
    }

    private Notification construirNotificacion(String texto) {
        return construirNotificacion(texto, true);
    }

    private Notification construirNotificacion(String texto, boolean persistente) {
        return new NotificationCompat.Builder(this, ID_CANAL)
                .setContentTitle(getString(R.string.notificacion_titulo))
                .setContentText(texto)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(texto))
                .setSmallIcon(R.mipmap.ic_launcher)
                .setOngoing(persistente)
                .build();
    }

    private void actualizarNotificacion(String texto) {
        NotificationManager administrador = getSystemService(NotificationManager.class);
        administrador.notify(ID_NOTIFICACION, construirNotificacion(texto));
    }
}
