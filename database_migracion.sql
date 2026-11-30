-- =====================================================================================
--  SHELTER 4 CASUALTIES · Migración no destructiva para MySQL 8.0.16+
--
--  Ejecutar en una base shelter4casualties EXISTENTE para añadir la cobertura de entregas
--  y completar el inventario inicial. Actualiza sp_insertar_albergue y sp_listar_historial.
--  Es idempotente: puede volver a ejecutarse y conserva los datos y existencias.
--  No ejecutar database.sql después: ese archivo elimina y recrea todas las tablas.
-- =====================================================================================

USE shelter4casualties;

-- Agrega la cobertura solo si la columna todavía no existe. Las entregas antiguas quedan
-- con un día de cobertura por defecto.
SET @agregar_columna_cobertura = (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE registro_asignacion ADD COLUMN dias_cobertura INT NOT NULL DEFAULT 1',
              'SELECT 1')
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'registro_asignacion'
      AND column_name = 'dias_cobertura'
);
PREPARE migracion_stmt FROM @agregar_columna_cobertura;
EXECUTE migracion_stmt;
DEALLOCATE PREPARE migracion_stmt;

-- Corrige valores inválidos preexistentes antes de aplicar la restricción.
UPDATE registro_asignacion
SET dias_cobertura = 1
WHERE id > 0
  AND (dias_cobertura IS NULL OR dias_cobertura <= 0);

-- MySQL 8.0.16+ aplica CHECK; se añade solo si aún no está definido.
SET @agregar_check_cobertura = (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE registro_asignacion ADD CONSTRAINT ck_registro_cobertura CHECK (dias_cobertura > 0)',
              'SELECT 1')
    FROM information_schema.table_constraints
    WHERE constraint_schema = DATABASE()
      AND table_name = 'registro_asignacion'
      AND constraint_name = 'ck_registro_cobertura'
      AND constraint_type = 'CHECK'
);
PREPARE migracion_stmt FROM @agregar_check_cobertura;
EXECUTE migracion_stmt;
DEALLOCATE PREPARE migracion_stmt;

-- Añade en cada refugio los tipos que no están registrados; nunca reemplaza ni modifica stock.
INSERT INTO recurso (id_albergue, codigo_tipo, nombre, unidad, cantidad_disponible)
SELECT a.id, catalogo.codigo, catalogo.nombre, catalogo.unidad, 0
FROM albergue AS a
CROSS JOIN (
    SELECT 'AGUA' AS codigo, 'Agua potable' AS nombre, 'litros' AS unidad
    UNION ALL SELECT 'ALIMENTO', 'Alimento', 'unidades'
    UNION ALL SELECT 'MEDICINA', 'Medicina', 'unidades'
    UNION ALL SELECT 'ABRIGO', 'Abrigo', 'unidades'
    UNION ALL SELECT 'HIGIENE', 'Higiene', 'unidades'
) AS catalogo
WHERE NOT EXISTS (
    SELECT 1
    FROM recurso AS r
    WHERE r.id_albergue = a.id
      AND r.codigo_tipo = catalogo.codigo
);

-- Sustituye el procedimiento sin borrar tablas ni datos. El albergue y sus cinco recursos
-- iniciales se crean en una sola transacción.
DROP PROCEDURE IF EXISTS sp_insertar_albergue;
DROP PROCEDURE IF EXISTS sp_listar_historial;

DELIMITER $$

CREATE PROCEDURE sp_insertar_albergue(
    IN p_id          VARCHAR(20),
    IN p_nombre      VARCHAR(100),
    IN p_distrito    VARCHAR(80),
    IN p_tipo        VARCHAR(60),
    IN p_capacidad   INT,
    IN p_area        DECIMAL(10, 2)
)
BEGIN
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    START TRANSACTION;
    IF EXISTS (SELECT 1 FROM albergue WHERE id = p_id) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Ya existe un albergue con ese ID.';
    END IF;

    INSERT INTO albergue (id, nombre, distrito, tipo_infraestructura, capacidad_maxima, area_m2)
    VALUES (p_id, p_nombre, p_distrito, p_tipo, p_capacidad, p_area);

    INSERT INTO recurso (id_albergue, codigo_tipo, nombre, unidad, cantidad_disponible)
    VALUES (p_id, 'AGUA', 'Agua potable', 'litros', 0),
           (p_id, 'ALIMENTO', 'Alimento', 'unidades', 0),
           (p_id, 'MEDICINA', 'Medicina', 'unidades', 0),
           (p_id, 'ABRIGO', 'Abrigo', 'unidades', 0),
           (p_id, 'HIGIENE', 'Higiene', 'unidades', 0);
    COMMIT;
END$$

CREATE PROCEDURE sp_listar_historial()
BEGIN
    SELECT id, id_albergue, id_damnificado, dni, nombre_damnificado, recurso, unidad, cantidad,
           fecha_hora, dias_cobertura
    FROM registro_asignacion
    ORDER BY fecha_hora, id;
END$$

DELIMITER ;
