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
