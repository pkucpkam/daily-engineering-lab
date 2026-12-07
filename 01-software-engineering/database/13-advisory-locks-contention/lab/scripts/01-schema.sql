-- DB-13 · schema cho thực hành tay
DROP TABLE IF EXISTS accounts;
CREATE TABLE accounts (id INT PRIMARY KEY, balance INT NOT NULL);
INSERT INTO accounts SELECT g, 100 FROM generate_series(1, 1000) g;
ANALYZE accounts;
