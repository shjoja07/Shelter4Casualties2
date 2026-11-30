# Diagrama de clases UML

```mermaid
classDiagram
    direction TB

    class Main {
        +main(args: String[])
        -conectar(): boolean
        -menuAlbergues()
        -menuDamnificados()
        -menuRecursos()
        -menuBaseDeDatos()
        -leerTexto(String): String
        -leerEntero(String): int
        -leerDecimal(String): double
        -leerSiNo(String): boolean
        -leerDni(String): String
        -leerFechaOpcional(String): LocalDate
    }

    class ShelterController {
        -albergueService: AlbergueService
        -asignacion: AsignacionRecurso
        -repositorio: RepositorioMySQL
        +recargar(): void
        +registrarAlbergue(Albergue): boolean
        +registrarIngreso(String, Damnificado): ResultadoIngreso
        +derivar(String, String, String): ResultadoDerivacion
        +registrarSalida(String, String): boolean
        +registrarRecurso(String, Recurso): boolean
        +repartir(Albergue, Recurso, double, double, int): List~RegistroAsignacion~
        +previsualizarReparto(Albergue, Recurso, double, double, int): List~EntregaPlanificada~
        +pendientesPorRepartir(Albergue, Recurso, LocalDate): List~Damnificado~
        +resumenRepartosPendientes(Albergue, LocalDate): List~ResumenRepartoPendiente~
        +deshacerUltimoReparto(): double
        +reporteAlbergue(String): ReporteAlbergue
        +stockVigente(String, TipoRecurso): double
        -persistir(Runnable): void
    }

    class SphereConstantes {
        <<utility>>
    }

    class AlbergueService {
        -albergues: List~Albergue~
        +UMBRAL_AMARILLO: double
        +UMBRAL_ROJO: double
        +MARGEN_ADVERTENCIA: double
        +UNIDAD_AGUA: String
        +registrarAlbergue(Albergue): boolean
        +registrarIngreso(String, Damnificado): ResultadoIngreso
        +derivarDamnificado(String, String, String): ResultadoDerivacion
        +registrarSalida(String, String): boolean
        +registrarRecurso(String, Recurso): boolean
        +actualizarRecurso(String, Recurso, double, LocalDate): boolean
        +obtenerPanelSemaforo(): List~Albergue~
        +calcularSemaforo(Albergue): NivelSemaforo
        +actualizarSemaforo(Albergue): void
        +actualizarTodosLosSemaforos(): void
        +validarMinimosSphere(Albergue): List~Alerta~
        +evaluarRecursos(Albergue): List~Alerta~
        +obtenerAlertas(Albergue): List~Alerta~
        +capacidadSegunEspacio(Albergue): int
        +filtrarAlbergues(FiltroAlbergue): List~Albergue~
        +consultarDisponibilidad(): List~Albergue~
        +consultarAlbergue(String): Optional~Albergue~
        +ubicarDamnificado(String): Optional~Albergue~
        +calcularPrioridadAsignacion(Damnificado): int
        +buscarPorId(String): Optional~Albergue~
        +getAlbergues(): List~Albergue~
        +reemplazarAlbergues(List~Albergue~): void
    }

    class ResultadoIngreso {
        <<enumeration>>
        INGRESADO
        ALBERGUE_NO_ENCONTRADO
        SIN_CUPO
        IDENTIDAD_DUPLICADA
    }

    class ResultadoDerivacion {
        <<enumeration>>
        DERIVADO
        ORIGEN_NO_ENCONTRADO
        DESTINO_NO_ENCONTRADO
        MISMO_ALBERGUE
        DAMNIFICADO_NO_ENCONTRADO
        DESTINO_SIN_CUPO
    }

    class FiltroAlbergue {
        <<record>>
        +cuposMinimos: Integer
        +distrito: String
        +nivelAlerta: NivelSemaforo
        +recursoFaltante: TipoRecurso
        +sinFiltros(): FiltroAlbergue
        +cumple(Albergue): boolean
    }

    class AsignacionRecurso {
        -albergueService: AlbergueService
        -historial: List~RegistroAsignacion~
        +calcularOrdenPrioridad(Albergue): List~Damnificado~
        +calcularOrdenPrioridad(Albergue, Recurso): List~Damnificado~
        +cantidadSugeridaPorPersona(Recurso): double
        +asignar(Albergue, Recurso, double): List~RegistroAsignacion~
        +asignar(Albergue, Recurso, double, double): List~RegistroAsignacion~
        +getHistorial(): List~RegistroAsignacion~
        +reemplazarHistorial(List~RegistroAsignacion~): void
    }

    class RegistroAsignacion {
        -id: long
        -idAlbergue: String
        -idDamnificado: String
        -dni: String
        -nombreDamnificado: String
        -recurso: String
        -unidad: String
        -cantidad: double
        -fechaHora: LocalDateTime
        -diasCobertura: int
        +getProximaEntrega(): LocalDate
        +getDiasCobertura(): int
        +toString(): String
    }

    class Albergue {
        -id: String
        -nombre: String
        -distrito: String
        -tipoInfraestructura: String
        -capacidadMaxima: int
        -areaM2: double
        -damnificados: List~Damnificado~
        -recursos: List~Recurso~
        -estadoSemaforo: NivelSemaforo
        +tieneCupo(): boolean
        +getCuposDisponibles(): int
        +getOcupacionActual(): int
        +getPorcentajeOcupacion(): double
        +alojar(Damnificado): boolean
        +retirar(Damnificado): boolean
        +buscarDamnificadoPorId(String): Optional~Damnificado~
        +buscarDamnificado(String): Optional~Damnificado~
        +registrarRecurso(Recurso): Recurso
        +getCantidadTotal(TipoRecurso): double
        +tieneRecursoDisponible(TipoRecurso): boolean
    }

    class Recurso {
        -id: int
        -tipo: TipoRecurso
        -nombre: String
        -unidad: String
        -cantidadDisponible: double
        -fechaVencimiento: LocalDate
        +getTipo(): TipoRecurso
        +descontar(double): void
        +actualizar(double, LocalDate): void
        +estaVencido(LocalDate): boolean
    }

    class Distribuible {
        <<interface>>
        +getNombre(): String
        +getUnidad(): String
        +getCantidadDisponible(): double
        +getFechaVencimiento(): LocalDate
        +estaVencido(LocalDate): boolean
        +descontar(double): void
    }

    class TipoRecurso {
        <<enumeration>>
        AGUA
        ALIMENTO
        MEDICINA
        ABRIGO
        HIGIENE
        +esCritico(): boolean
    }

    class NivelPrioridad {
        <<enumeration>>
        CRITICA
        ALTA
        MEDIA
        BAJA
        +getOrden(): int
        +masUrgente(NivelPrioridad, NivelPrioridad): NivelPrioridad
    }

    class NivelSemaforo {
        <<enumeration>>
        VERDE
        AMARILLO
        ROJO
        +peor(NivelSemaforo, NivelSemaforo): NivelSemaforo
    }

    class Alerta {
        <<record>>
        +gravedad: NivelSemaforo
        +codigo: String
        +mensaje: String
    }

    class Damnificado {
        <<abstract>>
        #id: String
        #dni: String
        #nombreCompleto: String
        #edad: int
        #categoria: CategoriaEdad
        #atencionMedica: boolean
        +getId(): String
        +tieneIdAsignado(): boolean
        +asignarId(String): void
        +getNivelPrioridad(): NivelPrioridad
        +determinarNivelPrioridad(): String
        +necesitaMedicina(): boolean
        +esDniValido(String): boolean
    }

    class CategoriaEdad {
        <<enumeration>>
        NINO
        JOVEN
        ADULTO
        ADULTO_MAYOR
    }

    class DamnificadoGeneral {
        +getNivelPrioridad(): NivelPrioridad
        +determinarNivelPrioridad(): String
    }

    class DamnificadoMenor {
        -dniTutor: String
        -nombreTutor: String
        -parentesco: String
        +tieneTutor(): boolean
        +getNivelPrioridad(): NivelPrioridad
        +determinarNivelPrioridad(): String
    }

    class DamnificadoVulnerable {
        -enfermedadCronica: boolean
        -estadoGestacion: boolean
        -condicion: String
        -atendido: boolean
        -estable: boolean
        +confirmacionAtencion(boolean): String
        +estadoPostAtencion(boolean): String
        +getNivelPrioridad(): NivelPrioridad
        +determinarNivelPrioridad(): String
    }

    class Conexion {
        <<utility>>
        +DRIVER: String
        +URL_POR_DEFECTO: String
        +obtener(): Connection
        +traducir(SQLException, String): PersistenciaException
    }

    class RepositorioMySQL {
        +cargarTodo(): Estado
        +albergues(): AlbergueDAO
        +damnificados(): DamnificadoDAO
        +recursos(): RecursoDAO
        +registros(): RegistroAsignacionDAO
    }

    class AlbergueDAO {
        +listar(): List~Albergue~
        +insertar(Albergue): void
        +reporte(String): ReporteAlbergue
    }

    class DamnificadoDAO {
        +listar(): List~DamnificadoAlojado~
        +insertar(Damnificado, String, int): void
        +trasladar(String, String, String, int): void
        +eliminar(String): void
        +actualizarVerificacion(String, boolean, boolean): void
    }

    class RecursoDAO {
        +listar(): List~RecursoEnAlbergue~
        +insertar(String, Recurso): void
        +actualizar(Recurso): void
        +eliminar(int): void
        +stockVigente(String, TipoRecurso): double
    }

    class RegistroAsignacionDAO {
        +listar(): List~RegistroAsignacion~
        +registrarReparto(Recurso, List~RegistroAsignacion~): void
        +deshacerReparto(Recurso, List~RegistroAsignacion~): void
    }

    class PersistenciaException {
        <<exception>>
    }

    %% Relaciones

    Main ..> ShelterController : modifica y consulta
    ShelterController --> AlbergueService : reglas de negocio
    ShelterController --> AsignacionRecurso : reparto
    ShelterController --> RepositorioMySQL : guarda cada cambio

    SphereConstantes <.. AlbergueService : valores minimos
    SphereConstantes <.. AsignacionRecurso : agua por persona

    AlbergueService "1" *-- "0..*" Albergue : gestiona
    AlbergueService ..> ResultadoIngreso : devuelve
    AlbergueService ..> ResultadoDerivacion : devuelve
    AlbergueService ..> FiltroAlbergue : recibe
    AlbergueService ..> Alerta : crea

    AsignacionRecurso --> AlbergueService : consulta prioridad y actualiza semaforo
    AsignacionRecurso ..> RegistroAsignacion : crea

    Albergue "1" *-- "0..*" Recurso : inventario
    Albergue "1" o-- "0..*" Damnificado : aloja
    Albergue --> NivelSemaforo

    Recurso ..|> Distribuible
    Recurso --> TipoRecurso

    Damnificado <|-- DamnificadoGeneral
    Damnificado <|-- DamnificadoMenor
    Damnificado <|-- DamnificadoVulnerable

    Damnificado --> CategoriaEdad
    Damnificado ..> NivelPrioridad : decide

    RepositorioMySQL *-- AlbergueDAO
    RepositorioMySQL *-- DamnificadoDAO
    RepositorioMySQL *-- RecursoDAO
    RepositorioMySQL *-- RegistroAsignacionDAO
    AlbergueDAO ..> Conexion : obtiene conexiones
    DamnificadoDAO ..> Conexion : obtiene conexiones
    RecursoDAO ..> Conexion : obtiene conexiones
    RegistroAsignacionDAO ..> Conexion : obtiene conexiones
    Conexion ..> PersistenciaException : traduce SQLException

    %% Informacion complementaria del modelo

    note for Main "Menu principal: 1 Albergues, 2 Damnificados, 3 Recursos y Sphere, 4 Base de datos MySQL, 0 Salir. Solo presentacion: modifica a traves de ShelterController."

    note for SphereConstantes "19 constantes static final de los minimos Sphere 2018. El sistema evalua hoy agua (L/persona/dia) y espacio vital (m2/persona); las demas quedan como referencia."

    note for AlbergueService "No imprime nada: devuelve resultados. RF-01 registrarAlbergue. RF-02 registrarIngreso. RF-03 registrarRecurso y actualizarRecurso. RF-05 obtenerPanelSemaforo. RF-06 validarMinimosSphere. RF-07 filtrarAlbergues. RF-08 derivarDamnificado y registrarSalida. RF-09 consultarDisponibilidad y consultarAlbergue."

    note for AsignacionRecurso "RF-04. Orden: nivel de prioridad y luego quien lleva mas tiempo sin recibir ese recurso (se lee del historial). La medicina solo va a quien la necesita. La vista previa no modifica el inventario; al confirmar se descuenta stock y se registra una constancia con cobertura."

    note for Albergue "La ocupacion se deriva de la lista de damnificados. Todo albergue se crea con los cinco tipos de recurso en cero. Las listas expuestas son de solo lectura. El semaforo lo calcula AlbergueService."

    note for Damnificado "La prioridad se decide por polimorfismo (getNivelPrioridad). Menor sin tutor sube a ALTA. Vulnerable nunca es BAJA. La persona vuelve a ser elegible para un recurso al vencer la cobertura de su ultima entrega."

    note for RepositorioMySQL "Persistencia en MySQL con JDBC puro y patron DAO. PreparedStatement para el CRUD, CallableStatement para los procedimientos almacenados, try-with-resources en todo."

    note for ShelterController "Cada cambio se valida en memoria y se guarda al instante en MySQL. Si MySQL falla, recarga desde la base y lanza PersistenciaException."
```
