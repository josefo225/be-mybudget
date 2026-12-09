-- ============================================================================
-- DDL PostgreSQL - Sistema de Finanzas Personales
-- Moneda base fija definida en configuración; montos en moneda de la cuenta
-- y TC hacia la moneda base; sin saldos persistidos en cuenta; eliminación
-- física en transacciones bloqueada si estado = 'CONCILIADA' (vía trigger).
-- ============================================================================

CREATE TABLE moneda (
    id              BIGSERIAL PRIMARY KEY,
    codigo          VARCHAR(10)  NOT NULL UNIQUE,
    nombre          VARCHAR(100) NOT NULL,
    creado_en       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    modificado_en   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    modificado_por  VARCHAR(120) NOT NULL
);

CREATE TABLE configuracion (
    id              BIGSERIAL PRIMARY KEY,
    nombre          VARCHAR(100) NOT NULL UNIQUE,
    valor           VARCHAR(500) NOT NULL,
    descripcion     VARCHAR(255),
    creado_en       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    modificado_en   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    modificado_por  VARCHAR(120) NOT NULL
);

CREATE TABLE categoria (
    id                    BIGSERIAL PRIMARY KEY,
    nombre                VARCHAR(120) NOT NULL,
    descripcion           VARCHAR(255),
    activa                BOOLEAN      NOT NULL DEFAULT TRUE,
    categoria_padre_id    BIGINT       REFERENCES categoria (id) ON DELETE RESTRICT,
    creado_en             TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    modificado_en         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    modificado_por        VARCHAR(120) NOT NULL,
    CONSTRAINT chk_categoria_no_self_parent CHECK (categoria_padre_id IS NULL OR categoria_padre_id <> id)
);

-- Unicidad del nombre dentro del mismo padre (cuando hay padre)
CREATE UNIQUE INDEX uq_categoria_nombre_padre
    ON categoria (nombre, categoria_padre_id)
    WHERE categoria_padre_id IS NOT NULL;

-- Unicidad del nombre entre categorías raíz (sin padre)
CREATE UNIQUE INDEX uq_categoria_nombre_raiz
    ON categoria (nombre)
    WHERE categoria_padre_id IS NULL;

CREATE INDEX idx_categoria_padre ON categoria (categoria_padre_id);

CREATE TABLE cuenta (
    id              BIGSERIAL PRIMARY KEY,
    nombre          VARCHAR(120) NOT NULL,
    moneda_id       BIGINT       NOT NULL REFERENCES moneda (id) ON DELETE RESTRICT,
    tipo_cuenta     VARCHAR(20)  NOT NULL,
    banco           VARCHAR(120) NOT NULL,
    creado_en       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    modificado_en   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    modificado_por  VARCHAR(120) NOT NULL,
    CONSTRAINT chk_cuenta_tipo CHECK (tipo_cuenta IN ('DEBITO', 'CREDITO', 'EFECTIVO'))
);

CREATE INDEX idx_cuenta_moneda ON cuenta (moneda_id);

CREATE TABLE transaccion (
    id                     BIGSERIAL      PRIMARY KEY,
    fecha                  DATE           NOT NULL,
    cuenta_id              BIGINT         NOT NULL REFERENCES cuenta (id) ON DELETE RESTRICT,
    descripcion            VARCHAR(255)   NOT NULL,
    fecha_bancaria         DATE,
    referencia_bancaria    VARCHAR(120),
    descripcion_bancaria   VARCHAR(255),
    flotante               BOOLEAN        NOT NULL DEFAULT FALSE,
    monto                  NUMERIC(19, 4) NOT NULL,
    tc                     NUMERIC(19, 6) NOT NULL,
    categoria_id           BIGINT         REFERENCES categoria (id) ON DELETE SET NULL,
    estado                 VARCHAR(20)    NOT NULL,
    creado_en              TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    modificado_en          TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    modificado_por         VARCHAR(120)   NOT NULL,
    CONSTRAINT chk_transaccion_estado CHECK (estado IN ('PROYECTADA', 'PENDIENTE', 'CONCILIADA')),
    CONSTRAINT chk_transaccion_tc_positivo CHECK (tc > 0)
);

CREATE INDEX idx_transaccion_cuenta_fecha ON transaccion (cuenta_id, fecha);
CREATE INDEX idx_transaccion_estado ON transaccion (estado);
CREATE INDEX idx_transaccion_categoria ON transaccion (categoria_id);

-- Bloquea borrado físico si la transacción está CONCILIADA
CREATE OR REPLACE FUNCTION fn_bloquear_borrado_transaccion_conciliada()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF OLD.estado = 'CONCILIADA' THEN
        RAISE EXCEPTION 'No se puede eliminar una transacción en estado CONCILIADA (id=%).', OLD.id
            USING ERRCODE = 'P0001';
    END IF;
    RETURN OLD;
END;
$$;

CREATE TRIGGER trg_transaccion_bloquear_borrado_conciliada
    BEFORE DELETE ON transaccion
    FOR EACH ROW
    EXECUTE FUNCTION fn_bloquear_borrado_transaccion_conciliada();