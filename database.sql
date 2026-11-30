-- =====================================================================================
--  SHELTER 4 CASUALTIES · Base de datos MySQL 8
--  Algoritmos II · Ingeniería de Software · UNMSM
--
--  Cómo usarlo: abrir este archivo en MySQL Workbench y ejecutarlo completo (rayo ⚡).
--  ATENCIÓN: el script es re-ejecutable y REINICIA los datos (borra y vuelve a crear las
--  tablas con los datos de prueba). No lo ejecutes sobre una base con datos reales.
--
--  Requiere MySQL 8.0.16 o superior (por las restricciones CHECK).
-- =====================================================================================

CREATE DATABASE IF NOT EXISTS shelter4casualties
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

USE shelter4casualties;

-- Se borran en orden inverso a sus dependencias para poder volver a ejecutar el script
DROP TABLE IF EXISTS registro_asignacion;
DROP TABLE IF EXISTS recurso;
DROP TABLE IF EXISTS damnificado_vulnerable;
DROP TABLE IF EXISTS damnificado_menor;
DROP TABLE IF EXISTS damnificado;
DROP TABLE IF EXISTS albergue;
DROP TABLE IF EXISTS tipo_recurso;

-- =====================================================================================
-- 1. TABLAS
-- =====================================================================================

-- Catálogo de tipos de recurso (enum TipoRecurso de Java). AGUA, ALIMENTO y MEDICINA son críticos.
CREATE TABLE tipo_recurso (
    codigo      VARCHAR(10)  NOT NULL,
    nombre      VARCHAR(30)  NOT NULL,
    es_critico  BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tipo_recurso PRIMARY KEY (codigo)
) ENGINE = InnoDB;

-- Albergue temporal (clase Albergue). La ocupación NO se guarda: se cuenta en la tabla damnificado.
CREATE TABLE albergue (
    id                           VARCHAR(20)    NOT NULL,
    nombre                       VARCHAR(100)   NOT NULL,
    distrito                     VARCHAR(80)    NOT NULL DEFAULT '',
    tipo_infraestructura         VARCHAR(60)    NOT NULL DEFAULT 'No especificada',
    capacidad_maxima             INT            NOT NULL,
    area_m2                      DECIMAL(10, 2) NOT NULL DEFAULT 0,
    -- Contador de códigos de damnificado: evita reutilizar el código de alguien que ya salió
    siguiente_numero_damnificado INT            NOT NULL DEFAULT 1,
    creado_en                    TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_albergue PRIMARY KEY (id),
    CONSTRAINT ck_albergue_nombre CHECK (CHAR_LENGTH(TRIM(nombre)) > 0),
    CONSTRAINT ck_albergue_capacidad CHECK (capacidad_maxima > 0),
    CONSTRAINT ck_albergue_area CHECK (area_m2 >= 0),
    CONSTRAINT ck_albergue_contador CHECK (siguiente_numero_damnificado >= 1)
) ENGINE = InnoDB;

-- Datos comunes de todo damnificado (clase abstracta Damnificado).
-- id = código asignado por el refugio (ej. REFCE-00001); cambia si la persona se traslada.
CREATE TABLE damnificado (
    id               VARCHAR(20)       NOT NULL,
    id_albergue      VARCHAR(20)       NOT NULL,
    tipo             ENUM ('GENERAL', 'MENOR', 'VULNERABLE') NOT NULL,
    dni              CHAR(8)           NOT NULL,
    nombre_completo  VARCHAR(120)      NOT NULL,
    edad             TINYINT UNSIGNED  NOT NULL,
    atencion_medica  BOOLEAN           NOT NULL DEFAULT FALSE,
    fecha_ingreso    TIMESTAMP         NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_damnificado PRIMARY KEY (id),
    CONSTRAINT uq_damnificado_dni UNIQUE (dni),
    CONSTRAINT fk_damnificado_albergue FOREIGN KEY (id_albergue) REFERENCES albergue (id)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT ck_damnificado_codigo CHECK (id REGEXP '^[A-Z0-9]{3,5}-[0-9]{5}$'),
    CONSTRAINT ck_damnificado_dni CHECK (dni REGEXP '^[0-9]{8}$'),
    CONSTRAINT ck_damnificado_nombre CHECK (CHAR_LENGTH(TRIM(nombre_completo)) > 0),
    CONSTRAINT ck_damnificado_edad CHECK (edad <= 120),
    CONSTRAINT ck_damnificado_menor_edad CHECK (tipo <> 'MENOR' OR edad < 18)
) ENGINE = InnoDB;

-- Datos propios de DamnificadoMenor (relación 1 a 1 con damnificado).
CREATE TABLE damnificado_menor (
    id_damnificado  VARCHAR(20)   NOT NULL,
    dni_tutor       CHAR(8)       NULL,      -- NULL = menor no acompañado (prioridad ALTA)
    nombre_tutor    VARCHAR(120)  NULL,
    parentesco      VARCHAR(40)   NULL,
    CONSTRAINT pk_damnificado_menor PRIMARY KEY (id_damnificado),
    CONSTRAINT fk_menor_damnificado FOREIGN KEY (id_damnificado) REFERENCES damnificado (id)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT ck_menor_dni_tutor CHECK (dni_tutor IS NULL OR dni_tutor REGEXP '^[0-9]{8}$')
) ENGINE = InnoDB;

-- Datos propios de DamnificadoVulnerable (relación 1 a 1 con damnificado).
CREATE TABLE damnificado_vulnerable (
    id_damnificado      VARCHAR(20)   NOT NULL,
    condicion           VARCHAR(120)  NOT NULL DEFAULT '',
    estado_gestacion    BOOLEAN       NOT NULL DEFAULT FALSE,
    enfermedad_cronica  BOOLEAN       NOT NULL DEFAULT FALSE,
    atendido            BOOLEAN       NOT NULL DEFAULT FALSE,
    estable             BOOLEAN       NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_damnificado_vulnerable PRIMARY KEY (id_damnificado),
    CONSTRAINT fk_vulnerable_damnificado FOREIGN KEY (id_damnificado) REFERENCES damnificado (id)
        ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE = InnoDB;

-- Lote de un recurso en el inventario de un albergue (clase Recurso).
CREATE TABLE recurso (
    id                   INT            NOT NULL AUTO_INCREMENT,
    id_albergue          VARCHAR(20)    NOT NULL,
    codigo_tipo          VARCHAR(10)    NOT NULL,
    nombre               VARCHAR(80)    NOT NULL,
    unidad               VARCHAR(20)    NOT NULL,
    cantidad_disponible  DECIMAL(12, 3) NOT NULL DEFAULT 0,
    fecha_vencimiento    DATE           NULL,     -- NULL = el lote no vence
    CONSTRAINT pk_recurso PRIMARY KEY (id),
    CONSTRAINT fk_recurso_albergue FOREIGN KEY (id_albergue) REFERENCES albergue (id)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CONSTRAINT fk_recurso_tipo FOREIGN KEY (codigo_tipo) REFERENCES tipo_recurso (codigo)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT ck_recurso_cantidad CHECK (cantidad_disponible >= 0),
    CONSTRAINT ck_recurso_nombre CHECK (CHAR_LENGTH(TRIM(nombre)) > 0),
    INDEX ix_recurso_albergue_tipo (id_albergue, codigo_tipo)
) ENGINE = InnoDB;

-- Constancia de entrega (clase RegistroAsignacion, RNF-06).
-- Es un documento histórico: copia el código, DNI y nombre de la persona en el momento de la
-- entrega, por eso id_damnificado NO es llave foránea (la persona puede salir o trasladarse).
CREATE TABLE registro_asignacion (
    id                  BIGINT          NOT NULL AUTO_INCREMENT,
    id_albergue         VARCHAR(20)     NOT NULL,
    id_damnificado      VARCHAR(20)     NOT NULL,
    dni                 CHAR(8)         NOT NULL,
    nombre_damnificado  VARCHAR(120)    NOT NULL,
    recurso             VARCHAR(80)     NOT NULL,
    unidad              VARCHAR(20)     NOT NULL,
    cantidad            DECIMAL(12, 3)  NOT NULL,
    dias_cobertura      INT             NOT NULL DEFAULT 1,
    fecha_hora          DATETIME(3)     NOT NULL,
    CONSTRAINT pk_registro_asignacion PRIMARY KEY (id),
    CONSTRAINT fk_registro_albergue FOREIGN KEY (id_albergue) REFERENCES albergue (id)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT ck_registro_cantidad CHECK (cantidad > 0),
    CONSTRAINT ck_registro_cobertura CHECK (dias_cobertura > 0),
    INDEX ix_registro_albergue_recurso (id_albergue, recurso),
    INDEX ix_registro_damnificado (id_damnificado)
) ENGINE = InnoDB;

-- =====================================================================================
-- 2. PROCEDIMIENTOS ALMACENADOS
-- =====================================================================================

DROP PROCEDURE IF EXISTS sp_listar_albergues;
DROP PROCEDURE IF EXISTS sp_insertar_albergue;
DROP PROCEDURE IF EXISTS sp_listar_damnificados;
DROP PROCEDURE IF EXISTS sp_insertar_damnificado;
DROP PROCEDURE IF EXISTS sp_trasladar_damnificado;
DROP PROCEDURE IF EXISTS sp_registrar_salida;
DROP PROCEDURE IF EXISTS sp_listar_historial;
DROP PROCEDURE IF EXISTS sp_reporte_albergue;
DROP PROCEDURE IF EXISTS sp_stock_vigente;

DELIMITER $$

-- ---------------------------------------------------------------------------------
-- Listado de albergues (lo usa AlbergueDAO.listar al iniciar la aplicación)
-- ---------------------------------------------------------------------------------
CREATE PROCEDURE sp_listar_albergues()
BEGIN
    SELECT id, nombre, distrito, tipo_infraestructura, capacidad_maxima, area_m2,
           siguiente_numero_damnificado
    FROM albergue
    ORDER BY creado_en, id;
END$$

-- ---------------------------------------------------------------------------------
-- Inserción de un albergue (parámetros IN)
-- ---------------------------------------------------------------------------------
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

    -- Todo albergue empieza con el catálogo completo, aunque todavía no tenga stock.
    INSERT INTO recurso (id_albergue, codigo_tipo, nombre, unidad, cantidad_disponible)
    VALUES (p_id, 'AGUA', 'Agua potable', 'litros', 0),
           (p_id, 'ALIMENTO', 'Alimento', 'unidades', 0),
           (p_id, 'MEDICINA', 'Medicina', 'unidades', 0),
           (p_id, 'ABRIGO', 'Abrigo', 'unidades', 0),
           (p_id, 'HIGIENE', 'Higiene', 'unidades', 0);
    COMMIT;
END$$

-- ---------------------------------------------------------------------------------
-- Listado de damnificados con los datos de su subtipo (LEFT JOIN a las tablas hijas)
-- ---------------------------------------------------------------------------------
CREATE PROCEDURE sp_listar_damnificados()
BEGIN
    SELECT d.id, d.id_albergue, d.tipo, d.dni, d.nombre_completo, d.edad, d.atencion_medica,
           m.dni_tutor, m.nombre_tutor, m.parentesco,
           v.condicion, v.estado_gestacion, v.enfermedad_cronica, v.atendido, v.estable
    FROM damnificado d
             LEFT JOIN damnificado_menor m ON m.id_damnificado = d.id
             LEFT JOIN damnificado_vulnerable v ON v.id_damnificado = d.id
    ORDER BY d.id_albergue, d.fecha_ingreso, d.id;
END$$

-- ---------------------------------------------------------------------------------
-- Registro de ingreso (RF-02): damnificado + datos de su subtipo + contador del albergue,
-- todo en UNA transacción. Si algo falla, nada queda a medias (ROLLBACK).
-- ---------------------------------------------------------------------------------
CREATE PROCEDURE sp_insertar_damnificado(
    IN p_id                 VARCHAR(20),
    IN p_id_albergue        VARCHAR(20),
    IN p_tipo               VARCHAR(10),
    IN p_dni                CHAR(8),
    IN p_nombre             VARCHAR(120),
    IN p_edad               INT,
    IN p_atencion_medica    BOOLEAN,
    IN p_dni_tutor          CHAR(8),
    IN p_nombre_tutor       VARCHAR(120),
    IN p_parentesco         VARCHAR(40),
    IN p_condicion          VARCHAR(120),
    IN p_estado_gestacion   BOOLEAN,
    IN p_enfermedad_cronica BOOLEAN,
    IN p_atendido           BOOLEAN,
    IN p_estable            BOOLEAN,
    IN p_siguiente_numero   INT
)
BEGIN
    DECLARE v_ocupados INT;
    DECLARE v_capacidad INT;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
        BEGIN
            ROLLBACK;
            RESIGNAL;
        END;

    START TRANSACTION;
    -- Se bloquea la fila del albergue para que dos ingresos simultáneos no superen la capacidad
    SELECT capacidad_maxima INTO v_capacidad FROM albergue WHERE id = p_id_albergue FOR UPDATE;
    IF v_capacidad IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'El albergue no existe.';
    END IF;
    SELECT COUNT(*) INTO v_ocupados FROM damnificado WHERE id_albergue = p_id_albergue;
    IF v_ocupados >= v_capacidad THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'El albergue no tiene cupo.';
    END IF;

    INSERT INTO damnificado (id, id_albergue, tipo, dni, nombre_completo, edad, atencion_medica)
    VALUES (p_id, p_id_albergue, p_tipo, p_dni, p_nombre, p_edad, p_atencion_medica);

    IF p_tipo = 'MENOR' THEN
        INSERT INTO damnificado_menor (id_damnificado, dni_tutor, nombre_tutor, parentesco)
        VALUES (p_id, p_dni_tutor, p_nombre_tutor, p_parentesco);
    ELSEIF p_tipo = 'VULNERABLE' THEN
        INSERT INTO damnificado_vulnerable (id_damnificado, condicion, estado_gestacion, enfermedad_cronica,
                                            atendido, estable)
        VALUES (p_id, IFNULL(p_condicion, ''), p_estado_gestacion, p_enfermedad_cronica, p_atendido, p_estable);
    END IF;

    UPDATE albergue
    SET siguiente_numero_damnificado = GREATEST(siguiente_numero_damnificado, p_siguiente_numero)
    WHERE id = p_id_albergue;
    COMMIT;
END$$

-- ---------------------------------------------------------------------------------
-- Derivación (RF-08): la persona cambia de albergue y de código. Las tablas hijas se
-- actualizan solas por ON UPDATE CASCADE.
-- ---------------------------------------------------------------------------------
CREATE PROCEDURE sp_trasladar_damnificado(
    IN p_id_actual          VARCHAR(20),
    IN p_id_nuevo           VARCHAR(20),
    IN p_id_destino         VARCHAR(20),
    IN p_siguiente_destino  INT
)
BEGIN
    DECLARE v_ocupados INT;
    DECLARE v_capacidad INT;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
        BEGIN
            ROLLBACK;
            RESIGNAL;
        END;

    START TRANSACTION;
    SELECT capacidad_maxima INTO v_capacidad FROM albergue WHERE id = p_id_destino FOR UPDATE;
    SELECT COUNT(*) INTO v_ocupados FROM damnificado WHERE id_albergue = p_id_destino;
    IF v_capacidad IS NULL OR v_ocupados >= v_capacidad THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'El albergue de destino no existe o no tiene cupo.';
    END IF;

    UPDATE damnificado SET id = p_id_nuevo, id_albergue = p_id_destino WHERE id = p_id_actual;
    IF ROW_COUNT() = 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'El damnificado a trasladar no existe.';
    END IF;

    UPDATE albergue
    SET siguiente_numero_damnificado = GREATEST(siguiente_numero_damnificado, p_siguiente_destino)
    WHERE id = p_id_destino;
    COMMIT;
END$$

-- ---------------------------------------------------------------------------------
-- Salida voluntaria (RF-08): eliminación con parámetro IN. Los datos del subtipo se
-- eliminan por ON DELETE CASCADE; las constancias de entrega se conservan.
-- ---------------------------------------------------------------------------------
CREATE PROCEDURE sp_registrar_salida(IN p_id_damnificado VARCHAR(20))
BEGIN
    DELETE FROM damnificado WHERE id = p_id_damnificado;
    IF ROW_COUNT() = 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'El damnificado no está alojado.';
    END IF;
END$$

-- ---------------------------------------------------------------------------------
-- Historial de entregas en orden cronológico
-- ---------------------------------------------------------------------------------
CREATE PROCEDURE sp_listar_historial()
BEGIN
    SELECT id, id_albergue, id_damnificado, dni, nombre_damnificado, recurso, unidad, cantidad,
           fecha_hora, dias_cobertura
    FROM registro_asignacion
    ORDER BY fecha_hora, id;
END$$

-- ---------------------------------------------------------------------------------
-- REPORTE con parámetros IN y OUT: ocupación y entregas de un albergue
-- ---------------------------------------------------------------------------------
CREATE PROCEDURE sp_reporte_albergue(
    IN  p_id_albergue      VARCHAR(20),
    OUT p_ocupados         INT,
    OUT p_capacidad        INT,
    OUT p_entregas         INT,
    OUT p_total_entregado  DECIMAL(14, 3)
)
BEGIN
    SELECT capacidad_maxima INTO p_capacidad FROM albergue WHERE id = p_id_albergue;
    SELECT COUNT(*) INTO p_ocupados FROM damnificado WHERE id_albergue = p_id_albergue;
    SELECT COUNT(*), IFNULL(SUM(cantidad), 0)
    INTO p_entregas, p_total_entregado
    FROM registro_asignacion
    WHERE id_albergue = p_id_albergue;
END$$

-- ---------------------------------------------------------------------------------
-- REPORTE con parámetros IN y OUT: stock VIGENTE (no vencido) de un tipo de recurso
-- ---------------------------------------------------------------------------------
CREATE PROCEDURE sp_stock_vigente(
    IN  p_id_albergue  VARCHAR(20),
    IN  p_codigo_tipo  VARCHAR(10),
    OUT p_total        DECIMAL(14, 3)
)
BEGIN
    SELECT IFNULL(SUM(cantidad_disponible), 0)
    INTO p_total
    FROM recurso
    WHERE id_albergue = p_id_albergue
      AND codigo_tipo = p_codigo_tipo
      AND (fecha_vencimiento IS NULL OR fecha_vencimiento >= CURDATE());
END$$

DELIMITER ;

-- =====================================================================================
-- 3. DATOS INICIALES DE PRUEBA (ficticios: nombres y DNI inventados)
-- =====================================================================================

INSERT INTO tipo_recurso (codigo, nombre, es_critico) VALUES
    ('AGUA', 'Agua', TRUE),
    ('ALIMENTO', 'Alimentos', TRUE),
    ('MEDICINA', 'Medicina', TRUE),
    ('ABRIGO', 'Abrigo', FALSE),
    ('HIGIENE', 'Higiene', FALSE);

-- Se insertan con el procedimiento, igual que lo hace la aplicación.
-- Prefijos de códigos: Refugio Central → REFCE, Refugio Norte → REFNO,
-- Coliseo San Miguel → COLSA, Colegio Callao → COLCA (deben ser únicos en la red).
CALL sp_insertar_albergue('A1', 'Refugio Central', 'Lima Centro', 'Coliseo', 2, 14.00);
CALL sp_insertar_albergue('A2', 'Refugio Norte', 'Los Olivos', 'Colegio', 5, 40.00);
CALL sp_insertar_albergue('A3', 'Coliseo San Miguel', 'San Miguel', 'Coliseo', 50, 200.00);
CALL sp_insertar_albergue('A4', 'Colegio Callao', 'Callao', 'Colegio', 50, 200.00);

-- A1 queda lleno (2 de 2): estado ROJO por ocupación y por falta de alimento y medicina.
CALL sp_insertar_damnificado('REFCE-00001', 'A1', 'GENERAL', '41234567', 'Carlos Huamán Torres', 34, FALSE,
                             NULL, NULL, NULL, NULL, FALSE, FALSE, FALSE, FALSE, 2);
CALL sp_insertar_damnificado('REFCE-00002', 'A1', 'VULNERABLE', '45678901', 'María Flores Quispe', 27, TRUE,
                             NULL, NULL, NULL, 'Gestante de 7 meses', TRUE, FALSE, FALSE, FALSE, 3);

-- A2: una menor acompañada por su madre y un adulto mayor con enfermedad crónica.
CALL sp_insertar_damnificado('REFNO-00001', 'A2', 'MENOR', '72345678', 'Lucía Ramos Paredes', 9, FALSE,
                             '43210987', 'Ana Paredes Soto', 'Madre', NULL, FALSE, FALSE, FALSE, FALSE, 2);
CALL sp_insertar_damnificado('REFNO-00002', 'A2', 'VULNERABLE', '08123456', 'Jorge Salazar Ríos', 68, FALSE,
                             NULL, NULL, NULL, 'Diabetes tipo 2', FALSE, TRUE, FALSE, FALSE, 3);

INSERT INTO recurso (id_albergue, codigo_tipo, nombre, unidad, cantidad_disponible, fecha_vencimiento) VALUES
    ('A2', 'ALIMENTO', 'Arroz', 'kg', 25.000, NULL),
    ('A2', 'MEDICINA', 'Metformina 850 mg', 'tabletas', 60.000, '2027-06-30'),
    ('A3', 'MEDICINA', 'Paracetamol 500 mg', 'tabletas', 100.000, NULL),
    ('A3', 'ALIMENTO', 'Leche evaporada', 'latas', 50.000, '2027-03-31'),
    ('A4', 'ABRIGO', 'Frazadas', 'unidades', 30.000, NULL);

UPDATE recurso SET cantidad_disponible = 40.000
WHERE id_albergue = 'A1' AND codigo_tipo = 'AGUA' AND nombre = 'Agua potable';
UPDATE recurso SET cantidad_disponible = 100.000, fecha_vencimiento = '2027-12-31'
WHERE id_albergue = 'A4' AND codigo_tipo = 'AGUA' AND nombre = 'Agua potable';

INSERT INTO registro_asignacion (id_albergue, id_damnificado, dni, nombre_damnificado, recurso, unidad,
                                 cantidad, fecha_hora) VALUES
    ('A1', 'REFCE-00002', '45678901', 'María Flores Quispe', 'Agua potable', 'litros', 15.000, '2026-11-11 09:20:21.000'),
    ('A1', 'REFCE-00001', '41234567', 'Carlos Huamán Torres', 'Agua potable', 'litros', 15.000, '2026-11-11 09:20:21.000');

-- Comprobación rápida (opcional): ocupación y entregas del Refugio Central
-- CALL sp_reporte_albergue('A1', @ocupados, @capacidad, @entregas, @total);
-- SELECT @ocupados AS ocupados, @capacidad AS capacidad, @entregas AS entregas, @total AS total_entregado;
