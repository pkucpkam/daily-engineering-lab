CREATE TABLE IF NOT EXISTS product (
    id      bigint PRIMARY KEY,
    name    text   NOT NULL,
    price   bigint NOT NULL,
    version bigint NOT NULL DEFAULT 1,
    views   bigint NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS review (
    product_id bigint   NOT NULL,
    stars      smallint NOT NULL
);
CREATE INDEX IF NOT EXISTS review_product_idx ON review (product_id);
