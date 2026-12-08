CREATE TABLE customer_snapshot (
    customer_id UUID NOT NULL,
    name VARCHAR(100) NOT NULL,
    active BOOLEAN NOT NULL,
    version BIGINT NOT NULL,
    last_event_id UUID NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_customer_snapshot PRIMARY KEY (customer_id),
    CONSTRAINT ck_customer_snapshot_version CHECK (version >= 1)
);
