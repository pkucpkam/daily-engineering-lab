-- DB-12 · schema cho thực hành tay
DROP TABLE IF EXISTS orders; DROP TABLE IF EXISTS customers; DROP TABLE IF EXISTS jobs;
CREATE TABLE customers (id INT PRIMARY KEY, name TEXT NOT NULL, tier TEXT NOT NULL DEFAULT 'STD');
CREATE TABLE orders (
    id          INT PRIMARY KEY,
    customer_id INT NOT NULL REFERENCES customers(id),
    status      TEXT NOT NULL,
    amount      INT NOT NULL
);
INSERT INTO customers VALUES (1,'An'),(2,'Binh'),(3,'Chi');
INSERT INTO orders VALUES (10,1,'NEW',100),(11,1,'NEW',200),(12,3,'NEW',300);

CREATE TABLE jobs (
    id        BIGINT PRIMARY KEY,
    status    TEXT NOT NULL,
    processed INT  NOT NULL DEFAULT 0,
    worker    TEXT
);
CREATE INDEX jobs_pending_idx ON jobs (id) WHERE status = 'PENDING';
INSERT INTO jobs (id, status) SELECT g, 'PENDING' FROM generate_series(1, 1000) g;
ANALYZE;
