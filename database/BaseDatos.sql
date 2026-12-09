CREATE ROLE customer_user LOGIN PASSWORD 'change-me-customer';
CREATE DATABASE customer_db OWNER customer_user;
REVOKE ALL ON DATABASE customer_db FROM PUBLIC;

CREATE ROLE account_user LOGIN PASSWORD 'change-me-account';
CREATE DATABASE account_db OWNER account_user;
REVOKE ALL ON DATABASE account_db FROM PUBLIC;

\connect customer_db
SET ROLE customer_user;

CREATE TABLE person (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    name VARCHAR(100) NOT NULL,
    gender VARCHAR(6) NOT NULL,
    age INTEGER NOT NULL,
    identification VARCHAR(10) NOT NULL,
    address VARCHAR(200) NOT NULL,
    phone VARCHAR(10) NOT NULL,
    CONSTRAINT pk_person PRIMARY KEY (id),
    CONSTRAINT uk_person_identification UNIQUE (identification),
    CONSTRAINT ck_person_gender CHECK (gender IN ('MALE', 'FEMALE', 'OTHER')),
    CONSTRAINT ck_person_age CHECK (age BETWEEN 18 AND 120)
);

CREATE TABLE customer (
    id BIGINT NOT NULL,
    customer_id UUID NOT NULL,
    password_hash VARCHAR(60) NOT NULL,
    active BOOLEAN NOT NULL,
    version BIGINT NOT NULL,
    CONSTRAINT pk_customer PRIMARY KEY (id),
    CONSTRAINT fk_customer_person FOREIGN KEY (id) REFERENCES person (id),
    CONSTRAINT uk_customer_customer_id UNIQUE (customer_id)
);

ALTER TABLE person ADD COLUMN lock_version BIGINT NOT NULL DEFAULT 0;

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

\connect account_db
SET ROLE account_user;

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

CREATE TABLE account (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    account_number VARCHAR(10) NOT NULL,
    type VARCHAR(8) NOT NULL,
    initial_balance NUMERIC(15, 2) NOT NULL,
    available_balance NUMERIC(15, 2) NOT NULL,
    customer_id UUID NOT NULL,
    active BOOLEAN NOT NULL,
    CONSTRAINT pk_account PRIMARY KEY (id),
    CONSTRAINT uk_account_account_number UNIQUE (account_number),
    CONSTRAINT ck_account_account_number CHECK (account_number ~ '^[0-9]{6,10}$'),
    CONSTRAINT ck_account_type CHECK (type IN ('SAVINGS', 'CHECKING')),
    CONSTRAINT ck_account_initial_balance CHECK (initial_balance >= 0),
    CONSTRAINT ck_account_available_balance CHECK (available_balance >= 0)
);

CREATE INDEX ix_account_customer_id ON account (customer_id);

CREATE TABLE account_transaction (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    transaction_id UUID NOT NULL,
    account_id BIGINT NOT NULL,
    type VARCHAR(10) NOT NULL,
    amount NUMERIC(15, 2) NOT NULL,
    balance_after NUMERIC(15, 2) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(8) NOT NULL,
    reversal_of BIGINT,
    CONSTRAINT pk_account_transaction PRIMARY KEY (id),
    CONSTRAINT uk_account_transaction_transaction_id UNIQUE (transaction_id),
    CONSTRAINT uk_account_transaction_reversal_of UNIQUE (reversal_of),
    CONSTRAINT fk_account_transaction_account FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT fk_account_transaction_reversal_of FOREIGN KEY (reversal_of) REFERENCES account_transaction (id),
    CONSTRAINT ck_account_transaction_type CHECK (type IN ('DEPOSIT', 'WITHDRAWAL', 'REVERSAL')),
    CONSTRAINT ck_account_transaction_status CHECK (status IN ('POSTED', 'REVERSED')),
    CONSTRAINT ck_account_transaction_amount_sign CHECK (
        (type <> 'DEPOSIT' OR amount > 0)
        AND (type <> 'WITHDRAWAL' OR amount < 0)
        AND (type <> 'REVERSAL' OR amount <> 0)
    ),
    CONSTRAINT ck_account_transaction_balance_after CHECK (balance_after >= 0),
    CONSTRAINT ck_account_transaction_reversal_link CHECK ((type = 'REVERSAL') = (reversal_of IS NOT NULL))
);

CREATE INDEX ix_account_transaction_account_id_occurred_at ON account_transaction (account_id, occurred_at);
