package com.shelter.persistence;

import com.shelter.model.Recurso;
import com.shelter.model.RegistroAsignacion;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * Acceso a la tabla registro_asignacion (constancias de entrega, RNF-06).
 *
 * Un reparto modifica DOS tablas (el stock del lote y las constancias), por eso registrarReparto y
 * deshacerReparto trabajan en una transacción: o se guarda todo, o no se guarda nada (rollback).
 */
public class RegistroAsignacionDAO {

    /** Historial completo en orden cronológico (sp_listar_historial). */
    public List<RegistroAsignacion> listar() {
        List<RegistroAsignacion> historial = new ArrayList<>();
        try (Connection cn = Conexion.obtener();
             CallableStatement cs = cn.prepareCall("{CALL sp_listar_historial()}");
             ResultSet rs = cs.executeQuery()) {
            while (rs.next()) {
                RegistroAsignacion r = new RegistroAsignacion(
                        rs.getString("id_albergue"),
                        rs.getString("id_damnificado"),
                        rs.getString("dni"),
                        rs.getString("nombre_damnificado"),
                        rs.getString("recurso"),
                        rs.getString("unidad"),
                        rs.getBigDecimal("cantidad").doubleValue(),
                        rs.getTimestamp("fecha_hora").toLocalDateTime(),
                        rs.getInt("dias_cobertura"));
                r.setId(rs.getLong("id"));
                historial.add(r);
            }
        } catch (SQLException e) {
            throw Conexion.traducir(e, "leer el historial de entregas");
        }
        return historial;
    }

    /**
     * Guarda un reparto: el nuevo stock del lote y sus constancias, en una sola transacción.
     * Al terminar, cada constancia queda con el id que le asignó MySQL.
     */
    public void registrarReparto(Recurso lote, List<RegistroAsignacion> entregas) {
        RecursoDAO.exigirId(lote);
        String sqlStock = "UPDATE recurso SET cantidad_disponible = ? WHERE id = ?";
        String sqlConstancia = "INSERT INTO registro_asignacion (id_albergue, id_damnificado, dni, nombre_damnificado, "
                + "recurso, unidad, cantidad, fecha_hora, dias_cobertura) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        List<Long> idsGenerados = new ArrayList<>();
        try (Connection cn = Conexion.obtener()) {
            cn.setAutoCommit(false);
            try (PreparedStatement psStock = cn.prepareStatement(sqlStock);
                 PreparedStatement psConstancia = cn.prepareStatement(sqlConstancia, Statement.RETURN_GENERATED_KEYS)) {
                psStock.setBigDecimal(1, RecursoDAO.cantidad(lote.getCantidadDisponible()));
                psStock.setInt(2, lote.getId());
                psStock.executeUpdate();
                for (RegistroAsignacion r : entregas) {
                    psConstancia.setString(1, r.getIdAlbergue());
                    psConstancia.setString(2, r.getIdDamnificado());
                    psConstancia.setString(3, r.getDni());
                    psConstancia.setString(4, r.getNombreDamnificado());
                    psConstancia.setString(5, r.getRecurso());
                    psConstancia.setString(6, r.getUnidad());
                    psConstancia.setBigDecimal(7, RecursoDAO.cantidad(r.getCantidad()));
                    psConstancia.setTimestamp(8, Timestamp.valueOf(r.getFechaHora()));
                    psConstancia.setInt(9, r.getDiasCobertura());
                    psConstancia.executeUpdate();
                    try (ResultSet claves = psConstancia.getGeneratedKeys()) {
                        idsGenerados.add(claves.next() ? claves.getLong(1) : 0L);
                    }
                }
                cn.commit();
            } catch (SQLException e) {
                cn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw Conexion.traducir(e, "guardar el reparto de " + lote.getNombre());
        }
        // Los ids se asignan solo después del commit: si algo falló, ninguna constancia queda marcada como guardada
        for (int i = 0; i < entregas.size(); i++) {
            if (idsGenerados.get(i) > 0) {
                entregas.get(i).setId(idsGenerados.get(i));
            }
        }
    }

    /** Deshace un reparto: borra sus constancias y guarda el stock restaurado, en una sola transacción. */
    public void deshacerReparto(Recurso lote, List<RegistroAsignacion> entregas) {
        RecursoDAO.exigirId(lote);
        try (Connection cn = Conexion.obtener()) {
            cn.setAutoCommit(false);
            try (PreparedStatement psBorrar = cn.prepareStatement("DELETE FROM registro_asignacion WHERE id = ?");
                 PreparedStatement psStock = cn.prepareStatement("UPDATE recurso SET cantidad_disponible = ? WHERE id = ?")) {
                for (RegistroAsignacion r : entregas) {
                    if (r.getId() <= 0) {
                        throw new PersistenciaException("Una de las entregas no estaba guardada en la base de datos.");
                    }
                    psBorrar.setLong(1, r.getId());
                    psBorrar.addBatch();
                }
                psBorrar.executeBatch();
                psStock.setBigDecimal(1, RecursoDAO.cantidad(lote.getCantidadDisponible()));
                psStock.setInt(2, lote.getId());
                psStock.executeUpdate();
                cn.commit();
            } catch (SQLException | RuntimeException e) {
                cn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw Conexion.traducir(e, "deshacer el reparto de " + lote.getNombre());
        }
    }
}
