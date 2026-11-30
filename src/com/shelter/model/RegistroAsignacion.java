package com.shelter.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Constancia de una entrega de recurso a un damnificado. Sus datos son inmutables: una
 * constancia no se modifica después de emitida.
 *
 * El id es la llave de la fila en la tabla registro_asignacion de MySQL: vale 0 mientras la
 * constancia no se guardó y la base de datos lo asigna una única vez al insertarla.
 */
public class RegistroAsignacion {
    private long id;
    private final String idAlbergue;
    private final String idDamnificado;
    private final String dni;
    private final String nombreDamnificado;
    private final String recurso;
    private final String unidad;
    private final double cantidad;
    private final LocalDateTime fechaHora;
    private final int diasCobertura;

    // Entrega nueva: la fecha y hora son las del momento
    public RegistroAsignacion(String idAlbergue, String idDamnificado, String dni, String nombreDamnificado,
                              String recurso, String unidad, double cantidad) {
        this(idAlbergue, idDamnificado, dni, nombreDamnificado, recurso, unidad, cantidad, LocalDateTime.now(), 1);
    }

    public RegistroAsignacion(String idAlbergue, String idDamnificado, String dni, String nombreDamnificado,
                              String recurso, String unidad, double cantidad, LocalDateTime fechaHora) {
        this(idAlbergue, idDamnificado, dni, nombreDamnificado, recurso, unidad, cantidad, fechaHora, 1);
    }

    public RegistroAsignacion(String idAlbergue, String idDamnificado, String dni, String nombreDamnificado,
                              String recurso, String unidad, double cantidad, LocalDateTime fechaHora,
                              int diasCobertura) {
        if (diasCobertura <= 0) {
            throw new IllegalArgumentException("La cobertura debe ser de al menos un día.");
        }
        this.idAlbergue = idAlbergue;
        this.idDamnificado = idDamnificado;
        this.dni = dni;
        this.nombreDamnificado = nombreDamnificado;
        this.recurso = recurso;
        this.unidad = unidad;
        this.cantidad = cantidad;
        this.fechaHora = fechaHora;
        this.diasCobertura = diasCobertura;
    }

    /** Llave en la base de datos (0 = todavía no se guardó). */
    public long getId() { return id; }

    /** La base de datos asigna el id al insertar la constancia; solo puede hacerse una vez. */
    public void setId(long id) {
        if (this.id != 0) {
            throw new IllegalStateException("La constancia ya tiene id " + this.id + ".");
        }
        if (id <= 0) {
            throw new IllegalArgumentException("El id de la constancia debe ser positivo.");
        }
        this.id = id;
    }

    // Getters
    public String getIdAlbergue() { return idAlbergue; }
    public String getDni() { return dni; }
    public String getIdDamnificado() { return idDamnificado; }
    public String getNombreDamnificado() { return nombreDamnificado; }
    public String getRecurso() { return recurso; }
    public String getUnidad() { return unidad; }
    public double getCantidad() { return cantidad; }
    public LocalDateTime getFechaHora() { return fechaHora; }
    public int getDiasCobertura() { return diasCobertura; }

    /** Fecha en que la cobertura termina y la persona vuelve a ser elegible para recibir el recurso. */
    public LocalDate getProximaEntrega() {
        return fechaHora.toLocalDate().plusDays(diasCobertura);
    }

    public boolean estaPendiente(LocalDate fechaReferencia) {
        return fechaReferencia != null && !fechaReferencia.isBefore(getProximaEntrega());
    }

    @Override
    public String toString() {
        return String.format("%s | Albergue %s | %s %s (DNI %s) recibió %.2f %s de %s (%d día(s) de cobertura)",
                fechaHora.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")),
                idAlbergue, idDamnificado, nombreDamnificado, dni, cantidad, unidad, recurso, diasCobertura);
    }
}
