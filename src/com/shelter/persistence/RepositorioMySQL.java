package com.shelter.persistence;

import com.shelter.model.Albergue;
import com.shelter.model.RegistroAsignacion;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fachada de la capa de persistencia: agrupa los DAO y sabe reconstruir el estado completo del
 * sistema (albergues con sus damnificados y lotes, más el historial) a partir de MySQL.
 *
 * El controlador solo conoce esta clase; no escribe SQL ni abre conexiones.
 */
public class RepositorioMySQL {

    /** Estado completo leído de la base de datos. */
    public record Estado(List<Albergue> albergues, List<RegistroAsignacion> historial) {
    }

    private final AlbergueDAO albergues = new AlbergueDAO();
    private final DamnificadoDAO damnificados = new DamnificadoDAO();
    private final RecursoDAO recursos = new RecursoDAO();
    private final RegistroAsignacionDAO registros = new RegistroAsignacionDAO();

    public AlbergueDAO albergues() {
        return albergues;
    }

    public DamnificadoDAO damnificados() {
        return damnificados;
    }

    public RecursoDAO recursos() {
        return recursos;
    }

    public RegistroAsignacionDAO registros() {
        return registros;
    }

    /**
     * Lee todas las tablas y arma los objetos del modelo. Cada damnificado se aloja con
     * Albergue.alojar(), de modo que se vuelven a validar capacidad, duplicados y códigos.
     *
     * @throws PersistenciaException si MySQL no responde o los datos guardados son inconsistentes
     */
    public Estado cargarTodo() {
        Map<String, Albergue> porId = new LinkedHashMap<>();
        for (Albergue a : albergues.listar()) {
            porId.put(a.getId().toUpperCase(), a);
        }
        for (DamnificadoDAO.DamnificadoAlojado fila : damnificados.listar()) {
            Albergue a = buscar(porId, fila.idAlbergue());
            if (!a.alojar(fila.damnificado())) {
                throw new PersistenciaException("La base de datos es inconsistente: no se pudo alojar a "
                        + fila.damnificado().getId() + " en " + a.getId() + " (capacidad excedida o persona repetida).");
            }
        }
        for (RecursoDAO.RecursoEnAlbergue fila : recursos.listar()) {
            buscar(porId, fila.idAlbergue()).incorporarRecursoGuardado(fila.recurso());
        }
        return new Estado(List.copyOf(porId.values()), registros.listar());
    }

    private static Albergue buscar(Map<String, Albergue> porId, String idAlbergue) {
        Albergue a = porId.get(idAlbergue.toUpperCase());
        if (a == null) {
            throw new PersistenciaException("La base de datos es inconsistente: no existe el albergue " + idAlbergue + ".");
        }
        return a;
    }
}
