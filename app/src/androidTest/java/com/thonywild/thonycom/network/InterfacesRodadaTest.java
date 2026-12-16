package com.thonywild.thonycom.network;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.LinkProperties;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class InterfacesRodadaTest {
    @Test public void listaInterfacesDelTelefonoSinFallar() throws Exception {
        assertNotNull(InterfacesRodada.listar());
    }

    @Test public void usaSoloLaInterfazDeLaRedSolicitada() throws Exception {
        ConnectivityManager conectividad = InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getSystemService(ConnectivityManager.class);
        LinkProperties propiedades = null;
        for (Network red : conectividad.getAllNetworks()) {
            NetworkCapabilities capacidades = conectividad.getNetworkCapabilities(red);
            if (capacidades != null && capacidades.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                propiedades = conectividad.getLinkProperties(red);
                break;
            }
        }
        org.junit.Assume.assumeNotNull(propiedades);
        DireccionRed direccion = InterfacesRodada.deEnlace(propiedades);
        assertNotNull(direccion);
        assertEquals(propiedades.getInterfaceName(), direccion.interfaz);
        assertTrue(propiedades.getLinkAddresses().stream().anyMatch(
                enlace -> enlace.getAddress().equals(direccion.local) && enlace.getPrefixLength() == direccion.prefijo));
    }

    @Test public void esperaLaDireccionIpv4EnVezDeUsarOtraRed() throws Exception {
        LinkProperties propiedades = new LinkProperties();
        propiedades.setInterfaceName("wlan1");
        assertNull(InterfacesRodada.deEnlace(propiedades));
    }

    @Test public void elPaqueteIncluyeLosPermisosDeConexionYRedLocal() throws Exception {
        Context contexto = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(PackageManager.PERMISSION_GRANTED,
                contexto.checkSelfPermission(Manifest.permission.CHANGE_NETWORK_STATE));
        String[] permisos = contexto.getPackageManager().getPackageInfo(
                contexto.getPackageName(), PackageManager.GET_PERMISSIONS).requestedPermissions;
        assertTrue(java.util.Arrays.asList(permisos).contains(Manifest.permission.ACCESS_LOCAL_NETWORK));
        // El runner se instala con -g; en uso normal la actividad debe obtener este permiso.
        if (Build.VERSION.SDK_INT >= 37) assertEquals(PackageManager.PERMISSION_GRANTED,
                contexto.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK));
    }
}
