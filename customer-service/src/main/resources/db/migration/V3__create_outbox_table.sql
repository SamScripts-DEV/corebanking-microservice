CREATE TABLE outbox_event (
    id UUID NOT NULL,
    sequence_number BIGINT GENERATED ALWAYS AS IDENTITY,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(30) NOT NULL,
    aggregate_version BIGINT NOT NULL,
    payload JSONB NOT NULL,
    trace_id VARCHAR(32),
    occurred_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    CONSTRAINT pk_outbox_event PRIMARY KEY (id),
    CONSTRAINT uk_outbox_event_aggregate_version UNIQUE (aggregate_id, aggregate_version),
    CONSTRAINT ck_outbox_event_event_type CHECK (event_type IN ('CustomerCreated', 'CustomerUpdated', 'CustomerDeactivated')),
    CONSTRAINT ck_outbox_event_aggregate_version CHECK (aggregate_version >= 1),
    CONSTRAINT ck_outbox_event_trace_id CHECK (trace_id ~ '^[0-9a-f]{32}$')
);

CREATE INDEX ix_outbox_event_unpublished ON outbox_event (sequence_number) WHERE published_at IS NULL;
