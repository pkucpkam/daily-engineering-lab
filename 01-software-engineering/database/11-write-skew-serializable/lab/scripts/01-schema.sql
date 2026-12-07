-- DB-11 · schema cho thực hành tay bằng psql (2 cửa sổ)
DROP TABLE IF EXISTS on_call;
CREATE TABLE on_call (
    id       SERIAL PRIMARY KEY,
    shift_id INT     NOT NULL,
    doctor   TEXT    NOT NULL,
    on_duty  BOOLEAN NOT NULL
);
INSERT INTO on_call (shift_id, doctor, on_duty)
SELECT s, d, true
FROM generate_series(1, 2000) s, unnest(ARRAY['alice', 'bob']) d
ORDER BY s, d;
ANALYZE on_call;
