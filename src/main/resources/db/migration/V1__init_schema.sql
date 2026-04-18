CREATE TABLE users (
    id BIGINT NOT NULL AUTO_INCREMENT,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    name VARCHAR(100) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email)
);

CREATE TABLE stocks (
    id BIGINT NOT NULL AUTO_INCREMENT,
    stock_code VARCHAR(20) NOT NULL,
    stock_name VARCHAR(100) NOT NULL,
    last_traded_price DECIMAL(19, 4) NOT NULL,
    trading_status VARCHAR(20) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_stocks_stock_code UNIQUE (stock_code),
    CONSTRAINT ck_stocks_last_traded_price CHECK (last_traded_price >= 0)
);

CREATE TABLE portfolios (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    available_cash DECIMAL(19, 4) NOT NULL,
    reserved_cash DECIMAL(19, 4) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_portfolios_user_id UNIQUE (user_id),
    CONSTRAINT fk_portfolios_user_id FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_portfolios_available_cash CHECK (available_cash >= 0),
    CONSTRAINT ck_portfolios_reserved_cash CHECK (reserved_cash >= 0)
);

CREATE TABLE portfolio_stocks (
    id BIGINT NOT NULL AUTO_INCREMENT,
    portfolio_id BIGINT NOT NULL,
    stock_id BIGINT NOT NULL,
    quantity BIGINT NOT NULL,
    reserved_quantity BIGINT NOT NULL,
    average_buy_price DECIMAL(19, 4) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_portfolio_stock UNIQUE (portfolio_id, stock_id),
    CONSTRAINT fk_portfolio_stocks_portfolio_id FOREIGN KEY (portfolio_id) REFERENCES portfolios (id),
    CONSTRAINT fk_portfolio_stocks_stock_id FOREIGN KEY (stock_id) REFERENCES stocks (id),
    CONSTRAINT ck_portfolio_stocks_quantity CHECK (quantity >= 0),
    CONSTRAINT ck_portfolio_stocks_reserved_quantity CHECK (reserved_quantity >= 0),
    CONSTRAINT ck_portfolio_stocks_reserved_lte_quantity CHECK (reserved_quantity <= quantity),
    CONSTRAINT ck_portfolio_stocks_average_buy_price CHECK (average_buy_price >= 0)
);

CREATE TABLE orders (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    portfolio_id BIGINT NOT NULL,
    stock_id BIGINT NOT NULL,
    side VARCHAR(10) NOT NULL,
    order_type VARCHAR(10) NOT NULL,
    limit_price DECIMAL(19, 4),
    quantity BIGINT NOT NULL,
    filled_quantity BIGINT NOT NULL,
    remaining_quantity BIGINT NOT NULL,
    avg_filled_price DECIMAL(19, 4) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    cancelled_at TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_orders_user_id FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_orders_portfolio_id FOREIGN KEY (portfolio_id) REFERENCES portfolios (id),
    CONSTRAINT fk_orders_stock_id FOREIGN KEY (stock_id) REFERENCES stocks (id),
    CONSTRAINT ck_orders_limit_price CHECK (limit_price IS NULL OR limit_price > 0),
    CONSTRAINT ck_orders_quantity CHECK (quantity > 0),
    CONSTRAINT ck_orders_filled_quantity CHECK (filled_quantity >= 0),
    CONSTRAINT ck_orders_remaining_quantity CHECK (remaining_quantity >= 0),
    CONSTRAINT ck_orders_quantity_sum CHECK (filled_quantity + remaining_quantity = quantity),
    CONSTRAINT ck_orders_avg_filled_price CHECK (avg_filled_price >= 0)
);

CREATE INDEX idx_orders_user_created_at ON orders (user_id, created_at);
CREATE INDEX idx_orders_stock_status_created_at ON orders (stock_id, status, created_at);

CREATE TABLE trades (
    id BIGINT NOT NULL AUTO_INCREMENT,
    buy_order_id BIGINT NOT NULL,
    sell_order_id BIGINT NOT NULL,
    stock_id BIGINT NOT NULL,
    trade_price DECIMAL(19, 4) NOT NULL,
    trade_quantity BIGINT NOT NULL,
    executed_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_trades_buy_order_id FOREIGN KEY (buy_order_id) REFERENCES orders (id),
    CONSTRAINT fk_trades_sell_order_id FOREIGN KEY (sell_order_id) REFERENCES orders (id),
    CONSTRAINT fk_trades_stock_id FOREIGN KEY (stock_id) REFERENCES stocks (id),
    CONSTRAINT ck_trades_trade_price CHECK (trade_price > 0),
    CONSTRAINT ck_trades_trade_quantity CHECK (trade_quantity > 0)
);

CREATE INDEX idx_trades_stock_executed_at ON trades (stock_id, executed_at);
