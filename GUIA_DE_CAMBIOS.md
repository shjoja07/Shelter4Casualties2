# Decisiones de diseño y evolución

Este documento describe por qué el producto final funciona como funciona. No es una lista de tareas
pendientes ni una guía de instrucciones para versiones antiguas; para instalar y operar la versión actual,
consulta `README.md` y `GUIA_PROYECTO.md`.

## Decisiones vigentes

### Persistencia centralizada en MySQL

La aplicación pasó de una persistencia local en JSON a MySQL con JDBC. MySQL permite mantener los datos
compartidos en una fuente de verdad y aplicar restricciones relacionales. La aplicación conserva una
arquitectura por capas: las vistas capturan y muestran información; los controladores coordinan; servicios
aplican reglas; DAOs leen y escriben mediante procedimientos almacenados.

Esta decisión requiere que el servicio MySQL esté iniciado y que `db.properties` contenga la conexión local.
No se debe buscar ni usar `datos_shelter.json`: no forma parte del almacenamiento vigente.

### Inventario explícito desde la creación del albergue

Cada albergue inicia con todos los tipos de recurso registrados con cantidad cero. La ausencia de una fila
ya no puede confundirse con disponibilidad: los tipos críticos sin stock vigente elevan el semáforo a ROJO.
La edición de cantidades y el registro de lotes hacen visible el stock real sin asumir inventario inexistente.

El inventario se gestiona por lote, unidad, cantidad y vencimiento. Solo el stock no vencido se considera
vigente para el tablero y el reparto. Esto hace posible rastrear vencimientos y descontar con precisión.

### Semáforo basado en la peor condición

El estado de cada albergue refleja la condición más grave entre los indicadores capturados, en lugar de
promediar necesidades distintas. La regla evita que un valor favorable o la falta de un registro oculte una
carencia crítica. La etiqueta del estado se presenta además del color para facilitar la lectura.

El indicador de agua distingue el stock total del consumo recomendado: presenta litros vigentes por persona
alojada y días estimados según el mínimo de 15 litros por persona al día. De este modo, una cantidad como
140 litros no se etiqueta erróneamente como 140 litros por persona.

### Entregas con cobertura y reposición operativa

El reparto original registraba una entrega sin indicar cuándo debía volver a evaluarse. En el producto final,
cada constancia conserva la cantidad y los días de cobertura. El inventario se descuenta al confirmar la
entrega; las existencias nunca se mantienen artificialmente infinitas.

Al vencer la cobertura, la persona vuelve a ser elegible para una próxima ronda. El tablero muestra rondas
vencidas, stock disponible y una estimación del déficit tomando como referencia la ración sugerida para un
día. El usuario decide y registra manualmente la siguiente entrega y las entradas de inventario. No hay
consumo diario automático, sensor, notificación externa ni orden automática de reposición.

### Interfaz de operación

La GUI y la consola utilizan las mismas reglas de dominio. En la gestión de lotes, el nombre se propone según
el recurso seleccionado y el vencimiento se elige con un selector de fecha. Los reportes y filtros consultan
los datos persistidos, en vez de depender de una copia JSON local.

## Evolución relevante

1. **Prototipo local:** permitió validar el flujo de registro de refugios, damnificados y recursos. La
   persistencia JSON fue sustituida y no debe usarse para ejecutar la entrega final.
2. **Persistencia relacional:** se incorporaron MySQL, DAO, procedimientos almacenados y un esquema con
   restricciones para entidades, lotes y constancias.
3. **Consistencia de inventario:** todos los recursos se inicializan en cero; las carencias no se ocultan por
   registros ausentes y el stock se controla por lote y vencimiento.
4. **Trazabilidad del reparto:** se incorporó la cobertura temporal, el descuento de stock, el historial y la
   elegibilidad para rondas posteriores.
5. **Operación y documentación:** se agregaron avisos de reposición en la aplicación, la migración no
   destructiva para bases existentes y guías de instalación, operación, arquitectura y validación.

## Consecuencias y límites

- `database.sql` es para una instalación de demostración nueva y elimina/recrea tablas. Para conservar una
  base existente, se usa `database_migracion.sql`.
- Las credenciales y los datos de conexión son locales; no se deben incluir en commits.
- La cobertura y el déficit son estimaciones operativas basadas en cantidades registradas. El sistema no sabe
  cuánto consume físicamente cada persona fuera de las entregas que el usuario registra.
- Los avisos son visibles en el tablero mientras se usa la aplicación. La reposición requiere una decisión y
  una acción manual del encargado.
- Sphere orienta la evaluación, pero solo se calculan indicadores para los que la aplicación captura datos.
  Los indicadores no implementados se identifican en `MinimosSphere.md`.
- El proyecto no implementa cuentas de usuario, autorización por roles ni distribución de notificaciones.

## Validación de la entrega

La lógica de negocio dispone de pruebas automatizadas ejecutables sin MySQL. La operación completa requiere
un JDK compatible, MySQL en ejecución, el esquema instalado y las credenciales locales configuradas. Los
pasos exactos y los errores comunes están en `GUIA_PROYECTO.md`.
