package com.thonywild.thonycom.alertas;

import com.thonywild.thonycom.audio.AnunciadorVoz;
import com.thonywild.thonycom.network.FormatoPaquete;
import com.thonywild.thonycom.network.RedRodada;
import java.net.InetAddress;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Un único hilo serializa envíos, ACK y reintentos; cada participante confirma por separado. */
public class GestorAlertas {
    public interface OyenteAlertaRecibida { void onAlertaRecibida(Alerta alerta); }

    interface Transporte {
        int reservarSecuencia();
        void enviar(byte alerta, int secuencia);
        void confirmar(byte[] payload);
    }

    private static final int INTENTOS_MAXIMOS = 3;
    private static final int MAX_RECIBIDAS = 2048;
    private final Transporte transporte;
    private final int idPropio;
    private final Supplier<Set<Integer>> participantes;
    private final Consumer<String> anunciar;
    private final OyenteAlertaRecibida oyente;
    private final Consumer<EstadoEnvioAlerta> estado;
    private final ScheduledExecutorService ejecutor;
    private final long esperaMs;
    private final Map<Integer, Pendiente> pendientes = new HashMap<>();
    private final LinkedHashMap<Long, Boolean> recibidas = new LinkedHashMap<>();
    private volatile boolean detenido;

    private static final class Pendiente {
        final Alerta alerta;
        final Set<Integer> esperados;
        final Set<Integer> confirmados = new HashSet<>();
        ScheduledFuture<?> reintento;
        Pendiente(Alerta alerta, Set<Integer> esperados) {
            this.alerta = alerta;
            this.esperados = esperados;
        }
        boolean completa() { return !esperados.isEmpty() && confirmados.containsAll(esperados); }
    }

    public GestorAlertas(RedRodada red, int idPropio, InetAddress destino, AnunciadorVoz anunciador,
                         OyenteAlertaRecibida oyente, Supplier<Set<Integer>> participantes,
                         Consumer<EstadoEnvioAlerta> estado) {
        this(new Transporte() {
            public int reservarSecuencia() { return red.reservarSecuenciaAlerta(); }
            public void enviar(byte alerta, int secuencia) { red.reenviarAlerta(alerta, destino, secuencia); }
            public void confirmar(byte[] payload) { red.enviarControl(payload, destino); }
        }, idPropio, anunciador::anunciar, oyente, participantes, estado,
                Executors.newSingleThreadScheduledExecutor(), 400);
    }

    GestorAlertas(Transporte transporte, int idPropio, Consumer<String> anunciar,
                 OyenteAlertaRecibida oyente, Supplier<Set<Integer>> participantes,
                 Consumer<EstadoEnvioAlerta> estado, ScheduledExecutorService ejecutor, long esperaMs) {
        this.transporte = transporte;
        this.idPropio = idPropio;
        this.anunciar = anunciar;
        this.oyente = oyente;
        this.participantes = participantes;
        this.estado = estado;
        this.ejecutor = ejecutor;
        this.esperaMs = esperaMs;
    }

    public void enviar(Alerta alerta) {
        if (detenido) return;
        // Fijar el grupo al pulsar: un desconectado sigue pendiente; los que entran después no cuentan.
        Set<Integer> esperados = new HashSet<>(participantes.get());
        esperados.remove(idPropio);
        ejecutar(() -> {
            int secuencia = transporte.reservarSecuencia();
            Pendiente pendiente = new Pendiente(alerta, esperados);
            pendientes.put(secuencia, pendiente); // Antes del primer datagrama, incluso con ACK inmediato.
            publicar(secuencia, pendiente, false);
            enviarIntento(secuencia, pendiente, 1);
        });
    }

    private void enviarIntento(int secuencia, Pendiente pendiente, int intento) {
        if (detenido) return;
        transporte.enviar((byte) pendiente.alerta.ordinal(), secuencia);
        if (detenido) return;
        try {
            pendiente.reintento = ejecutor.schedule(() -> {
                if (detenido || !pendientes.containsKey(secuencia)) return;
                if (intento >= INTENTOS_MAXIMOS) {
                    pendientes.remove(secuencia);
                    publicar(secuencia, pendiente, true);
                } else {
                    enviarIntento(secuencia, pendiente, intento + 1);
                }
            }, esperaMs, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException error) {
            if (!detenido) throw error;
        }
    }

    public void onPaquete(FormatoPaquete paquete) {
        if (paquete.tipo == FormatoPaquete.Tipo.ALERTA) {
            ejecutar(() -> recibir(paquete));
        } else if (paquete.tipo == FormatoPaquete.Tipo.CONTROL
                && ConfirmacionAlerta.esConfirmacionAlerta(paquete.payload)) {
            ejecutar(() -> confirmar(paquete));
        }
    }

    private void recibir(FormatoPaquete paquete) {
        if (paquete.idEmisor == idPropio || paquete.payload.length != 1) return;
        int indice = paquete.payload[0] & 0xff;
        if (indice >= Alerta.values().length) return;
        // Confirmar también cada repetición: el primer ACK puede haberse perdido.
        transporte.confirmar(ConfirmacionAlerta.serializar(paquete.idEmisor, paquete.numeroSecuencia));
        long clave = ((long) paquete.idEmisor << 32) | (paquete.numeroSecuencia & 0xffffffffL);
        if (recibidas.put(clave, Boolean.TRUE) != null) return;
        if (recibidas.size() > MAX_RECIBIDAS) recibidas.remove(recibidas.keySet().iterator().next());
        Alerta alerta = Alerta.values()[indice];
        oyente.onAlertaRecibida(alerta);
        anunciar.accept(alerta.frase());
    }

    private void confirmar(FormatoPaquete paquete) {
        if (ConfirmacionAlerta.idEmisorOriginal(paquete.payload) != idPropio) return;
        int secuencia = ConfirmacionAlerta.numeroSecuenciaOriginal(paquete.payload);
        Pendiente pendiente = pendientes.get(secuencia);
        if (pendiente == null || !pendiente.esperados.contains(paquete.idEmisor)
                || !pendiente.confirmados.add(paquete.idEmisor)) return;
        boolean completa = pendiente.completa();
        if (completa) {
            pendientes.remove(secuencia);
            if (pendiente.reintento != null) pendiente.reintento.cancel(false);
        }
        publicar(secuencia, pendiente, completa);
    }

    private void publicar(int secuencia, Pendiente pendiente, boolean terminado) {
        if (!detenido) estado.accept(new EstadoEnvioAlerta(pendiente.alerta, secuencia,
                pendiente.confirmados.size(), pendiente.esperados.size(), terminado));
    }

    private void ejecutar(Runnable tarea) {
        if (detenido) return;
        try {
            ejecutor.execute(() -> { if (!detenido) tarea.run(); });
        } catch (RejectedExecutionException error) {
            if (!detenido) throw error;
        }
    }

    public void detener() {
        detenido = true;
        ejecutor.shutdownNow();
    }
}
