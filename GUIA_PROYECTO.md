# Guía del proyecto · Shelter 4 Casualties

Proyecto final de **Algoritmos II** · Ingeniería de Software · Universidad Nacional Mayor de San Marcos.

Esta guía explica todo lo que contiene el proyecto y cómo funciona: arquitectura, cada clase, la base de datos
MySQL, el recorrido de los datos y la instalación paso a paso. Si solo quieres ejecutarlo, ve directo a la
sección [7. Instalación y ejecución paso a paso](#7-instalación-y-ejecución-paso-a-paso).

---

## Índice

1. [Descripción general](#1-descripción-general)
2. [Arquitectura del sistema](#2-arquitectura-del-sistema)
3. [Estructura de carpetas y paquetes](#3-estructura-de-carpetas-y-paquetes)
4. [Las clases, una por una](#4-las-clases-una-por-una)
5. [Modelo de base de datos](#5-modelo-de-base-de-datos)
6. [Flujo completo de datos](#6-flujo-completo-de-datos)
7. [Instalación y ejecución paso a paso](#7-instalación-y-ejecución-paso-a-paso)
8. [Pruebas](#8-pruebas)
9. [Solución de problemas](#9-solución-de-problemas)
10. [Decisiones de diseño](#10-decisiones-de-diseño)

---

## 1. Descripción general

**Shelter 4 Casualties** centraliza la gestión de albergues temporales durante una emergencia en el Perú. Lo usa
el **encargado de albergue**, que necesita:

| Necesidad | Requerimiento | Dónde está |
|---|---|---|
| Registrar albergues de la red | RF-01 | Tablero → *Nuevo albergue* |
| Registrar el ingreso de damnificados con su prioridad | RF-02 | Damnificados → *Registrar ingreso* |
| Registrar y actualizar lotes de recursos | RF-03 | Recursos → *Registrar lote* / *Modificar lote* |
| Repartir recursos escasos por prioridad | RF-04 | Recursos → *Reparto por prioridad* |
| Ver el estado de cada albergue con un semáforo | RF-05 | Tablero |
| Validar los mínimos del Manual Sphere | RF-06 | Tablero → *Validar Sphere* y alertas |
| Filtrar la red de albergues | RF-07 | Tablero → filtros |
| Derivar personas y registrar salidas | RF-08 | Damnificados |
| Consultar disponibilidad y detalle | RF-09 | Tablero, combos de albergue |

El **semáforo** de cada albergue es la gravedad más alta entre: ocupación (amarillo desde 70 %, rojo desde 90 %),
agua (menos de 15 L/persona amarillo, menos de 7.5 L rojo), espacio vital (menos de 3.5 m²/persona rojo),
recursos críticos sin stock vigente (rojo, haya o no ocupantes) y lotes vencidos (amarillo). Todo albergue
empieza con los cinco tipos de recurso registrados y cantidad cero. Los valores vienen del
Manual Sphere 2018 (ver `MinimosSphere.md`). El mosaico de agua muestra por separado los litros totales, los litros
disponibles por ocupante y los días estimados de cobertura al mínimo diario de 15 L/persona.

Al repartir, el stock se descuenta inmediatamente y cada constancia guarda por cuántos días cubre a la persona.
Cuando vence esa cobertura, esta vuelve a la cola. El Tablero muestra las rondas vencidas, estima la cantidad
requerida para una ración sugerida de un día y avisa cuánto reponer si el stock vigente no alcanza. La fecha se
revisa automáticamente mientras la aplicación está abierta. Es un aviso para que el encargado actúe: no se
descuenta stock por consumo estimado diario ni se crea o envía un reparto automáticamente. La reposición se
registra como nuevo lote y las entregas posteriores se confirman manualmente.

La aplicación evalúa automáticamente agua y espacio vital, que son los indicadores Sphere para los cuales
captura datos. Los otros valores de `MinimosSphere.md` son referencias documentadas; no se deben presentar como
controles automáticos. Ocupación, falta de recursos críticos y lotes vencidos son reglas operativas adicionales.

La **prioridad** de cada persona (CRÍTICA, ALTA, MEDIA, BAJA) se decide por polimorfismo en las subclases de
`Damnificado`: atención médica = CRÍTICA; gestante, niño de 5 años o menos o adulto mayor (60+) = ALTA;
vulnerable en el resto = MEDIA (nunca baja); menor sin tutor = ALTA; el resto = BAJA.

**Persistencia**: todos los datos se guardan en **MySQL 8** mediante **JDBC puro** con el driver
`com.mysql.cj.jdbc.Driver`, siguiendo el **patrón DAO** y usando **procedimientos almacenados**. La versión
anterior guardaba en un archivo JSON; esa capa se eliminó por completo.

---

## 2. Arquitectura del sistema

El proyecto sigue **MVC** (Modelo-Vista-Controlador) con una capa de **persistencia DAO** debajo:

```mermaid
flowchart TB
    subgraph Vista["Vista (interfaces)"]
        GUI["ui · Swing<br/>VentanaPrincipal + 4 paneles"]
        CONSOLA["Main · menú de consola"]
    end
    subgraph Control["Controlador"]
        CTRL["ShelterController<br/>aplica el cambio y lo guarda en MySQL"]
    end
    subgraph Negocio["Modelo y reglas de negocio (en memoria)"]
        SERV["service<br/>AlbergueService · AsignacionRecurso"]
        MODELO["model<br/>Albergue · Damnificado · Recurso…"]
    end
    subgraph Persistencia["Persistencia (JDBC + DAO)"]
        REPO["RepositorioMySQL (fachada)"]
        DAOS["AlbergueDAO · DamnificadoDAO<br/>RecursoDAO · RegistroAsignacionDAO"]
        CONEX["Conexion<br/>DriverManager.getConnection"]
    end
    BD[("MySQL 8<br/>shelter4casualties")]

    GUI --> CTRL
    CONSOLA --> CTRL
    CTRL --> SERV
    SERV --> MODELO
    CTRL --> REPO
    REPO --> DAOS
    DAOS --> CONEX
    CONEX --> BD
```

**Reglas de la arquitectura**

- La **vista** nunca toca la base de datos ni los servicios para modificar datos: siempre llama a
  `ShelterController`.
- El **controlador** es el único que coordina negocio y persistencia. No sabe SQL.
- Los **servicios** contienen las reglas (capacidad, duplicados, prioridad, semáforo, Sphere). No saben que
  existe MySQL, por eso se pueden probar sin base de datos.
- Los **DAO** son los únicos que escriben SQL. Cada método abre su conexión, la usa y la cierra con
  `try-with-resources`.

**Estado en memoria + MySQL como fuente de verdad.** Al iniciar, el programa lee todas las tablas y arma los
objetos del modelo. Desde ahí, cada operación:

1. se valida y aplica en memoria con las reglas de negocio;
2. se guarda **en ese mismo momento** en MySQL;
3. si MySQL falla, el controlador **vuelve a leer todo desde la base** (descartando el cambio a medias) y muestra
   un error claro.

Así la pantalla nunca muestra algo que no está guardado, y no hay nada que "guardar al cerrar".

---

## 3. Estructura de carpetas y paquetes

```
Shelter4Casualties2/
├── database.sql                   Script MySQL completo (tablas, procedimientos, datos de prueba)
├── database_migracion.sql         Migración no destructiva para bases existentes
├── db.properties.ejemplo          Plantilla de configuración de la conexión (copiar a db.properties)
├── lib/
│   └── mysql-connector-j-9.1.0.jar   Driver JDBC de MySQL
├── manifest.mf                    Manifiesto para empaquetar un .jar ejecutable
├── src/com/shelter/
│   ├── Main.java                  Punto de entrada (GUI por defecto; --consola para el menú de texto)
│   ├── config/
│   │   └── SphereConstantes.java  Valores mínimos del Manual Sphere
│   ├── controller/
│   │   └── ShelterController.java Coordina negocio y persistencia
│   ├── model/                     Entidades del dominio
│   │   ├── Albergue.java
│   │   ├── Damnificado.java       (abstracta)
│   │   ├── DamnificadoGeneral.java
│   │   ├── DamnificadoMenor.java
│   │   ├── DamnificadoVulnerable.java
│   │   ├── Recurso.java
│   │   ├── Distribuible.java      (interfaz)
│   │   ├── RegistroAsignacion.java
│   │   ├── TipoRecurso.java       (enum)
│   │   ├── NivelPrioridad.java    (enum)
│   │   ├── NivelSemaforo.java     (enum)
│   │   └── Alerta.java            (record)
│   ├── service/                   Reglas de negocio
│   │   ├── AlbergueService.java
│   │   ├── AsignacionRecurso.java
│   │   └── FiltroAlbergue.java    (record)
│   ├── persistence/               Acceso a MySQL (JDBC + DAO)
│   │   ├── Conexion.java
│   │   ├── PersistenciaException.java
│   │   ├── AlbergueDAO.java
│   │   ├── DamnificadoDAO.java
│   │   ├── RecursoDAO.java
│   │   ├── RegistroAsignacionDAO.java
│   │   └── RepositorioMySQL.java
│   └── ui/                        Interfaz gráfica Swing
│       ├── VentanaPrincipal.java
│       ├── tema/Tema.java
│       ├── vistas/                Encabezado, Contexto, PanelTablero, PanelDamnificados,
│       │                          PanelRecursos, PanelHistorial
│       └── componentes/           SemaforoComponente, Tarjeta, TarjetaRecurso, BotonModerno, BarraNivel,
│                                  FilaAlerta, Formularios, Formatos, Iconos, Renderizadores
├── test/com/shelter/
│   └── PruebasShelter.java        54 pruebas de la lógica (no necesitan MySQL)
├── GUIA_PROYECTO.md               Esta guía
├── README.md                      Resumen e inicio rápido
├── Clases.md / CasosDeUso.md      Diagramas UML (Mermaid)
├── MinimosSphere.md               Tabla de mínimos Sphere
├── PRODUCT.md                     Usuarios, propósito y restricciones del producto
└── GUIA_DE_CAMBIOS.md             Historial de cambios
```

---

## 4. Las clases, una por una

### 4.1 Punto de entrada

| Clase | Responsabilidad |
|---|---|
| `Main` | Sin argumentos abre la interfaz gráfica (`VentanaPrincipal.main`). Con cualquier argumento (por ejemplo `--consola`) abre el menú de texto. En consola, al iniciar llama a `controller.recargar()`; si MySQL no responde, explica el problema y termina. Las modificaciones (registrar albergue, ingreso, derivar, salida, lotes, reparto) pasan por `ShelterController`, y las consultas usan `controller.consultas()`. El menú 4 "Base de datos MySQL" permite recargar los datos y ver los reportes calculados por los procedimientos almacenados. |

### 4.2 Paquete `model` (entidades)

| Clase | Responsabilidad |
|---|---|
| `Albergue` | Albergue temporal: id, nombre, distrito, tipo de infraestructura, capacidad, área en m², lista de damnificados y de lotes. La ocupación **no** se guarda: es el tamaño de la lista. `alojar()` valida cupo y duplicados y asigna el código (`REFCE-00001`). El prefijo sale del nombre y el contador `siguienteNumeroDamnificado` nunca retrocede, para no reutilizar el código de alguien que ya salió. `registrarRecurso()` suma la cantidad si ya existe un lote idéntico; `incorporarRecursoGuardado()` agrega tal cual un lote leído de MySQL (cada fila conserva su `id`). |
| `Damnificado` (abstracta) | Datos comunes: código, DNI, nombre, edad, categoría de edad y atención médica. Define `getNivelPrioridad()` (abstracto) y la regla base de prioridad. `asignarId()` valida el formato del código. |
| `DamnificadoGeneral` | Persona sin condición especial: usa la regla base. |
| `DamnificadoMenor` | Menor de 18 años con datos del tutor. Sin tutor, su prioridad sube a ALTA. |
| `DamnificadoVulnerable` | Gestante, enfermedad crónica o discapacidad. Nunca es BAJA. Guarda la verificación post-atención (`atendido`, `estable`). |
| `Recurso` | Lote de inventario: tipo, nombre, unidad, cantidad y vencimiento. Tiene un `id` (0 = aún no guardado) que asigna MySQL una sola vez. Valida que la cantidad sea un número válido no negativo. |
| `Distribuible` | Interfaz de todo lo que se puede repartir (`Recurso` la implementa). |
| `RegistroAsignacion` | Constancia inmutable de una entrega: persona, recurso, cantidad, fecha/hora y días de cobertura. `getProximaEntrega()` define cuándo la persona vuelve a ser elegible; su `id` lo asigna MySQL una sola vez. |
| `TipoRecurso` | Enum AGUA, ALIMENTO, MEDICINA (críticos), ABRIGO, HIGIENE; define el lote inicial en cero para cada tipo. |
| `NivelPrioridad` | Enum CRÍTICA, ALTA, MEDIA, BAJA, con su orden (1 a 4). |
| `NivelSemaforo` | Enum VERDE, AMARILLO, ROJO, con `peor()` para combinar estados. |
| `Alerta` | Record con gravedad, código (OCUPACION, AGUA, ESPACIO, CAPACIDAD, RECURSO_FALTANTE, RECURSO_VENCIDO), mensaje y recurso involucrado. |

### 4.3 Paquete `service` (reglas de negocio)

| Clase | Responsabilidad |
|---|---|
| `AlbergueService` | Mantiene la red de albergues en memoria y aplica todas las reglas: registrar albergue (ID y prefijo únicos), ingreso (DNI y nombre únicos en la red, cupo), derivación, salida, inventario, semáforo, mínimos Sphere, alertas, filtros y resumen de la red. No imprime ni sabe de MySQL: devuelve resultados (`ResultadoIngreso`, `ResultadoDerivacion`, listas, `Optional`). |
| `AsignacionRecurso` | Reparto priorizado (RF-04): ordena por prioridad y tiempo desde la última entrega, respeta los días de cobertura para volver a habilitar a cada persona y solo asigna medicina a quien la necesita. `previsualizar()` calcula sin modificar nada y `deshacerUltimoReparto()` revierte la última ronda. |
| `FiltroAlbergue` | Record con los criterios de filtro (cupos mínimos, distrito, estado, recurso faltante). |

### 4.4 Paquete `controller`

| Clase | Responsabilidad |
|---|---|
| `ShelterController` | Único punto por el que las interfaces modifican datos. Cada método 1) aplica la regla en los servicios, 2) guarda en MySQL con `RepositorioMySQL` y 3) avisa a las vistas (patrón observador). El método privado `persistir()` envuelve cada escritura: si MySQL falla, llama a `recargar()` para descartar el cambio y lanza `PersistenciaException` con un mensaje claro. También expone los reportes de MySQL (`reporteAlbergue`, `stockVigente`) y las consultas en memoria para las vistas. |

### 4.5 Paquete `persistence` (JDBC + DAO)

| Clase | Responsabilidad |
|---|---|
| `Conexion` | Punto único de conexión. Carga el driver con `Class.forName("com.mysql.cj.jdbc.Driver")` (si falta, lanza un mensaje que dice qué `.jar` agregar) y abre conexiones con `DriverManager.getConnection(url, usuario, clave)`. Lee `db.properties` si existe; si no, usa las constantes `URL_POR_DEFECTO`, `USUARIO_POR_DEFECTO` y `CLAVE_POR_DEFECTO`. `traducir()` convierte cada `SQLException` en un mensaje entendible según su código (MySQL apagado, contraseña incorrecta, base inexistente, dato repetido, mensajes de `SIGNAL`...). |
| `PersistenciaException` | Excepción no comprobada con el mensaje ya traducido. La interfaz la muestra en un `JOptionPane`. |
| `AlbergueDAO` | `listar()` con el procedimiento `sp_listar_albergues`, `insertar()` con `sp_insertar_albergue` y `reporte()` con `sp_reporte_albergue`, que devuelve sus resultados en **parámetros OUT** (`registerOutParameter` con `Types.INTEGER` y `Types.DECIMAL`). |
| `DamnificadoDAO` | `listar()` con `sp_listar_damnificados` (reconstruye la subclase correcta), `insertar()` con `sp_insertar_damnificado` (transacción en el procedimiento), `trasladar()` con `sp_trasladar_damnificado`, `eliminar()` con `sp_registrar_salida` y `actualizarVerificacion()` con un `PreparedStatement`. |
| `RecursoDAO` | CRUD de lotes con `PreparedStatement`: `listar()`, `insertar()` (recupera el `AUTO_INCREMENT` con `RETURN_GENERATED_KEYS`), `actualizar()` y `eliminar()`. `stockVigente()` llama a `sp_stock_vigente` con un parámetro OUT. |
| `RegistroAsignacionDAO` | `listar()` con `sp_listar_historial`. `registrarReparto()` y `deshacerReparto()` modifican dos tablas (stock del lote y constancias) en **una transacción** (`setAutoCommit(false)`, `commit`, `rollback`). |
| `RepositorioMySQL` | Fachada que agrupa los cuatro DAO. `cargarTodo()` lee las tablas y arma los objetos del modelo, alojando a cada persona con `Albergue.alojar()` para que se vuelvan a validar capacidad, duplicados y códigos. |

**Cómo se usa JDBC en cada DAO** (ejemplo real de `AlbergueDAO.reporte`):

```java
try (Connection cn = Conexion.obtener();
     CallableStatement cs = cn.prepareCall("{CALL sp_reporte_albergue(?, ?, ?, ?, ?)}")) {
    cs.setString(1, idAlbergue);                    // parámetro IN
    cs.registerOutParameter(2, Types.INTEGER);      // parámetros OUT
    cs.registerOutParameter(3, Types.INTEGER);
    cs.registerOutParameter(4, Types.INTEGER);
    cs.registerOutParameter(5, Types.DECIMAL);
    cs.execute();
    return new ReporteAlbergue(idAlbergue, cs.getInt(2), cs.getInt(3), cs.getInt(4),
            cs.getBigDecimal(5) == null ? 0 : cs.getBigDecimal(5).doubleValue());
} catch (SQLException e) {
    throw Conexion.traducir(e, "obtener el reporte del albergue " + idAlbergue);
}
```

`try-with-resources` cierra `CallableStatement` y `Connection` (y `ResultSet` en las consultas) en orden inverso,
incluso si ocurre una excepción: no quedan conexiones colgadas.

### 4.6 Paquete `ui` (interfaz Swing)

| Clase | Responsabilidad |
|---|---|
| `VentanaPrincipal` | Ventana: encabezado, navegación lateral (Ctrl+1…4) y las cuatro vistas. Al abrirse llama a `controller.recargar()`; si MySQL no responde, muestra un `JOptionPane` con la causa y las opciones **Reintentar** o **Salir**. Instala un manejador global para que cualquier `PersistenciaException` durante el uso aparezca en un diálogo en lugar de cerrar el programa. Al cerrar no guarda nada: ya está todo en MySQL. |
| `vistas/PanelTablero` | "Qué hacer" en el albergue elegido (alertas con su acción), semáforo compacto, red de albergues con filtros, fila de recursos, personas e inventario. |
| `vistas/PanelDamnificados` | Ingreso con vista previa de la prioridad, derivación, salida voluntaria y ubicación por DNI con verificación post-atención. |
| `vistas/PanelRecursos` | Registro y modificación de lotes con nombre sugerido según el tipo y calendario desplegable para vencimientos; reparto con duración de cobertura, cola de pendientes y próxima fecha, resumen, confirmación y opción de deshacer. |
| `vistas/PanelHistorial` | Historial de entregas con búsqueda y próxima fecha de entrega, conexión actual, **Recargar desde MySQL** y **Reporte por albergue** (calculado por `sp_reporte_albergue` y `sp_stock_vigente`). |
| `vistas/Encabezado` | Estado de toda la red en una línea y fecha. |
| `vistas/Contexto` | Albergue en foco compartido por las cuatro secciones y navegación entre ellas. |
| `tema/Tema` | Paleta "grafito sobrio" (el único color es el del estado), tipografía y estilo Nimbus. |
| `componentes/*` | Piezas reutilizables: `SemaforoComponente` (dibujado con Graphics2D y animado con `javax.swing.Timer`), `Tarjeta`, `TarjetaRecurso`, `BotonModerno`, `BarraNivel`, `FilaAlerta`, `Formularios` (validación de campos, avisos en línea, selector de fecha), `Formatos` (números y textos), `Iconos` (vectoriales) y `Renderizadores` (celdas de tablas y listas). |

### 4.7 Cómo interactúan

- Las vistas reciben el `ShelterController` en su constructor y se registran como **oyentes**
  (`agregarOyente`). Cada vez que algo cambia, el controlador avisa y `VentanaPrincipal.refrescarTodo()`
  redibuja encabezado, tablero, damnificados, recursos e historial desde el mismo estado.
- El controlador usa `AlbergueService` y `AsignacionRecurso` para las reglas y `RepositorioMySQL` para guardar.
- `RepositorioMySQL` usa los DAO, y cada DAO usa `Conexion`.

---

## 5. Modelo de base de datos

Base: **`shelter4casualties`** (MySQL 8, `utf8mb4`). Usa `database.sql` solo para instalaciones nuevas o para
reiniciar datos de prueba; las bases existentes se actualizan con `database_migracion.sql`.

### 5.1 Diagrama entidad-relación

```mermaid
erDiagram
    albergue ||--o{ damnificado : "aloja"
    albergue ||--o{ recurso : "tiene en inventario"
    albergue ||--o{ registro_asignacion : "registra entregas"
    tipo_recurso ||--o{ recurso : "clasifica"
    damnificado ||--o| damnificado_menor : "es (subtipo)"
    damnificado ||--o| damnificado_vulnerable : "es (subtipo)"

    albergue {
        VARCHAR id PK
        VARCHAR nombre
        VARCHAR distrito
        VARCHAR tipo_infraestructura
        INT capacidad_maxima
        DECIMAL area_m2
        INT siguiente_numero_damnificado
        TIMESTAMP creado_en
    }
    damnificado {
        VARCHAR id PK "REFCE-00001"
        VARCHAR id_albergue FK
        ENUM tipo "GENERAL|MENOR|VULNERABLE"
        CHAR dni UK
        VARCHAR nombre_completo
        TINYINT edad
        BOOLEAN atencion_medica
        TIMESTAMP fecha_ingreso
    }
    damnificado_menor {
        VARCHAR id_damnificado PK, FK
        CHAR dni_tutor
        VARCHAR nombre_tutor
        VARCHAR parentesco
    }
    damnificado_vulnerable {
        VARCHAR id_damnificado PK, FK
        VARCHAR condicion
        BOOLEAN estado_gestacion
        BOOLEAN enfermedad_cronica
        BOOLEAN atendido
        BOOLEAN estable
    }
    tipo_recurso {
        VARCHAR codigo PK
        VARCHAR nombre
        BOOLEAN es_critico
    }
    recurso {
        INT id PK
        VARCHAR id_albergue FK
        VARCHAR codigo_tipo FK
        VARCHAR nombre
        VARCHAR unidad
        DECIMAL cantidad_disponible
        DATE fecha_vencimiento
    }
    registro_asignacion {
        BIGINT id PK
        VARCHAR id_albergue FK
        VARCHAR id_damnificado
        CHAR dni
        VARCHAR nombre_damnificado
        VARCHAR recurso
        VARCHAR unidad
        DECIMAL cantidad
        INT dias_cobertura
        DATETIME fecha_hora
    }
```

### 5.2 Tablas

| Tabla | Qué guarda | Claves y restricciones importantes |
|---|---|---|
| `tipo_recurso` | Catálogo de tipos (enum `TipoRecurso`) y si son críticos | PK `codigo` |
| `albergue` | Albergues de la red | PK `id`. CHECK: capacidad > 0, área ≥ 0, contador ≥ 1, nombre no vacío. La ocupación no se guarda: se cuenta en `damnificado`. |
| `damnificado` | Datos comunes de cada persona alojada | PK `id` (código del refugio). UNIQUE `dni`. FK `id_albergue → albergue` (`ON UPDATE CASCADE`, `ON DELETE RESTRICT`). CHECK: formato del código, DNI de 8 dígitos, edad ≤ 120, un MENOR tiene menos de 18 años. |
| `damnificado_menor` | Datos del tutor | PK y FK `id_damnificado → damnificado` (`ON UPDATE CASCADE`, `ON DELETE CASCADE`). CHECK del DNI del tutor. |
| `damnificado_vulnerable` | Condición, gestación, enfermedad crónica y verificación post-atención | PK y FK `id_damnificado → damnificado` (`ON UPDATE CASCADE`, `ON DELETE CASCADE`). |
| `recurso` | Lotes de inventario | PK `id` (AUTO_INCREMENT). FK `id_albergue → albergue` (`ON DELETE CASCADE`), FK `codigo_tipo → tipo_recurso`. CHECK cantidad ≥ 0. Índice por albergue y tipo. |
| `registro_asignacion` | Constancias de entrega (RNF-06) | PK `id` (AUTO_INCREMENT). FK `id_albergue → albergue`. CHECK cantidad y días de cobertura > 0. `id_damnificado` **no** es FK a propósito: la constancia es histórica y debe sobrevivir a la salida o el traslado de la persona. |

**Normalización.** La herencia `Damnificado` → `General` / `Menor` / `Vulnerable` se guarda como "una tabla por
subclase": los datos comunes en `damnificado` y los propios de cada subtipo en su tabla hija (relación 1 a 1).
Así no hay columnas vacías para los tipos que no las usan. Los tipos de recurso están en un catálogo
referenciado por llave foránea. La ocupación y el semáforo no se guardan porque se calculan (datos derivados).

**¿Por qué `ON UPDATE CASCADE`?** Al derivar a una persona, su código cambia (de `REFCE-00002` a `REFNO-00003`).
Como el código es la llave primaria, la cascada actualiza automáticamente las tablas hijas.

### 5.3 Procedimientos almacenados

| Procedimiento | Parámetros | Qué hace | Lo usa |
|---|---|---|---|
| `sp_listar_albergues` | — | Lista los albergues | `AlbergueDAO.listar` |
| `sp_insertar_albergue` | 6 × IN | Inserta un albergue; rechaza un ID repetido con `SIGNAL` | `AlbergueDAO.insertar` |
| `sp_listar_damnificados` | — | Lista personas con los datos de su subtipo (`LEFT JOIN`) | `DamnificadoDAO.listar` |
| `sp_insertar_damnificado` | 16 × IN | **Transacción**: verifica cupo (bloqueando el albergue con `FOR UPDATE`), inserta la persona y su subtipo y actualiza el contador. Si algo falla: `ROLLBACK` | `DamnificadoDAO.insertar` |
| `sp_trasladar_damnificado` | 4 × IN | **Transacción**: verifica cupo del destino, cambia albergue y código, y actualiza el contador | `DamnificadoDAO.trasladar` |
| `sp_registrar_salida` | 1 × IN | **Eliminación**: borra a la persona (y su subtipo, por cascada); las constancias se conservan | `DamnificadoDAO.eliminar` |
| `sp_listar_historial` | — | Constancias en orden cronológico | `RegistroAsignacionDAO.listar` |
| `sp_reporte_albergue` | 1 × IN, 4 × OUT | **Reporte**: personas alojadas, capacidad, número de entregas y total entregado | `AlbergueDAO.reporte` → Historial → *Reporte por albergue* |
| `sp_stock_vigente` | 2 × IN, 1 × OUT | **Reporte**: stock no vencido de un tipo de recurso | `RecursoDAO.stockVigente` → *Reporte por albergue* |

Para probar un procedimiento con parámetros OUT directamente en Workbench:

```sql
CALL sp_reporte_albergue('A1', @ocupados, @capacidad, @entregas, @total);
SELECT @ocupados, @capacidad, @entregas, @total;
```

### 5.4 Datos de prueba

El script crea 4 albergues (A1 Refugio Central, A2 Refugio Norte, A3 Coliseo San Miguel y A4 Colegio Callao),
4 damnificados de los tres tipos, 25 filas de inventario y 2 constancias de entrega. Las 25 filas son los cinco
tipos iniciales por cada albergue más cinco lotes adicionales; las cantidades de agua de A1 y A4 actualizan
sus filas iniciales. **Los nombres y DNI son ficticios.** A1 queda lleno y en ROJO, para que el semáforo y las
alertas se vean desde el primer momento.

---

## 6. Flujo completo de datos

### 6.1 Al abrir el programa

```mermaid
sequenceDiagram
    participant V as VentanaPrincipal
    participant C as ShelterController
    participant R as RepositorioMySQL
    participant D as DAOs
    participant BD as MySQL
    V->>C: recargar()
    C->>R: cargarTodo()
    R->>D: listar() de albergues, damnificados, recursos e historial
    D->>BD: CALL sp_listar_albergues() / sp_listar_damnificados() / SELECT recurso / sp_listar_historial()
    BD-->>D: ResultSet
    D-->>R: listas de objetos del modelo
    R-->>C: Estado (albergues + historial)
    C->>C: reemplazarAlbergues() y reemplazarHistorial()
    C-->>V: notificar() → refrescarTodo()
```

Si MySQL no responde, `Conexion.traducir()` produce el mensaje ("No se pudo conectar con MySQL...") y la
ventana muestra **Reintentar / Salir**.

### 6.2 Ejemplo: el encargado registra un ingreso

1. **Clic** en *Registrar ingreso* (`PanelDamnificados`). El panel valida los campos (DNI de 8 dígitos, nombre,
   tutor). Si algo falla, el aviso aparece en el formulario y no se modifica nada.
2. El panel crea el objeto correcto (`DamnificadoGeneral`, `DamnificadoMenor` o `DamnificadoVulnerable`) y llama
   a `controller.registrarIngreso(idAlbergue, persona)`.
3. **Negocio**: `AlbergueService.registrarIngreso()` revisa que el DNI y el nombre no existan en la red y que haya
   cupo. `Albergue.alojar()` asigna el código (por ejemplo `REFNO-00003`) y avanza el contador.
4. **Persistencia**: el controlador llama a
   `DamnificadoDAO.insertar(persona, "A2", siguienteNumero)`, que ejecuta
   `CallableStatement` → `{CALL sp_insertar_damnificado(?, ..., ?)}`.
5. **MySQL**: el procedimiento abre una transacción, vuelve a comprobar el cupo, inserta en `damnificado` y en
   `damnificado_menor` o `damnificado_vulnerable`, actualiza `albergue.siguiente_numero_damnificado` y hace
   `COMMIT`.
6. **Vista**: el controlador llama a `notificar()` y las cinco vistas se redibujan. El formulario muestra
   "Ingreso registrado: REFNO-00003...".
7. **Si MySQL falla en el paso 5**: el procedimiento hace `ROLLBACK`; el DAO convierte el `SQLException` en
   `PersistenciaException`; el controlador recarga todo desde MySQL (la persona desaparece de la pantalla porque no
   se guardó) y el manejador global muestra el error en un `JOptionPane`.

### 6.3 Ejemplo: un reparto (dos tablas, una transacción)

`PanelRecursos` → `controller.previsualizarReparto()` (resumen y confirmación) → `controller.repartir()` →
`AsignacionRecurso.asignar()` descuenta el stock en memoria y crea las constancias →
`RegistroAsignacionDAO.registrarReparto()` abre una conexión con `setAutoCommit(false)`, actualiza
`recurso.cantidad_disponible`, inserta cada constancia en `registro_asignacion` (recuperando su `id`) y hace
`commit()`. Si algo falla, `rollback()`: ni el stock ni las constancias quedan a medias.

---

## 7. Instalación y ejecución paso a paso

### Paso 1. Instalar Java

Instala **Java 17 o superior** (JDK, no solo el JRE). Por ejemplo, descarga el instalador Windows x64 de
[Eclipse Temurin](https://adoptium.net/temurin/releases/) y completa la instalación. Comprueba en una terminal
nueva:

```powershell
java -version
```

### Paso 2. Instalar MySQL Server 8 y MySQL Workbench

1. Descarga **MySQL Installer** desde [la página oficial](https://dev.mysql.com/downloads/installer/).
2. Elige la instalación con **MySQL Server 8** y **MySQL Workbench**.
3. Durante la instalación define la **contraseña del usuario `root`** y anótala.
4. Deja el servicio en el **puerto 3306** y marcado para iniciar con Windows.

> Verifica que el servicio esté encendido: en Windows, `Servicios` → **MySQL80** → *En ejecución*.

### Paso 3. Preparar la base de datos

Elige **una sola** de estas rutas en **MySQL Workbench**:

#### Base nueva o reinstalación de datos de prueba

1. Abre `database.sql` y ejecuta el script completo con el rayo ⚡.
2. Aparece `shelter4casualties` con las tablas, procedimientos y datos de prueba.

> ⚠️ `database.sql` elimina y vuelve a crear las tablas: borra todos los datos existentes. Úsalo solo para una
> instalación nueva o cuando quieras reiniciar los datos de prueba.

#### Base existente cuyos datos quieres conservar

1. Abre `database_migracion.sql` y ejecuta el script completo con el rayo ⚡.
2. La migración idempotente agrega la cobertura, actualiza `sp_insertar_albergue` y `sp_listar_historial`, y
   registra los tipos de recurso que falten con stock cero; conserva las existencias y demás datos actuales.

> **No ejecutes `database.sql` sobre esta base.** El bootstrap es destructivo; la migración es la ruta de actualización.

Comprobación opcional en una pestaña nueva:

```sql
USE shelter4casualties;
SELECT * FROM albergue;
CALL sp_reporte_albergue('A1', @o, @c, @e, @t);
SELECT @o AS ocupados, @c AS capacidad, @e AS entregas, @t AS total_entregado;
```

### Paso 4. Configurar usuario y contraseña

1. En la carpeta del proyecto, copia `db.properties.ejemplo` y renómbralo **`db.properties`**.
2. Ábrelo y escribe tus datos:

```properties
db.url=jdbc:mysql://localhost:3306/shelter4casualties
db.usuario=root
db.clave=TU_CONTRASEÑA
```

- `db.properties` **no** se sube a GitHub (está en `.gitignore`): cada integrante pone la suya.
- Si no existe `db.properties`, el programa usa los valores de las constantes de
  `src/com/shelter/persistence/Conexion.java`: `URL_POR_DEFECTO`, `USUARIO_POR_DEFECTO = "root"` y
  `CLAVE_POR_DEFECTO = ""`. También puedes editarlas ahí.
- El archivo se busca en la **carpeta desde la que se ejecuta** el programa (la raíz del proyecto en VS Code,
  NetBeans o la terminal).

### Paso 5. Agregar el driver `mysql-connector-j`

El driver ya viene en **`lib/mysql-connector-j-9.1.0.jar`**. Solo hay que agregarlo al classpath:

**VS Code**:

1. Instala [Visual Studio Code](https://code.visualstudio.com/) si aún no lo tienes.
2. En la vista *Extensions*, instala **Extension Pack for Java** (Microsoft).
3. Usa *File → Open Folder* y selecciona la carpeta raíz del proyecto (la que contiene `src`, `lib` y
   `database.sql`).
4. Abre *Java Projects → Referenced Libraries*. Los `.jar` de `lib/` se agregan solos; si no aparece el
   conector, pulsa **+** y elige `lib/mysql-connector-j-9.1.0.jar`.

**NetBeans**: clic derecho en el proyecto → *Properties* → *Libraries* → *Classpath* → **Add JAR/Folder** →
`lib/mysql-connector-j-9.1.0.jar`.

**IntelliJ IDEA**: *File* → *Project Structure* → *Modules* → *Dependencies* → **+** → *JARs or directories* →
el `.jar` de `lib/`.

**Maven** (si se migra el proyecto a Maven), en `pom.xml`:

```xml
<dependency>
    <groupId>com.mysql</groupId>
    <artifactId>mysql-connector-j</artifactId>
    <version>9.1.0</version>
</dependency>
```

**Gradle**:

```groovy
implementation 'com.mysql:mysql-connector-j:9.1.0'
```

### Paso 6. Compilar y ejecutar

**Clase principal: `com.shelter.Main`.** Sin argumentos abre la interfaz gráfica; con `--consola`, el menú de
texto. La interfaz también se puede abrir directamente con `com.shelter.ui.VentanaPrincipal`.

**Desde la terminal (PowerShell)**, en la carpeta del proyecto:

```powershell
New-Item -ItemType Directory -Force out | Out-Null
$f = Get-ChildItem -Recurse src -Filter *.java | ForEach-Object FullName
javac --release 17 -encoding UTF-8 -d out $f
java -cp "out;lib/mysql-connector-j-9.1.0.jar" com.shelter.Main
```

Para el menú de consola:

```powershell
java -cp "out;lib/mysql-connector-j-9.1.0.jar" com.shelter.Main --consola
```

En Linux o macOS el separador del classpath es `:` (`-cp "out:lib/mysql-connector-j-9.1.0.jar"`).

**Desde VS Code**: abre `src/com/shelter/Main.java` y pulsa **Run** sobre `main`.

**Desde NetBeans**: clic derecho sobre `Main.java` → *Run File* (con el `.jar` ya agregado en el paso 5).

### Paso 7. Empaquetar un `.jar` ejecutable (opcional)

`manifest.mf` ya declara `Main-Class: com.shelter.Main` y `Class-Path: lib/mysql-connector-j-9.1.0.jar`:

```powershell
jar cfm shelter4casualties.jar manifest.mf -C out .
java -jar shelter4casualties.jar
```

El `.jar` debe ejecutarse con la carpeta `lib/` al lado.

---

## 8. Pruebas

`test/com/shelter/PruebasShelter.java` contiene **54 pruebas** de la lógica de negocio (prioridades,
validaciones, semáforo, Sphere, reparto, deshacer, derivación, reconstrucción del estado como lo hace la carga
desde MySQL...). No necesitan MySQL ni librerías externas:

```powershell
New-Item -ItemType Directory -Force out | Out-Null
$f = Get-ChildItem -Recurse src, test -Filter *.java | ForEach-Object FullName
javac --release 17 -encoding UTF-8 -d out $f
java -cp out com.shelter.PruebasShelter
```

El programa termina con código 1 si alguna prueba falla.

**Prueba manual de la base de datos** (recomendada antes de la entrega):

1. Ejecuta `database.sql` y abre el programa: deben verse los 4 albergues y A1 en ROJO.
2. Registra un ingreso en A2, cierra y vuelve a abrir el programa: la persona sigue ahí.
3. Haz un reparto en A1 y luego *Deshacer último reparto*: el stock vuelve al valor anterior.
4. Detén el servicio MySQL80 y registra un ingreso: debe aparecer el diálogo de error, sin que el programa se
   cierre. Vuelve a iniciar el servicio y pulsa *Recargar desde MySQL*.
5. En Historial, pulsa *Reporte por albergue*: los números salen de los procedimientos con parámetros OUT.

---

## 9. Solución de problemas

| Mensaje o síntoma | Causa | Solución |
|---|---|---|
| "No se encontró el driver de MySQL" | El `.jar` no está en el classpath | Paso 5 |
| "No se pudo conectar con MySQL" | El servicio MySQL está apagado, o el puerto o la dirección son otros | Inicia el servicio **MySQL80**; revisa `db.url` |
| "MySQL rechazó el usuario o la contraseña" | Credenciales incorrectas | Revisa `db.usuario` y `db.clave` en `db.properties` |
| "La base de datos no existe" | No se ejecutó el script | Paso 3 |
| "Faltan tablas o procedimientos" | Instalación nueva incompleta, o falta aplicar la actualización | Instalación nueva: completa `database.sql`; base existente: ejecuta `database_migracion.sql` para conservar datos |
| Error 1175 al actualizar recursos durante la migración | MySQL Workbench Safe Updates bloqueó una actualización sin filtro por clave | Usa la versión actual de `database_migracion.sql` y ejecútala completa; sus actualizaciones filtran por `id`. No hace falta desactivar Safe Updates |
| "Public Key Retrieval is not allowed" | Configuración de autenticación de MySQL 8 | La URL ya incluye `allowPublicKeyRetrieval=true`; si cambiaste `db.url` a mano, conserva los parámetros |
| Error 1064 al ejecutar el script | Se ejecutó solo una parte, o el cliente no entiende `DELIMITER` | Ejecuta el archivo completo desde MySQL Workbench |
| Error 1175 al actualizar recursos durante la migración | MySQL Workbench Safe Updates bloqueó una actualización sin filtro por clave | Usa la versión actual de `database_migracion.sql` y ejecútala completa; sus actualizaciones filtran por `id`. No hace falta desactivar Safe Updates |
| "Ya existe un registro con esos datos" | DNI o ID repetido | Usa otro DNI o ID |
| Los cambios de otro integrante no se ven | El estado se leyó al abrir el programa | Historial → *Recargar desde MySQL* |

---

## 10. Decisiones de diseño

- **JDBC puro y patrón DAO.** Cada entidad tiene su DAO; el resto del sistema no conoce SQL. Cambiar de motor de
  base de datos solo afectaría al paquete `persistence`.
- **`PreparedStatement` para el CRUD y `CallableStatement` para los procedimientos.** Los parámetros siempre van
  con `setString`, `setInt`, etc., nunca concatenados, lo que evita la inyección SQL.
- **`try-with-resources` en todas las consultas.** `Connection`, `PreparedStatement`, `CallableStatement` y
  `ResultSet` se cierran siempre, aunque ocurra una excepción.
- **Transacciones donde hay más de una tabla.** Ingreso y traslado (dentro del procedimiento, con `ROLLBACK`) y
  reparto y deshacer (en Java, con `setAutoCommit(false)`, `commit` y `rollback`).
- **Reglas en dos capas.** Java valida para dar mensajes claros; MySQL vuelve a validar (CHECK, UNIQUE, llaves
  foráneas, cupo dentro de los procedimientos) para que ningún programa pueda dejar datos inválidos.
- **MySQL como fuente de verdad.** Si una escritura falla, se recarga desde la base en lugar de intentar adivinar
  qué deshacer en memoria.
- **Errores amigables.** `Conexion.traducir()` convierte códigos de MySQL en instrucciones concretas, y la
  interfaz los muestra en un `JOptionPane` sin cerrarse.
- **Una conexión por operación.** Para una aplicación de escritorio con un solo usuario es simple y robusto; el
  tiempo de conexión es mínimo en local y `connectTimeout=5000` evita que la ventana se congele si MySQL no
  responde.
