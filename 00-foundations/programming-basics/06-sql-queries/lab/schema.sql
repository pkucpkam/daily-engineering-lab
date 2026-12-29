CREATE TABLE customer (id int PRIMARY KEY, name text NOT NULL, city text);
CREATE TABLE product (id int PRIMARY KEY, name text NOT NULL, price bigint NOT NULL);
CREATE TABLE orders (id int PRIMARY KEY, customer_id int NOT NULL REFERENCES customer(id), ordered_on date NOT NULL, status text NOT NULL);
CREATE TABLE order_line (order_id int NOT NULL REFERENCES orders(id), product_id int NOT NULL REFERENCES product(id),
                         quantity int NOT NULL, PRIMARY KEY (order_id, product_id));

INSERT INTO customer VALUES (1, 'An', 'Hà Nội'), (2, 'Bình', 'Đà Nẵng'), (3, 'Chi', 'Hà Nội'), (4, 'Dũng', NULL);
INSERT INTO product VALUES (1, 'Bút', 5000), (2, 'Vở', 12000), (3, 'Balo', 350000);
INSERT INTO orders VALUES (10, 1, '2027-01-05', 'PAID'), (11, 1, '2027-02-10', 'PAID'),
                          (12, 2, '2027-02-11', 'CANCELLED'), (13, 3, '2027-02-20', 'PAID');
INSERT INTO order_line VALUES (10, 1, 10), (10, 2, 5), (11, 3, 1), (12, 3, 2), (13, 2, 2), (13, 1, 4);
