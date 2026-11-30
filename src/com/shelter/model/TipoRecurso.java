package com.shelter.model;

public enum TipoRecurso {
    AGUA(true, "Agua potable", "litros"),
    ALIMENTO(true, "Alimento", "unidades"),
    MEDICINA(true, "Medicina", "unidades"),
    ABRIGO(false, "Abrigo", "unidades"),
    HIGIENE(false, "Higiene", "unidades");

    private final boolean critico;
    private final String nombreInventarioInicial;
    private final String unidadInventarioInicial;

    TipoRecurso(boolean critico, String nombreInventarioInicial, String unidadInventarioInicial) {
        this.critico = critico;
        this.nombreInventarioInicial = nombreInventarioInicial;
        this.unidadInventarioInicial = unidadInventarioInicial;
    }

    // AGUA, ALIMENTO y MEDICINA son recursos críticos
    public boolean esCritico() {
        return critico;
    }

    public String getNombreInventarioInicial() {
        return nombreInventarioInicial;
    }

    public String getUnidadInventarioInicial() {
        return unidadInventarioInicial;
    }
}
