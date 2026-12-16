package com.thonywild.thonycom.network;

/** El rol decide el canal: el staff (líder, correcaminos, barredor) habla por STAFF. */
public enum Rol {
    RODADOR(FormatoPaquete.Canal.GENERAL),
    COPILOTO(FormatoPaquete.Canal.GENERAL),
    LIDER(FormatoPaquete.Canal.STAFF),
    CORRECAMINOS(FormatoPaquete.Canal.STAFF),
    BARREDOR(FormatoPaquete.Canal.STAFF);

    private final FormatoPaquete.Canal canal;

    Rol(FormatoPaquete.Canal canal) {
        this.canal = canal;
    }

    public FormatoPaquete.Canal canal() {
        return canal;
    }
}
