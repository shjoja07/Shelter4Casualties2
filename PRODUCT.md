# Ficha del producto

## Identidad y propósito

**Shelter 4 Casualties** es una aplicación de escritorio en español para apoyar al personal encargado de
albergues temporales durante emergencias. Permite controlar la red de albergues, las personas alojadas y los
lotes de recursos; prioriza la atención de personas vulnerables y muestra alertas operativas y de referencia
humanitaria.

Es un proyecto académico final de Algoritmos II, de Ingeniería de Software de la Universidad Nacional Mayor
de San Marcos. No es un servicio público ni sustituye la evaluación de profesionales humanitarios.

## Usuario y tareas

El usuario previsto es el encargado de un albergue. Desde una interfaz gráfica Swing —y una alternativa de
consola— puede:

- registrar albergues, ingresos, derivaciones y salidas;
- consultar ocupación, cupos, ubicación y prioridad;
- registrar y actualizar inventario por lote, unidad y fecha de vencimiento;
- planificar y confirmar entregas a damnificados, consultar el historial y deshacer la última ronda;
- ver el estado de cada albergue, aplicar filtros y recibir avisos de recursos faltantes o rondas vencidas;
- consultar reportes de ocupación, entregas y stock vigente.

## Reglas del producto

- La ocupación se deriva de las personas registradas; no se mantiene como un contador independiente.
- Cada persona recibe un código propio del albergue. DNI y nombre se validan para evitar duplicados.
- La prioridad se calcula como CRÍTICA, ALTA, MEDIA o BAJA. La medicina solo se ofrece a personas que el modelo
  identifica como necesitadas.
- Todo albergue comienza con los cinco tipos de recurso registrados en cero. Los lotes vencidos no cuentan
  como stock vigente.
- El semáforo refleja la condición más grave de ocupación, agua, espacio vital y recursos críticos sin stock
  vigente; los lotes vencidos añaden una advertencia. Su etiqueta textual acompaña al color.
- El reparto descuenta stock en el momento de la entrega y conserva una constancia. Cada constancia registra
  una cantidad y días de cobertura; al vencer, la persona vuelve a quedar elegible para una nueva ronda.
- El tablero avisa cuando una ronda vence y estima si el stock vigente alcanza para una ración sugerida de un
  día. El sistema no distribuye ni descuenta recursos automáticamente con el paso del tiempo: el usuario
  confirma las rondas y registra las reposiciones.
- Para agua, el indicador muestra litros disponibles por ocupante y días estimados al mínimo de
  15 L/persona/día.

## Plataforma y dependencias

- Java 17 o posterior (JDK).
- Interfaz Java Swing/Java2D, incluida en el JDK.
- MySQL Server 8.0.16 o posterior y MySQL Connector/J 9.1.0, incluido en `lib/`.
- MySQL Workbench es la herramienta recomendada para preparar la base de datos.
- No usa framework web ni sistema de construcción Maven/Gradle. Se compila con `javac`.

## Persistencia y datos

MySQL es la fuente de verdad. El arranque carga albergues, personas, lotes e historial; cada operación se
persiste al confirmarse, y los cambios de inventario y sus constancias se escriben en transacción. Las
credenciales locales van en `db.properties`, archivo ignorado por Git; `db.properties.ejemplo` es la plantilla.

`database.sql` crea/recrea el esquema y datos ficticios de demostración; es destructivo con las tablas.
`database_migracion.sql` actualiza una base existente conservando sus existencias y datos. No se deben ejecutar
ambos como una misma ruta de instalación.

## Límites conocidos

- El sistema requiere conectividad al servidor MySQL para iniciar y guardar cambios.
- Las alertas de reposición son avisos dentro de la aplicación; no envía notificaciones externas ni órdenes
  de compra.
- La cobertura es una estimación registrada por entrega. El consumo físico real no se mide con sensores ni se
  liquida automáticamente por día.
- Solo se calculan los mínimos Sphere cuyos datos captura la aplicación (agua y espacio vital, además de
  ocupación, recursos críticos y vencimientos). Otros indicadores del manual quedan documentados como
  referencia y requieren datos que el sistema no solicita.
- No incluye autenticación, permisos por rol ni sincronización fuera de la base MySQL configurada.

## Documentación relacionada

- `README.md`: requisitos e inicio rápido.
- `GUIA_PROYECTO.md`: arquitectura, modelo, reglas, instalación, operación, pruebas y solución de problemas.
- `CasosDeUso.md` y `Clases.md`: diagramas de casos de uso y clases.
- `MinimosSphere.md`: valores y alcance de los indicadores humanitarios.
- `GUIA_DE_CAMBIOS.md`: decisiones de diseño y evolución vistas desde el estado final.
