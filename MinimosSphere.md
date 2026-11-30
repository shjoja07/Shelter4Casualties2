# Sphere Standards o Estándares Esfera
## ¿Qué son?
Son un conjunto de normas técnicas universales que definen los niveles esenciales de calidad y dignidad que deben garantizarse en una respuesta humanitaria ante desastres naturales o conflictos armados. Aborda 4 sectores:
1. Abastecimiento de agua, saneamiento y promoción de la higiene.
2. Seguridad alimentaria y nutrición.
3. Alojamiento, asentamiento y artículos no alimentarios como ropa.
4. Acción para el control sanitario.

A continuación se documentan los valores de referencia de Sphere considerados por el proyecto. La tabla no
significa que cada indicador se mida automáticamente: la aplicación solo captura datos suficientes para
calcular el agua disponible por persona y el espacio vital por persona. Los indicadores de saneamiento,
distancia, colas, puntos de agua, altura y superficie de asentamiento se conservan como referencia y no
generan alertas automáticas.

## Tabla de Valores Mínimos Sphere

| Constante | Valor | Unidad | Condición/nota |
| --- | --- | --- | --- |
| AGUA_LITROS_PERSONA_DIA_MIN | 15.0 | L/persona/día | Umbral mínimo |
| AGUA_LITROS_PERSONA_DIA_EMERGENCIA | 7.5 | L/persona/día | Solo fase aguda de sequía o emergencia muy corta, de forma temporal |
| AGUA_DISTANCIA_MAX_METROS | 500 | metros | Distancia máxima de una vivienda al punto de agua más cercano |
| AGUA_TIEMPO_COLA_MAX_MINUTOS | 30 | minutos | Tiempo de cola máximo aceptable en un punto de agua |
| AGUA_PERSONAS_POR_GRIFO_MAX | 250 | personas | Flujo de referencia: 7.5 L/min por grifo |
| AGUA_PERSONAS_POR_BOMBA_MAX | 500 | personas | Flujo de referencia: 17 L/min por bomba manual |
| AGUA_PERSONAS_POR_POZO_MAX | 400 | personas | Flujo de referencia: 12.5 L/min por pozo abierto |
| SANEAMIENTO_PERSONAS_POR_INODORO | 20 | personas | Ratio mínimo en el mediano plazo (1 inodoro cada 20 personas) |
| SANEAMIENTO_PERSONAS_POR_INODORO_FASE_INICIAL | 50 | personas | Aceptable solo en fase inicial de una crisis repentina |
| SANEAMIENTO_DISTANCIA_MAX_METROS | 50 | metros | Distancia máxima entre vivienda e inodoro compartido |
| SANEAMIENTO_RATIO_INODOROS_ACCESIBLES | 250 | personas | 1 inodoro accesible (discapacidad) cada 250 personas como mínimo |
| SANEAMIENTO_RATIO_MUJER_HOMBRE | 3:1 | ratio | Proporción de inodoros para mujeres respecto a hombres |
| ESPACIO_VITAL_M2_PERSONA_MIN | 3.5 | m²/persona | Excluye cocina, baño y área de aseo |
| ESPACIO_VITAL_M2_PERSONA_CLIMA_FRIO_MIN | 4.5 | m²/persona | Climas fríos o espacio con cocina/baño interior |
| ESPACIO_VITAL_M2_PERSONA_CLIMA_FRIO_MAX | 5.5 | m²/persona | Límite superior del rango anterior |
| ALTURA_TECHO_MIN_METROS | 2.0 | metros | Altura mínima piso-techo en el punto más alto |
| ALTURA_TECHO_MIN_METROS_CLIMA_CALIDO | 2.6 | metros | Mejorar ventilación en climas cálidos |
| ASENTAMIENTO_M2_PERSONA_CAMPAMENTO | 45 | m²/persona | Asentamiento tipo campamento con todos los servicios dentro |
| ASENTAMIENTO_M2_PERSONA_SERVICIOS_EXTERNOS | 30 | m²/persona | Si los servicios comunales ya existen fuera del asentamiento |

## Fuentes:
- The Sphere Handbook: Humanitarian Charter and Minimum Standards in Humanitarian Response, 4ª edición, Sphere Association, 2018.

## Alcance de la implementación

- **Agua:** compara los litros vigentes por ocupante con los valores de 15 L/persona/día y 7.5 L/persona/día.
  Los días estimados se calculan como stock vigente dividido entre ocupantes por 15 L diarios. Sin ocupantes,
  no se calcula una razón por persona; la ausencia de inventario crítico sigue siendo una alerta del sistema.
- **Espacio vital:** compara el área útil configurada para el albergue con 3.5 m² por ocupante.
- **Otros valores:** son constantes de referencia, no evaluaciones realizadas por la aplicación porque no se
  capturan los datos necesarios.
- **Reglas operativas adicionales:** la ocupación (70 %/90 %), los recursos críticos faltantes y los lotes
  vencidos también influyen en el semáforo; no deben interpretarse como umbrales Sphere de esta tabla.