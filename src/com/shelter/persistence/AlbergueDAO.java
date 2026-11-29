package com.shelter.persistence;

import com.shelter.model.Albergue;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/**
 * Acceso a la tabla albergue.
 *
 * - listar e insertar usan los procedimientos almacenados sp_listar_albergues y sp_insertar_albergue
 *   (CallableStatement).
 * - reporte usa sp_reporte_albergue, que devuelve sus resultados en parámetros OUT
 *   (registerOutParameter con java.sql.Types).
 */
public class AlbergueDAO {

    /** Resultado del procedimiento sp_reporte_albergue (parámetros OUT). */
    public record ReporteAlbergue(String idAlbergue, int ocupados, int capacidad, int entregas, double totalEntregado) {
    }

    /** Todos los albergues, con su contador de códigos restaurado. */
    public List<Albergue> listar() {
        List<Albergue> albergues = new ArrayList<>();
        try (Connection cn = Conexion.obtener();
             CallableStatement cs = cn.prepareCall("{CALL sp_listar_albergues()}");
             ResultSet rs = cs.executeQuery()) {
            while (rs.next()) {
                Albergue a = new Albergue(
                        rs.getString("id"),
                        rs.getString("nombre"),
                        rs.getString("distrito"),
                        rs.getString("tipo_infraestructura"),
                        rs.getInt("capacidad_maxima"),
                        rs.getDouble("area_m2"));
                a.restaurarSiguienteNumero(rs.getInt("siguiente_numero_damnificado"));
                albergues.add(a);
            }
        } catch (SQLException e) {
            throw Conexion.traducir(e, "leer los albergues");
        }
        return albergues;
    }

    /** Inserta un albergue nuevo (RF-01) mediante sp_insertar_albergue. */
    public void insertar(Albergue a) {
        try (Connection cn = Conexion.obtener();
             CallableStatement cs = cn.prepareCall("{CALL sp_insertar_albergue(?, ?, ?, ?, ?, ?)}")) {
            cs.setString(1, a.getId());
            cs.setString(2, a.getNombre());
            cs.setString(3, a.getDistrito());
            cs.setString(4, a.getTipoInfraestructura());
            cs.setInt(5, a.getCapacidadMaxima());
            cs.setDouble(6, a.getAreaM2());
            cs.execute();
        } catch (SQLException e) {
            throw Conexion.traducir(e, "guardar el albergue " + a.getId());
        }
    }

    /** Reporte de ocupación y entregas de un albergue: procedimiento con parámetros IN y OUT. */
    public ReporteAlbergue reporte(String idAlbergue) {
        try (Connection cn = Conexion.obtener();
             CallableStatement cs = cn.prepareCall("{CALL sp_reporte_albergue(?, ?, ?, ?, ?)}")) {
            cs.setString(1, idAlbergue);
            cs.registerOutParameter(2, Types.INTEGER);
            cs.registerOutParameter(3, Types.INTEGER);
            cs.registerOutParameter(4, Types.INTEGER);
            cs.registerOutParameter(5, Types.DECIMAL);
            cs.execute();
            return new ReporteAlbergue(idAlbergue, cs.getInt(2), cs.getInt(3), cs.getInt(4),
                    cs.getBigDecimal(5) == null ? 0 : cs.getBigDecimal(5).doubleValue());
        } catch (SQLException e) {
            throw Conexion.traducir(e, "obtener el reporte del albergue " + idAlbergue);
        }
    }
}
