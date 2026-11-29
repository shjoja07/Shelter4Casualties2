package com.shelter.persistence;

import com.shelter.model.Recurso;
import com.shelter.model.TipoRecurso;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/**
 * CRUD de la tabla recurso (lotes de inventario) con PreparedStatement, más el reporte de stock
 * vigente con el procedimiento sp_stock_vigente (parámetro OUT).
 */
public class RecursoDAO {

    /** Un lote leído de la base junto con su albergue. */
    public record RecursoEnAlbergue(String idAlbergue, Recurso recurso) {
    }

    /** Todos los lotes de todos los albergues. */
    public List<RecursoEnAlbergue> listar() {
        String sql = "SELECT id, id_albergue, codigo_tipo, nombre, unidad, cantidad_disponible, fecha_vencimiento "
                + "FROM recurso ORDER BY id_albergue, id";
        List<RecursoEnAlbergue> lista = new ArrayList<>();
        try (Connection cn = Conexion.obtener();
             PreparedStatement ps = cn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Date vence = rs.getDate("fecha_vencimiento");
                Recurso r = new Recurso(
                        TipoRecurso.valueOf(rs.getString("codigo_tipo")),
                        rs.getString("nombre"),
                        rs.getString("unidad"),
                        rs.getBigDecimal("cantidad_disponible").doubleValue(),
                        vence == null ? null : vence.toLocalDate());
                r.setId(rs.getInt("id"));
                lista.add(new RecursoEnAlbergue(rs.getString("id_albergue"), r));
            }
        } catch (SQLException e) {
            throw Conexion.traducir(e, "leer el inventario");
        } catch (IllegalArgumentException e) {
            throw new PersistenciaException("La base de datos tiene un lote con datos inválidos: " + e.getMessage(), e);
        }
        return lista;
    }

    /** Inserta un lote nuevo y le asigna el id generado por MySQL (AUTO_INCREMENT). */
    public void insertar(String idAlbergue, Recurso r) {
        String sql = "INSERT INTO recurso (id_albergue, codigo_tipo, nombre, unidad, cantidad_disponible, fecha_vencimiento) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection cn = Conexion.obtener();
             PreparedStatement ps = cn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, idAlbergue);
            ps.setString(2, r.getTipo().name());
            ps.setString(3, r.getNombre());
            ps.setString(4, r.getUnidad());
            ps.setBigDecimal(5, cantidad(r.getCantidadDisponible()));
            setFecha(ps, 6, r);
            ps.executeUpdate();
            try (ResultSet claves = ps.getGeneratedKeys()) {
                if (claves.next()) {
                    r.setId(claves.getInt(1));
                }
            }
        } catch (SQLException e) {
            throw Conexion.traducir(e, "guardar el lote " + r.getNombre());
        }
    }

    /** Guarda la cantidad y la fecha de vencimiento actuales de un lote existente. */
    public void actualizar(Recurso r) {
        exigirId(r);
        String sql = "UPDATE recurso SET cantidad_disponible = ?, fecha_vencimiento = ? WHERE id = ?";
        try (Connection cn = Conexion.obtener();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setBigDecimal(1, cantidad(r.getCantidadDisponible()));
            setFecha(ps, 2, r);
            ps.setInt(3, r.getId());
            if (ps.executeUpdate() == 0) {
                throw new PersistenciaException("El lote " + r.getNombre() + " ya no existe en la base de datos.");
            }
        } catch (SQLException e) {
            throw Conexion.traducir(e, "actualizar el lote " + r.getNombre());
        }
    }

    /** Elimina un lote por su id (operación CRUD completa; la interfaz actual no borra lotes). */
    public void eliminar(int idRecurso) {
        try (Connection cn = Conexion.obtener();
             PreparedStatement ps = cn.prepareStatement("DELETE FROM recurso WHERE id = ?")) {
            ps.setInt(1, idRecurso);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw Conexion.traducir(e, "eliminar el lote " + idRecurso);
        }
    }

    /** Stock vigente de un tipo de recurso en un albergue: sp_stock_vigente con parámetro OUT. */
    public double stockVigente(String idAlbergue, TipoRecurso tipo) {
        try (Connection cn = Conexion.obtener();
             CallableStatement cs = cn.prepareCall("{CALL sp_stock_vigente(?, ?, ?)}")) {
            cs.setString(1, idAlbergue);
            cs.setString(2, tipo.name());
            cs.registerOutParameter(3, Types.DECIMAL);
            cs.execute();
            BigDecimal total = cs.getBigDecimal(3);
            return total == null ? 0 : total.doubleValue();
        } catch (SQLException e) {
            throw Conexion.traducir(e, "calcular el stock vigente de " + tipo);
        }
    }

    // ----- utilidades compartidas con RegistroAsignacionDAO -----

    /** Cantidad con 3 decimales, como la columna DECIMAL(12, 3). */
    static BigDecimal cantidad(double valor) {
        return BigDecimal.valueOf(valor).setScale(3, java.math.RoundingMode.HALF_UP);
    }

    static void setFecha(PreparedStatement ps, int indice, Recurso r) throws SQLException {
        if (r.getFechaVencimiento() == null) {
            ps.setNull(indice, Types.DATE);
        } else {
            ps.setDate(indice, Date.valueOf(r.getFechaVencimiento()));
        }
    }

    static void exigirId(Recurso r) {
        if (r.getId() <= 0) {
            throw new PersistenciaException("El lote " + r.getNombre() + " todavía no está guardado en la base de datos.");
        }
    }
}
