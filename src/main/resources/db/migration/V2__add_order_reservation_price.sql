ALTER TABLE orders ADD COLUMN reservation_price DECIMAL(19, 4);

ALTER TABLE orders ADD CONSTRAINT ck_orders_reservation_price CHECK (reservation_price IS NULL OR reservation_price > 0);
