-- Journal de traçabilité chaîné par hachage.

-- Tête de chaîne d'un lot : une ligne par lot, verrouillée (SELECT ... FOR UPDATE) pendant
-- chaque ajout pour sérialiser les écritures concurrentes sur un même lot.
CREATE TABLE lot_chain (
    lot_id        VARCHAR(64)              NOT NULL,
    last_sequence BIGINT                   NOT NULL,
    last_hash     VARCHAR(64)              NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_lot_chain PRIMARY KEY (lot_id)
);

-- Maillons de la chaîne. hash = SHA-256(previous_hash + lot_id + type + payload + recorded_at).
CREATE TABLE trace_event (
    id            UUID                     NOT NULL,
    lot_id        VARCHAR(64)              NOT NULL,
    sequence      BIGINT                   NOT NULL,
    event_type    VARCHAR(32)              NOT NULL,
    payload       VARCHAR(4096)            NOT NULL,
    recorded_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    previous_hash VARCHAR(64)              NOT NULL,
    hash          VARCHAR(64)              NOT NULL,
    CONSTRAINT pk_trace_event PRIMARY KEY (id),
    -- Filet de sécurité : deux maillons ne peuvent jamais occuper la même position
    CONSTRAINT uk_trace_event_lot_sequence UNIQUE (lot_id, sequence),
    CONSTRAINT fk_trace_event_lot_chain FOREIGN KEY (lot_id) REFERENCES lot_chain (lot_id),
    CONSTRAINT ck_trace_event_sequence CHECK (sequence >= 0)
);
