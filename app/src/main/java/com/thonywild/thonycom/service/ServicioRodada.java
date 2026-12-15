package com.thonywild.thonycom.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioDeviceInfo;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.thonywild.thonycom.R;
import com.thonywild.thonycom.audio.BucleAudioCasco;
import com.thonywild.thonycom.bluetooth.GestorIntercom;

public class ServicioRodada extends Service {

    public static final String ACCION_INICIAR = "com.thonywild.thonycom.ACCION_INICIAR";
    public static final String ACCION_DETENER = "com.thonywild.thonycom.ACCION_DETENER";

    private static final String ID_CANAL = "canal_rodada";
    private static final int ID_NOTIFICACION = 1;

    private GestorIntercom gestorIntercom;
    private BucleAudioCasco bucleAudio;

    @Override
    public void onCreate() {
        super.onCreate();
        gestorIntercom = new GestorIntercom(this);
        bucleAudio = new BucleAudioCasco();
        crearCanalNotificacion();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String accion = intent != null ? intent.getAction() : null;
        if (ACCION_DETENER.equals(accion)) {
            detenerTodo();
            return START_NOT_STICKY;
        }

        startForeground(
                ID_NOTIFICACION,
                construirNotificacion(getString(R.string.estado_inactivo)),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                        | ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);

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
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        bucleAudio.detener();
        gestorIntercom.desconectar();
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void detenerTodo() {
        bucleAudio.detener();
        gestorIntercom.desconectar();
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
        return new NotificationCompat.Builder(this, ID_CANAL)
                .setContentTitle(getString(R.string.notificacion_titulo))
                .setContentText(texto)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setOngoing(true)
                .build();
    }

    private void actualizarNotificacion(String texto) {
        NotificationManager administrador = getSystemService(NotificationManager.class);
        administrador.notify(ID_NOTIFICACION, construirNotificacion(texto));
    }
}
