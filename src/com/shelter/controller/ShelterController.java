package com.shelter.controller;

import com.shelter.model.Albergue;
import com.shelter.model.Alerta;
import com.shelter.model.Damnificado;
import com.shelter.model.DamnificadoVulnerable;
import com.shelter.model.Recurso;
import com.shelter.model.RegistroAsignacion;
import com.shelter.model.TipoRecurso;
import com.shelter.persistence.AlbergueDAO.ReporteAlbergue;
import com.shelter.persistence.Conexion;
import com.shelter.persistence.PersistenciaException;
import com.shelter.persistence.RepositorioMySQL;
import com.shelter.service.AlbergueService;
import com.shelter.service.AlbergueService.ResultadoDerivacion;
import com.shelter.service.AlbergueService.ResultadoIngreso;
import com.shelter.service.AlbergueService.ResumenRed;
import com.shelter.service.AsignacionRecurso;
import com.shelter.service.FiltroAlbergue;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Controlador (la "C" de MVC) entre las interfaces (Swing y consola), las reglas de negocio y MySQL.
 *
 * Flujo de cada operación que modifica datos:
 *  1. Los servicios aplican la regla de negocio en memoria (validaciones, prioridad, semáforo...).
 *  2. Si la operación fue válida, se guarda de inmediato en MySQL a través de RepositorioMySQL.
 *  3. Si la escritura en MySQL falla, se vuelve a leer todo desde la base (la fuente de verdad), así
 *     la pantalla nunca muestra un cambio que no se guardó, y se lanza PersistenciaException con un
 *     mensaje claro para el usuario.
 *  4. Se avisa a los oyentes para que todas las vistas se redibujen desde el mismo estado.
 *
 * No depende de Swing. Los servicios no son seguros para varios hilos: la interfaz llama siempre
 * desde el hilo de eventos de Swing (EDT).
 */
public class ShelterController {

    private final AlbergueService albergueService = new AlbergueService();
    private final AsignacionRecurso asignacion = new AsignacionRecurso(albergueService);
    private final RepositorioMySQL repositorio;
    private final List<Runnable> oyentes = new CopyOnWriteArrayList<>();

    public ShelterController() {
        this(new RepositorioMySQL());
    }

    public ShelterController(RepositorioMySQL repositorio) {
        this.repositorio = Objects.requireNonNull(repositorio);
    }

    // =========================================================
    // OYENTES (patrón observador)
    // =========================================================

    /** Registra una acción que se ejecuta cada vez que cambian los datos. */
    public void agregarOyente(Runnable oyente) {
        oyentes.add(oyente);
    }

    private void notificar() {
        for (Runnable oyente : oyentes) {
            oyente.run();
        }
    }

    // =========================================================
    // CARGA DESDE MYSQL
    // =========================================================

    /**
     * Lee todo el estado desde MySQL y lo reemplaza en memoria.
     *
     * @throws PersistenciaException si MySQL no responde o los datos son inconsistentes; en ese caso
     *                               el estado en memoria NO se modifica
     */
    public void recargar() {
        RepositorioMySQL.Estado estado = repositorio.cargarTodo();
        try {
            albergueService.reemplazarAlbergues(estado.albergues());
        } catch (IllegalArgumentException e) {
            throw new PersistenciaException("Los datos de MySQL no cumplen las reglas del sistema: " + e.getMessage(), e);
        }
        asignacion.reemplazarHistorial(estado.historial());
        notificar();
    }

    /** Descripción de la base a la que se conecta el sistema (para mostrarla en la interfaz). */
    public String descripcionBaseDeDatos() {
        return Conexion.descripcion();
    }

    /**
     * Ejecuta una escritura en MySQL. Si falla, recarga el estado desde la base para descartar el
     * cambio que se hizo en memoria y relanza el error con una explicación para el usuario.
     */
    private void persistir(Runnable escritura) {
        try {
            escritura.run();
        } catch (PersistenciaException e) {
            String detalle;
            try {
                recargar();
                detalle = "El cambio no se guardó; la pantalla volvió a mostrar los datos de MySQL.";
            } catch (PersistenciaException otra) {
                detalle = "El cambio no se guardó y tampoco se pudo releer la base de datos.\n"
                        + "Cuando MySQL vuelva a estar disponible, usa «Recargar desde MySQL» o reinicia el programa.";
                notificar();
            }
            throw new PersistenciaException(e.getMessage() + "\n\n" + detalle, e);
        }
        notificar();
    }

    // =========================================================
    // OPERACIONES QUE MODIFICAN EL ESTADO (todas se guardan en MySQL)
    // =========================================================

    /** RF-01. Devuelve false si ya existe un albergue con ese ID. */
    public boolean registrarAlbergue(Albergue albergue) {
        if (!albergueService.registrarAlbergue(albergue)) {
            return false;
        }
        persistir(() -> repositorio.albergues().insertar(albergue));
        return true;
    }

    /** RF-02. Si el resultado es INGRESADO, la persona ya quedó guardada en MySQL. */
    public ResultadoIngreso registrarIngreso(String idAlbergue, Damnificado damnificado) {
        ResultadoIngreso r = albergueService.registrarIngreso(idAlbergue, damnificado);
        if (r == ResultadoIngreso.INGRESADO) {
            Albergue albergue = albergueService.buscarPorId(idAlbergue).orElseThrow();
            persistir(() -> repositorio.damnificados().insertar(damnificado, albergue.getId(),
                    albergue.getSiguienteNumeroDamnificado()));
        }
        return r;
    }

    /** RF-08. Traslada a la persona; su código cambia al prefijo del albergue de destino. */
    public ResultadoDerivacion derivar(String idOrigen, String idDestino, String idDamnificado) {
        Optional<Damnificado> persona = albergueService.buscarDamnificadoPorId(idDamnificado);
        String codigoAnterior = persona.map(Damnificado::getId).orElse(idDamnificado);
        ResultadoDerivacion r = albergueService.derivarDamnificado(idOrigen, idDestino, idDamnificado);
        if (r == ResultadoDerivacion.DERIVADO) {
            Albergue destino = albergueService.buscarPorId(idDestino).orElseThrow();
            Damnificado trasladado = persona.orElseThrow();
            persistir(() -> repositorio.damnificados().trasladar(codigoAnterior, trasladado.getId(),
                    destino.getId(), destino.getSiguienteNumeroDamnificado()));
        }
        return r;
    }

    /** RF-08. Salida voluntaria: la persona se elimina de la base; sus constancias de entrega se conservan. */
    public boolean registrarSalida(String idAlbergue, String idDamnificado) {
        Optional<Damnificado> persona = albergueService.buscarPorId(idAlbergue)
                .flatMap(a -> a.buscarDamnificadoPorId(idDamnificado));
        if (!albergueService.registrarSalida(idAlbergue, idDamnificado)) {
            return false;
        }
        String codigo = persona.map(Damnificado::getId).orElse(idDamnificado);
        persistir(() -> repositorio.damnificados().eliminar(codigo));
        return true;
    }

    public void registrarVerificacion(DamnificadoVulnerable persona, boolean atendido, boolean estable) {
        persona.setAtendido(atendido);
        persona.setEstable(estable);
        persistir(() -> repositorio.damnificados().actualizarVerificacion(persona.getId(), atendido, estable));
    }

    /**
     * RF-03. Si ya existe un lote idéntico (tipo, nombre, unidad y vencimiento) se suma la cantidad y
     * se actualiza esa fila; si no, se inserta un lote nuevo.
     */
    public boolean registrarRecurso(String idAlbergue, Recurso recurso) {
        if (!albergueService.registrarRecurso(idAlbergue, recurso)) {
            return false;
        }
        Albergue albergue = albergueService.buscarPorId(idAlbergue).orElseThrow();
        Recurso resultante = loteResultante(albergue, recurso);
        if (resultante == recurso) {
            persistir(() -> repositorio.recursos().insertar(albergue.getId(), recurso));
        } else {
            persistir(() -> repositorio.recursos().actualizar(resultante));
        }
        return true;
    }

    /** El lote que quedó en el inventario: el mismo objeto (lote nuevo) o el lote idéntico donde se sumó. */
    private static Recurso loteResultante(Albergue albergue, Recurso registrado) {
        for (Recurso r : albergue.getRecursos()) {
            if (r == registrado) {
                return r;
            }
        }
        for (Recurso r : albergue.getRecursos()) {
            if (r.getTipo() == registrado.getTipo()
                    && r.getNombre().equalsIgnoreCase(registrado.getNombre())
                    && r.getUnidad().equalsIgnoreCase(registrado.getUnidad())
                    && Objects.equals(r.getFechaVencimiento(), registrado.getFechaVencimiento())) {
                return r;
            }
        }
        throw new IllegalStateException("No se encontró el lote registrado en el inventario.");
    }

    public boolean actualizarRecurso(String idAlbergue, Recurso recurso, double cantidad, LocalDate vencimiento) {
        if (!albergueService.actualizarRecurso(idAlbergue, recurso, cantidad, vencimiento)) {
            return false;
        }
        persistir(() -> repositorio.recursos().actualizar(recurso));
        return true;
    }

    /** RF-04. Reparte y guarda el nuevo stock y las constancias en una sola transacción. */
    public List<RegistroAsignacion> repartir(Albergue albergue, Recurso recurso, double total, double porPersona) {
        return repartir(albergue, recurso, total, porPersona, 1);
    }

    public List<RegistroAsignacion> repartir(Albergue albergue, Recurso recurso, double total, double porPersona,
                                             int diasCobertura) {
        List<RegistroAsignacion> entregas = asignacion.asignar(albergue, recurso, total, porPersona, diasCobertura);
        if (entregas.isEmpty()) {
            notificar();
        } else {
            persistir(() -> repositorio.registros().registrarReparto(recurso, entregas));
        }
        return entregas;
    }

    /** Deshace el último reparto de la sesión. Devuelve la cantidad que volvió al stock. */
    public double deshacerUltimoReparto() {
        AsignacionRecurso.RepartoDeshacible reparto = asignacion.getUltimoRepartoDeshacible()
                .orElseThrow(() -> new IllegalArgumentException("No hay un reparto reciente que se pueda deshacer."));
        double devuelto = asignacion.deshacerUltimoReparto();
        persistir(() -> repositorio.registros().deshacerReparto(reparto.recurso(), reparto.registros()));
        return devuelto;
    }

    // =========================================================
    // REPORTES DESDE MYSQL (procedimientos con parámetros OUT)
    // =========================================================

    /** Ocupación y entregas de un albergue calculadas por MySQL (sp_reporte_albergue). */
    public ReporteAlbergue reporteAlbergue(String idAlbergue) {
        return repositorio.albergues().reporte(idAlbergue);
    }

    /** Stock vigente de un tipo de recurso calculado por MySQL (sp_stock_vigente). */
    public double stockVigente(String idAlbergue, TipoRecurso tipo) {
        return repositorio.recursos().stockVigente(idAlbergue, tipo);
    }

    // =========================================================
    // CONSULTAS EN MEMORIA (no modifican nada)
    // =========================================================

    /** Lo que haría un reparto, sin ejecutarlo: para confirmar antes de descontar stock. */
    public List<AsignacionRecurso.EntregaPlanificada> previsualizarReparto(Albergue albergue, Recurso recurso,
                                                                           double total, double porPersona) {
        return asignacion.previsualizar(albergue, recurso, total, porPersona);
    }

    public List<AsignacionRecurso.EntregaPlanificada> previsualizarReparto(Albergue albergue, Recurso recurso,
                                                                           double total, double porPersona,
                                                                           int diasCobertura) {
        return asignacion.previsualizar(albergue, recurso, total, porPersona, diasCobertura);
    }

    public List<Damnificado> pendientesPorRepartir(Albergue albergue, Recurso recurso, LocalDate fecha) {
        return asignacion.pendientesPorRepartir(albergue, recurso, fecha);
    }

    public LocalDate proximaFechaEntrega(Albergue albergue, Recurso recurso, LocalDate fecha) {
        return asignacion.proximaFechaEntrega(albergue, recurso, fecha);
    }

    public List<AsignacionRecurso.ResumenRepartoPendiente> resumenRepartosPendientes(
            Albergue albergue, LocalDate fecha) {
        return asignacion.resumenRepartosPendientes(albergue, fecha);
    }

    public double diasCoberturaAgua(double litrosDisponibles, int ocupantes) {
        return albergueService.diasCoberturaAgua(litrosDisponibles, ocupantes);
    }

    public boolean puedeDeshacerReparto() {
        return asignacion.puedeDeshacerUltimoReparto();
    }

    public List<Albergue> getAlbergues() {
        return albergueService.obtenerPanelSemaforo();
    }

    public List<Albergue> filtrar(FiltroAlbergue filtro) {
        return albergueService.filtrarAlbergues(filtro);
    }

    public Optional<Albergue> buscarAlbergue(String id) {
        return albergueService.consultarAlbergue(id);
    }

    public List<Albergue> alberguesConCupo(String idExcluido) {
        return albergueService.consultarDisponibilidad(idExcluido);
    }

    public Optional<Albergue> ubicarPorDni(String dni) {
        return albergueService.ubicarDamnificadoPorDni(dni);
    }

    public List<Alerta> alertas(Albergue albergue) {
        return albergueService.obtenerAlertas(albergue);
    }

    public List<Alerta> minimosSphere(Albergue albergue) {
        return albergueService.validarMinimosSphere(albergue);
    }

    public ResumenRed resumenRed() {
        return albergueService.resumenRed();
    }

    public List<Damnificado> ordenPrioridad(Albergue albergue, Recurso recurso) {
        return asignacion.calcularOrdenPrioridad(albergue, recurso);
    }

    public double cantidadSugerida(Recurso recurso) {
        return asignacion.cantidadSugeridaPorPersona(recurso);
    }

    public List<RegistroAsignacion> historial() {
        return asignacion.getHistorial();
    }

    /**
     * Servicio de negocio para CONSULTAS de la interfaz de consola (paneles, filtros, alertas...).
     * Las modificaciones deben pasar por los métodos de este controlador para quedar guardadas en MySQL.
     */
    public AlbergueService consultas() {
        return albergueService;
    }
}
