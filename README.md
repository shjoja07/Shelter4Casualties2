# Shelter4Casualties2
Algorithms II Final Project - 4th Semester - Software Engineering at Universidad Nacional Mayor de San Marcos

Sistema en Java (POO) para centralizar la gestión de albergues temporales durante emergencias en el Perú:
controla la ocupación, el registro de damnificados y el inventario de recursos críticos, priorizando a las
poblaciones vulnerables y alertando con un semáforo cuando un albergue incumple los mínimos humanitarios
(Manual Sphere 2018). Los datos se guardan en **MySQL** (JDBC + patrón DAO + procedimientos almacenados).
Tiene una interfaz gráfica Swing (por defecto) y un menú de consola.

**La documentación completa (arquitectura, base de datos, flujo de datos e instalación paso a paso) está en
[GUIA_PROYECTO.md](GUIA_PROYECTO.md).**

## Requisitos
- Java 17 o superior.
- MySQL Server 8.0.16 o superior (por ejemplo, con MySQL Workbench).
- Driver JDBC `mysql-connector-j`, incluido en `lib/mysql-connector-j-9.1.0.jar`.

## Inicio rápido
1. En MySQL Workbench, abre y ejecuta completo `database.sql` (crea la base `shelter4casualties`, sus tablas,
   procedimientos almacenados y datos de prueba).
2. Copia `db.properties.ejemplo` como `db.properties` y escribe tu usuario y contraseña de MySQL.
3. Compila y ejecuta desde la carpeta del proyecto (PowerShell):
```
$f = Get-ChildItem -Recurse src -Filter *.java | ForEach-Object FullName
javac --release 17 -encoding UTF-8 -d out $f
java -cp "out;lib/mysql-connector-j-9.1.0.jar" com.shelter.Main
```
En Linux o macOS el separador del classpath es `:` en lugar de `;`. Con `--consola` al final se abre el menú de
consola. En VS Code o NetBeans, agrega el `.jar` de `lib/` como librería y ejecuta `com.shelter.Main`.

## Estructura (MVC + DAO)
```
src/com/shelter/
  Main.java                  Punto de entrada: sin argumentos abre la GUI; con --consola, el menú de consola
  model/                     Albergue, Damnificado (+ General, Menor, Vulnerable), Recurso, Distribuible,
                             TipoRecurso, RegistroAsignacion, NivelPrioridad, NivelSemaforo, Alerta
  service/                   AlbergueService (reglas de negocio), AsignacionRecurso (reparto), FiltroAlbergue
  controller/                ShelterController: aplica cada cambio y lo guarda al instante en MySQL
  persistence/               Conexion (JDBC), AlbergueDAO, DamnificadoDAO, RecursoDAO, RegistroAsignacionDAO,
                             RepositorioMySQL (fachada) y PersistenciaException
  config/SphereConstantes    Mínimos del Manual Sphere
  ui/                        VentanaPrincipal, vistas/, componentes/ y tema/ (interfaz Swing)
test/com/shelter/            PruebasShelter (pruebas de la lógica, sin dependencias ni base de datos)
lib/                         mysql-connector-j-9.1.0.jar (driver JDBC)
database.sql                 Script MySQL: tablas, llaves, restricciones, procedimientos y datos de prueba
db.properties.ejemplo        Plantilla de configuración de la conexión
GUIA_PROYECTO.md             Guía técnica completa del proyecto
Clases.md, CasosDeUso.md     Diagramas (Mermaid)
MinimosSphere.md             Tabla de valores Sphere usados
GUIA_DE_CAMBIOS.md           Historial de cambios y su motivo
```

## Pruebas
```
$f = Get-ChildItem -Recurse src, test -Filter *.java | ForEach-Object FullName
javac --release 17 -encoding UTF-8 -d out $f
java -cp out com.shelter.PruebasShelter
```
Prueban la lógica de negocio sin necesitar MySQL. Terminan con código 1 si alguna prueba falla.

## Datos
Los datos viven en MySQL. Al iniciar, el programa lee todas las tablas; cada operación (ingreso, traslado,
salida, lote, reparto...) se guarda en la base en el mismo momento, así que no hay nada que guardar al cerrar.
Si MySQL no está disponible, la ventana lo explica y permite reintentar; si falla en medio de una operación,
el cambio se descarta y la pantalla vuelve a mostrar lo que hay en la base.

## Interfaz gráfica
- **Tablero**: qué hacer en el albergue elegido (alertas con su acción), semáforo, red de albergues con filtros,
  recursos e inventario.
- **Damnificados**: ingreso con vista previa de la prioridad, traslado, salida y ubicación por DNI.
- **Recursos**: registro y modificación de lotes, reparto priorizado con confirmación y opción de deshacer.
- **Historial**: entregas con búsqueda, recarga desde MySQL y reporte por albergue calculado con procedimientos
  almacenados.

## Reglas principales
- **Prioridad** (1 más urgente a 4): atención médica = CRÍTICA; gestante o niño de 5 años o menos o adulto mayor
  (60+) = ALTA; vulnerable en el resto = MEDIA (nunca baja); menor sin tutor = ALTA; el resto = BAJA.
- **Identidad**: cada damnificado recibe al ingresar un código alfanumérico ordenado y dependiente del refugio:
  `SANMI-00001`, `SANMI-00002`, etc. El DNI y el nombre completo se conservan como datos secundarios para
  detectar duplicados y validar registros. Al trasladarse, el código cambia al prefijo del nuevo refugio.
  Dos refugios no pueden compartir prefijo y un código nunca se reutiliza (el contador se guarda en MySQL).
- **Semáforo** = la gravedad más alta entre: ocupación (amarillo desde 70 %, rojo desde 90 %), agua
  (menos de 15 L/persona amarillo; menos de 7.5 rojo), espacio vital (menos de 3.5 m²/persona rojo),
  recursos críticos sin stock con gente alojada (rojo) y lotes vencidos (amarillo).
- **Reparto**: primero por nivel de prioridad y, a igual nivel, quien lleva más tiempo sin recibir ese recurso.
  La medicina solo se entrega a quien la necesita. Al agua le corresponden 15 L por persona por defecto.
