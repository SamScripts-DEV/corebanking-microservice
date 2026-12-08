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
