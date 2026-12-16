package com.thonywild.thonycom.bluetooth;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;

public class GestorIntercom {

    public interface OyenteEstadoCasco {
        void onCascoConectado(AudioDeviceInfo dispositivo);
        void onCascoDesconectado();
    }

    private final Context contexto;
    private final AudioManager administradorAudio;
    private OyenteEstadoCasco oyente;
    private BroadcastReceiver receptorEstadoSco;

    public GestorIntercom(Context contexto) {
        this.contexto = contexto.getApplicationContext();
        this.administradorAudio = this.contexto.getSystemService(AudioManager.class);
    }

    @SuppressLint("MissingPermission")
    public void conectar(OyenteEstadoCasco oyente) {
        this.oyente = oyente;
        administradorAudio.setMode(AudioManager.MODE_IN_COMMUNICATION);
        registrarReceptorSco();
        // startBluetoothSco() abre el enlace HFP con el intercom; el resultado llega
        // de forma asíncrona por el broadcast ACTION_SCO_AUDIO_STATE_UPDATED.
        administradorAudio.startBluetoothSco();
        administradorAudio.setBluetoothScoOn(true);
    }

    public void desconectar() {
        administradorAudio.stopBluetoothSco();
        administradorAudio.setBluetoothScoOn(false);
        if (receptorEstadoSco != null) {
            contexto.unregisterReceiver(receptorEstadoSco);
            receptorEstadoSco = null;
        }
        administradorAudio.clearCommunicationDevice();
        administradorAudio.setMode(AudioManager.MODE_NORMAL);
        oyente = null;
    }

    private void registrarReceptorSco() {
        receptorEstadoSco = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                int estado = intent.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, -1);
                if (estado == AudioManager.SCO_AUDIO_STATE_CONNECTED) {
                    activarDispositivoCasco();
                } else if (estado == AudioManager.SCO_AUDIO_STATE_DISCONNECTED && oyente != null) {
                    oyente.onCascoDesconectado();
                }
            }
        };
        IntentFilter filtro = new IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            contexto.registerReceiver(receptorEstadoSco, filtro, Context.RECEIVER_NOT_EXPORTED);
        } else {
            contexto.registerReceiver(receptorEstadoSco, filtro);
        }
    }

    private void activarDispositivoCasco() {
        AudioDeviceInfo dispositivoCasco = null;
        for (AudioDeviceInfo dispositivo : administradorAudio.getAvailableCommunicationDevices()) {
            if (dispositivo.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) {
                dispositivoCasco = dispositivo;
                break;
            }
        }
        if (oyente != null) {
            if (dispositivoCasco != null && administradorAudio.setCommunicationDevice(dispositivoCasco)) {
                oyente.onCascoConectado(dispositivoCasco);
            } else {
                oyente.onCascoDesconectado();
            }
        }
    }
}
