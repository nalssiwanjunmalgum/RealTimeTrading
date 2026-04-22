CREATE INDEX idx_orders_match_sell_candidates
    ON orders (stock_id, side, limit_price ASC, created_at ASC, id ASC, status);

CREATE INDEX idx_orders_match_buy_candidates
    ON orders (stock_id, side, reservation_price DESC, created_at ASC, id ASC, status);
