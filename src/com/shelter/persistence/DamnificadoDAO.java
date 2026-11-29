package com.shelter.persistence;

import com.shelter.model.Damnificado;
import com.shelter.model.DamnificadoGeneral;
import com.shelter.model.DamnificadoMenor;
import com.shelter.model.DamnificadoVulnerable;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/**
 * Acceso a las tablas damnificado, damnificado_menor y damnificado_vulnerable (herencia "una tabla
 * por subclase": los datos comunes en damnificado y los propios de cada subtipo en su tabla hija).
 *
 * - listar, insertar, trasladar y eliminar usan procedimientos almacenados (CallableStatement);
 *   el ingreso y el traslado son transacciones completas dentro del procedimiento.
 * - actualizarVerificacion usa un PreparedStatement.
 */
public class DamnificadoDAO {

    /** Un damnificado leído de la base junto con el albergue donde está alojado. */
    public record DamnificadoAlojado(String idAlbergue, Damnificado damnificado) {
    }

    /** Todos los damnificados con los datos de su subtipo (sp_listar_damnificados). */
    public List<DamnificadoAlojado> listar() {
        List<DamnificadoAlojado> lista = new ArrayList<>();
        try (Connection cn = Conexion.obtener();
             CallableStatement cs = cn.prepareCall("{CALL sp_listar_damnificados()}");
             ResultSet rs = cs.executeQuery()) {
            while (rs.next()) {
                lista.add(new DamnificadoAlojado(rs.getString("id_albergue"), mapear(rs)));
            }
        } catch (SQLException e) {
            throw Conexion.traducir(e, "leer los damnificados");
        } catch (IllegalArgumentException e) {
            // Una fila que no cumple las reglas del modelo (por ejemplo, edad fuera de rango)
            throw new PersistenciaException("La base de datos tiene un damnificado con datos inválidos: "
                    + e.getMessage(), e);
        }
        return lista;
    }

    /** Reconstruye la subclase correcta de Damnificado a partir de una fila del listado. */
    private static Damnificado mapear(ResultSet rs) throws SQLException {
        String dni = rs.getString("dni");
        String nombre = rs.getString("nombre_completo");
        int edad = rs.getInt("edad");
        boolean atencion = rs.getBoolean("atencion_medica");
        Damnificado d = switch (rs.getString("tipo")) {
            case "MENOR" -> new DamnificadoMenor(dni, nombre, edad, atencion,
                    rs.getString("dni_tutor"), rs.getString("nombre_tutor"), rs.getString("parentesco"));
            case "VULNERABLE" -> {
                DamnificadoVulnerable v = new DamnificadoVulnerable(dni, nombre, edad, atencion,
                        rs.getString("condicion"), rs.getBoolean("estado_gestacion"), rs.getBoolean("enfermedad_cronica"));
                v.setAtendido(rs.getBoolean("atendido"));
                v.setEstable(rs.getBoolean("estable"));
                yield v;
            }
            default -> new DamnificadoGeneral(dni, nombre, edad, atencion);
        };
        d.asignarId(rs.getString("id"));
        return d;
    }

    /** Tipo de la fila según la subclase (GENERAL, MENOR o VULNERABLE). */
    static String tipoDe(Damnificado d) {
        if (d instanceof DamnificadoVulnerable) {
            return "VULNERABLE";
        }
        if (d instanceof DamnificadoMenor) {
            return "MENOR";
        }
        return "GENERAL";
    }

    /**
     * Registra el ingreso (RF-02) con sp_insertar_damnificado: persona, datos de su subtipo y el
     * contador de códigos del albergue, en una sola transacción.
     */
    public void insertar(Damnificado d, String idAlbergue, int siguienteNumero) {
        try (Connection cn = Conexion.obtener();
             CallableStatement cs = cn.prepareCall(
                     "{CALL sp_insertar_damnificado(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)}")) {
            cs.setString(1, d.getId());
            cs.setString(2, idAlbergue);
            cs.setString(3, tipoDe(d));
            cs.setString(4, d.getDni());
            cs.setString(5, d.getNombreCompleto());
            cs.setInt(6, d.getEdad());
            cs.setBoolean(7, d.isAtencionMedica());
            if (d instanceof DamnificadoMenor m) {
                setTextoONulo(cs, 8, m.getDniTutor());
                setTextoONulo(cs, 9, m.getNombreTutor());
                setTextoONulo(cs, 10, m.getParentesco());
            } else {
                cs.setNull(8, Types.CHAR);
                cs.setNull(9, Types.VARCHAR);
                cs.setNull(10, Types.VARCHAR);
            }
            if (d instanceof DamnificadoVulnerable v) {
                cs.setString(11, v.getCondicion());
                cs.setBoolean(12, v.isEstadoGestacion());
                cs.setBoolean(13, v.isEnfermedadCronica());
                cs.setBoolean(14, v.isAtendido());
                cs.setBoolean(15, v.isEstable());
            } else {
                cs.setNull(11, Types.VARCHAR);
                cs.setBoolean(12, false);
                cs.setBoolean(13, false);
                cs.setBoolean(14, false);
                cs.setBoolean(15, false);
            }
            cs.setInt(16, siguienteNumero);
            cs.execute();
        } catch (SQLException e) {
            throw Conexion.traducir(e, "registrar el ingreso de " + d.getNombreCompleto());
        }
    }

    private static void setTextoONulo(CallableStatement cs, int indice, String valor) throws SQLException {
        if (valor == null || valor.isBlank()) {
            cs.setNull(indice, Types.VARCHAR);
        } else {
            cs.setString(indice, valor.trim());
        }
    }

    /** Derivación (RF-08) con sp_trasladar_damnificado: cambia albergue y código en una transacción. */
    public void trasladar(String idActual, String idNuevo, String idDestino, int siguienteNumeroDestino) {
        try (Connection cn = Conexion.obtener();
             CallableStatement cs = cn.prepareCall("{CALL sp_trasladar_damnificado(?, ?, ?, ?)}")) {
            cs.setString(1, idActual);
            cs.setString(2, idNuevo);
            cs.setString(3, idDestino);
            cs.setInt(4, siguienteNumeroDestino);
            cs.execute();
        } catch (SQLException e) {
            throw Conexion.traducir(e, "trasladar al damnificado " + idActual);
        }
    }

    /** Salida voluntaria (RF-08) con sp_registrar_salida: elimina a la persona y sus datos de subtipo. */
    public void eliminar(String idDamnificado) {
        try (Connection cn = Conexion.obtener();
             CallableStatement cs = cn.prepareCall("{CALL sp_registrar_salida(?)}")) {
            cs.setString(1, idDamnificado);
            cs.execute();
        } catch (SQLException e) {
            throw Conexion.traducir(e, "registrar la salida de " + idDamnificado);
        }
    }

    /** Verificación post-atención de un damnificado vulnerable. */
    public void actualizarVerificacion(String idDamnificado, boolean atendido, boolean estable) {
        String sql = "UPDATE damnificado_vulnerable SET atendido = ?, estable = ? WHERE id_damnificado = ?";
        try (Connection cn = Conexion.obtener();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setBoolean(1, atendido);
            ps.setBoolean(2, estable);
            ps.setString(3, idDamnificado);
            if (ps.executeUpdate() == 0) {
                throw new PersistenciaException("No se encontró al damnificado vulnerable " + idDamnificado
                        + " en la base de datos.");
            }
        } catch (SQLException e) {
            throw Conexion.traducir(e, "guardar la verificación de " + idDamnificado);
        }
    }
}
