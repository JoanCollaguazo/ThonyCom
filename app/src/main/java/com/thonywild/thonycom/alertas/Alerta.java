package com.thonywild.thonycom.alertas;

/** Las cinco alertas de un toque del MVP; el orden define el byte que viaja por la red. */
public enum Alerta {
    SE_QUEDO_UNA_MOTO("Se quedó una moto"),
    PARE("Pare"),
    BACHE("Bache"),
    GASOLINA("Gasolina"),
    VIA_LIBRE("Vía libre");

    private final String frase;

    Alerta(String frase) {
        this.frase = frase;
    }

    /** Lo que se anuncia por voz en el casco al recibirla. */
    public String frase() {
        return frase;
    }
}
