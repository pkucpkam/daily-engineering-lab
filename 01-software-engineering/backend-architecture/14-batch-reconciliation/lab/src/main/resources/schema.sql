CREATE TABLE IF NOT EXISTS contract(
    id       BIGINT PRIMARY KEY,
    balance  BIGINT NOT NULL,
    status   VARCHAR(10) NOT NULL
);
CREATE TABLE IF NOT EXISTS fee(
    contract_id   BIGINT NOT NULL,
    business_date DATE NOT NULL,
    amount        BIGINT NOT NULL
);
CREATE TABLE IF NOT EXISTS job_checkpoint(
    job_name VARCHAR(50) PRIMARY KEY,
    last_id  BIGINT NOT NULL
);
