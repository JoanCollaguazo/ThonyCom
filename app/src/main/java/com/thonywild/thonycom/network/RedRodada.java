package com.thonywild.thonycom.network;

import android.net.Network;
import android.util.Log;
import com.thonywild.thonycom.alertas.ConfirmacionAlerta;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Un socket UDP por rodada: cifra y envía voz, y descifra/ordena/entrega lo que llega. */
public class RedRodada {

    public interface OyenteRed {
        void onTramaVozLista(int idEmisor, FormatoPaquete.Canal canal, byte[] datosOpus);
        void onPaqueteControl(FormatoPaquete paquete);
        default void onErrorRed(IOException error) {}
    }

    private static final String ETIQUETA = "RedRodada";
    public static final int PUERTO_POR_DEFECTO = 45454;
    private static final int TAMANO_MAX_DATAGRAMA = 2048;
    private static final long PULSO_REPRODUCCION_MS = 20; // mismo tamaño que una trama Opus

    private final int idRodada;
    private final int idPropio;
    private final int puertoEscucha;
    private final CifradorRodada cifrador;
    private final OyenteRed oyente;

    private DatagramSocket socket;
    private DatagramSocket socketEnvio;
    private Thread hiloReceptor;
    private ScheduledExecutorService reproduccion;
    private volatile boolean activo;
    private final AtomicInteger siguienteSecuencia = new AtomicInteger();
    private final AtomicBoolean errorNotificado = new AtomicBoolean();

    private final Map<Integer, BuferJitter> buferesPorEmisor = new ConcurrentHashMap<>();
    private final Map<Integer, FormatoPaquete.Canal> canalPorEmisor = new ConcurrentHashMap<>();
    private final Map<Integer, SeguimientoSecuencias> secuenciasPorEmisor = new ConcurrentHashMap<>();

    public RedRodada(int idRodada, int idPropio, String claveRodada, OyenteRed oyente) {
        this(idRodada, idPropio, claveRodada, oyente, PUERTO_POR_DEFECTO);
    }

    /** El puerto de escucha es ajustable solo para poder correr dos instancias en la misma máquina en pruebas. */
    public RedRodada(int idRodada, int idPropio, String claveRodada, OyenteRed oyente, int puertoEscucha) {
        this.idRodada = idRodada;
        this.idPropio = idPropio;
        this.cifrador = new CifradorRodada(claveRodada);
        this.oyente = oyente;
        this.puertoEscucha = puertoEscucha;
    }

    public void iniciar() throws IOException {
        iniciar(null, null);
    }

    public void iniciar(Network redWifi, InetAddress direccionLocal) throws IOException {
        try {
            socket = new DatagramSocket(null);
            if (redWifi != null) redWifi.bindSocket(socket);
            // Escuchar en wildcard permite recibir paquetes dirigidos al broadcast de la subred.
            socket.bind(new InetSocketAddress(puertoEscucha));
            socket.setBroadcast(true);
            if (direccionLocal == null) {
                socketEnvio = socket; // Pruebas locales sin una interfaz Android.
            } else {
                socketEnvio = new DatagramSocket(null);
                if (redWifi != null) redWifi.bindSocket(socketEnvio);
                // El emisor separado fija la IP de origen sin perder la recepción de broadcast.
                socketEnvio.bind(new InetSocketAddress(direccionLocal, 0));
                socketEnvio.setBroadcast(true);
            }
            activo = true;
            hiloReceptor = new Thread(this::escuchar, "red-rodada-receptor");
            hiloReceptor.start();
            reproduccion = Executors.newSingleThreadScheduledExecutor();
            reproduccion.scheduleAtFixedRate(
                    this::pulsoDeReproduccion, PULSO_REPRODUCCION_MS, PULSO_REPRODUCCION_MS, TimeUnit.MILLISECONDS);
        } catch (IOException | SecurityException error) {
            detener();
            throw new IOException("No se pudo abrir UDP en la red de la rodada", error);
        }
    }

    public void detener() {
        activo = false;
        if (socket != null) {
            socket.close();
        }
        if (socketEnvio != null) socketEnvio.close();
        if (hiloReceptor != null) {
            hiloReceptor.interrupt();
            hiloReceptor = null;
        }
        if (reproduccion != null) {
            reproduccion.shutdownNow();
            reproduccion = null;
        }
    }

    /**
     * Un pulso fijo cada 20 ms, en vez de depender de que llegue un paquete nuevo: así una
     * trama no se queda esperando indefinidamente a que el emisor vuelva a hablar (ver BuferJitter).
     */
    private void pulsoDeReproduccion() {
        if (!activo) return;
        for (Map.Entry<Integer, BuferJitter> entrada : buferesPorEmisor.entrySet()) {
            TramaEntregada trama = entrada.getValue().siguiente();
            if (trama.estado == TramaEntregada.Estado.NADA) {
                continue;
            }
            int idEmisor = entrada.getKey();
            FormatoPaquete.Canal canal = canalPorEmisor.getOrDefault(idEmisor, FormatoPaquete.Canal.GENERAL);
            // trama.datos es null cuando el estado es PERDIDA: el decodificador Opus lo toma como
            // una señal para aplicar su propio PLC en vez de cortar la voz.
            oyente.onTramaVozLista(idEmisor, canal, trama.datos);
        }
    }

    /** Todos en la rodada escuchan en el mismo puerto bien conocido, así que se envía ahí. */
    public void enviarVoz(byte[] datosOpus, FormatoPaquete.Canal canal, InetAddress destino) {
        enviarVoz(datosOpus, canal, destino, PUERTO_POR_DEFECTO);
    }

    public void enviarVoz(byte[] datosOpus, FormatoPaquete.Canal canal, InetAddress destino, int puertoDestino) {
        enviar(FormatoPaquete.Tipo.VOZ, canal, datosOpus, destino, puertoDestino);
    }

    /** Ping/pong/ubicación de las métricas viajan como CONTROL, por el canal general. */
    public void enviarControl(byte[] payload, InetAddress destino) {
        enviar(FormatoPaquete.Tipo.CONTROL, FormatoPaquete.Canal.GENERAL, payload, destino, PUERTO_POR_DEFECTO);
    }

    /** Primer envío de una alerta; el número de secuencia sirve para reenviarla igual si no la confirman. */
    public int enviarAlerta(byte idAlerta, InetAddress destino) {
        int secuencia = reservarSecuenciaAlerta();
        enviarConSecuencia(FormatoPaquete.Tipo.ALERTA, FormatoPaquete.Canal.GENERAL,
                new byte[]{idAlerta}, destino, PUERTO_POR_DEFECTO, secuencia);
        return secuencia;
    }

    public int reservarSecuenciaAlerta() { return siguienteSecuencia.getAndIncrement(); }

    /** Conserva la secuencia: el receptor vuelve a confirmar sin repetir el anuncio. */
    public void reenviarAlerta(byte idAlerta, InetAddress destino, int secuencia) {
        enviarConSecuencia(FormatoPaquete.Tipo.ALERTA, FormatoPaquete.Canal.GENERAL,
                new byte[]{idAlerta}, destino, PUERTO_POR_DEFECTO, secuencia);
    }

    private void enviar(FormatoPaquete.Tipo tipo, FormatoPaquete.Canal canal,
                         byte[] payload, InetAddress destino, int puertoDestino) {
        // Un solo contador de secuencia por emisor para voz, control y alertas: así la pérdida
        // estimada (ver perdidaPorcentaje) cuenta huecos reales, sin importar el tipo de paquete.
        enviarConSecuencia(tipo, canal, payload, destino, puertoDestino, siguienteSecuencia.getAndIncrement());
    }

    private void enviarConSecuencia(FormatoPaquete.Tipo tipo, FormatoPaquete.Canal canal, byte[] payload,
                                     InetAddress destino, int puertoDestino, int secuencia) {
        if (destino == null) {
            return;
        }
        FormatoPaquete paquete = new FormatoPaquete(
                idRodada, idPropio, secuencia, System.currentTimeMillis(), tipo, canal, 1, payload);
        enviarPaquete(paquete, destino, puertoDestino);
    }

    /**
     * Porcentaje de huecos en la secuencia de ese emisor, entre la primera y la última que
     * ESTE receptor vio (no desde la secuencia 0): si alguien se une a mitad de la rodada,
     * los paquetes de antes de unirse no cuentan como pérdida suya.
     */
    public double perdidaPorcentaje(int idEmisor) {
        SeguimientoSecuencias seguimiento = secuenciasPorEmisor.get(idEmisor);
        return seguimiento == null ? Double.NaN : seguimiento.perdidaPorcentaje();
    }

    public java.util.Set<Integer> emisoresConocidos() {
        return secuenciasPorEmisor.keySet();
    }

    private void enviarPaquete(FormatoPaquete paquete, InetAddress destino, int puertoDestino) {
        if (!activo) return;
        try {
            byte[] cifrado = cifrador.cifrar(paquete.aBytes());
            DatagramPacket datagrama = new DatagramPacket(cifrado, cifrado.length, destino, puertoDestino);
            socketEnvio.send(datagrama);
        } catch (IOException | SecurityException error) {
            informarError(new IOException("No se pudo enviar a " + destino.getHostAddress()
                    + ":" + puertoDestino, error));
        }
    }

    private void escuchar() {
        byte[] bufer = new byte[TAMANO_MAX_DATAGRAMA];
        DatagramPacket datagrama = new DatagramPacket(bufer, bufer.length);
        while (activo) {
            try {
                datagrama.setLength(bufer.length);
                socket.receive(datagrama);
                procesarDatagrama(bufer, datagrama.getLength());
            } catch (IOException | SecurityException error) {
                informarError(new IOException("No se pudo recibir por UDP", error));
            }
        }
    }

    private void informarError(IOException error) {
        if (!activo || !errorNotificado.compareAndSet(false, true)) return;
        Log.e(ETIQUETA, "Fallo del transporte de la rodada", error);
        detener();
        oyente.onErrorRed(error);
    }

    private void procesarDatagrama(byte[] datos, int longitud) {
        byte[] cifradoCopia = new byte[longitud];
        System.arraycopy(datos, 0, cifradoCopia, 0, longitud);
        byte[] claros = cifrador.descifrar(cifradoCopia);
        if (claros == null) {
            return; // de otra rodada (otra clave) o corrupto
        }
        FormatoPaquete paquete = FormatoPaquete.desdeBytes(claros, claros.length);
        if (paquete == null || paquete.idRodada != idRodada || paquete.idEmisor == idPropio) {
            return;
        }

        secuenciasPorEmisor.computeIfAbsent(paquete.idEmisor, id -> new SeguimientoSecuencias())
                .registrar(paquete.numeroSecuencia);

        if (paquete.tipo != FormatoPaquete.Tipo.VOZ) {
            BuferJitter buffer = buferesPorEmisor.get(paquete.idEmisor);
            if (buffer != null) buffer.registrarNoVoz(paquete.numeroSecuencia);
        }
        // Las alertas y ACK pueden llegar después de un ping más reciente. Su deduplicación
        // corresponde al gestor de alertas, que además debe confirmar cada retransmisión.
        if (paquete.tipo == FormatoPaquete.Tipo.ALERTA || (paquete.tipo == FormatoPaquete.Tipo.CONTROL
                && ConfirmacionAlerta.esConfirmacionAlerta(paquete.payload))) {
            oyente.onPaqueteControl(paquete);
            return;
        }
        if (paquete.tipo == FormatoPaquete.Tipo.VOZ) {
            // Solo se guarda acá: quien la saca es el pulso de reproducción (ver pulsoDeReproduccion),
            // no la llegada del paquete, para no depender de que el emisor siga mandando tramas.
            canalPorEmisor.put(paquete.idEmisor, paquete.canal);
            BuferJitter buffer = buferesPorEmisor.computeIfAbsent(paquete.idEmisor, id -> new BuferJitter());
            buffer.agregar(paquete.numeroSecuencia, paquete.payload);
        } else {
            oyente.onPaqueteControl(paquete);
        }
    }
}
