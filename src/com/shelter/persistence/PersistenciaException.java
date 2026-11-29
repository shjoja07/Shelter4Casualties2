package com.shelter.persistence;

/**
 * Error de la capa de persistencia (MySQL), ya traducido a un mensaje que el encargado entiende.
 *
 * Es una excepción no comprobada: los DAO convierten cada SQLException en una PersistenciaException
 * con un texto claro ("MySQL no está encendido", "usuario o contraseña incorrectos"...), y la
 * interfaz la muestra en un JOptionPane en lugar de cerrar el programa.
 */
public class PersistenciaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public PersistenciaException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }

    public PersistenciaException(String mensaje) {
        super(mensaje);
    }
}
