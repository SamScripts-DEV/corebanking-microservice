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
