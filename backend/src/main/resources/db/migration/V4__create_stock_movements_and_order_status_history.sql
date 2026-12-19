CREATE TABLE dbo.stock_movements (
    id BIGINT IDENTITY(1,1) NOT NULL,
    product_id BIGINT NOT NULL,
    order_id BIGINT NULL,
    movement_type VARCHAR(24) COLLATE Latin1_General_100_BIN2 NOT NULL,
    quantity_delta BIGINT NOT NULL,
    balance_before BIGINT NOT NULL,
    balance_after BIGINT NOT NULL,
    reason NVARCHAR(500) NULL,
    occurred_at DATETIME2(3) NOT NULL CONSTRAINT DF_stock_movements_occurred_at DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_stock_movements PRIMARY KEY (id),
    CONSTRAINT FK_stock_movements_product FOREIGN KEY (product_id) REFERENCES dbo.products (id),
    CONSTRAINT FK_stock_movements_order FOREIGN KEY (order_id) REFERENCES dbo.orders (id),
    CONSTRAINT FK_stock_movements_order_item FOREIGN KEY (order_id, product_id) REFERENCES dbo.order_items (order_id, product_id),
    CONSTRAINT CK_stock_movements_balance CHECK (
        balance_before >= 0 AND balance_after >= 0
        AND CAST(balance_after AS DECIMAL(20,0)) - CAST(balance_before AS DECIMAL(20,0)) = quantity_delta
    ),
    CONSTRAINT CK_stock_movements_type CHECK (
        (movement_type = 'INITIAL_STOCK' AND order_id IS NULL AND balance_before = 0 AND quantity_delta > 0)
        OR (movement_type = 'RESTOCK' AND order_id IS NULL AND quantity_delta > 0)
        OR (movement_type = 'ORDER_DEDUCTION' AND order_id IS NOT NULL AND quantity_delta < 0)
        OR (movement_type = 'ORDER_RESTORE' AND order_id IS NOT NULL AND quantity_delta > 0)
        OR (movement_type = 'ADJUSTMENT' AND order_id IS NULL AND quantity_delta <> 0
            AND reason IS NOT NULL AND LEN(LTRIM(RTRIM(reason))) > 0)
    )
);

CREATE INDEX IX_stock_movements_product_time ON dbo.stock_movements (product_id, occurred_at DESC, id DESC);
CREATE UNIQUE INDEX UX_stock_movements_order_product_type ON dbo.stock_movements (order_id, product_id, movement_type)
    WHERE order_id IS NOT NULL;
CREATE UNIQUE INDEX UX_stock_movements_initial_stock ON dbo.stock_movements (product_id)
    WHERE movement_type = 'INITIAL_STOCK';

CREATE TABLE dbo.order_status_history (
    id BIGINT IDENTITY(1,1) NOT NULL,
    order_id BIGINT NOT NULL,
    from_status VARCHAR(16) COLLATE Latin1_General_100_BIN2 NULL,
    to_status VARCHAR(16) COLLATE Latin1_General_100_BIN2 NOT NULL,
    reason NVARCHAR(500) NULL,
    changed_at DATETIME2(3) NOT NULL CONSTRAINT DF_order_status_history_changed_at DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_order_status_history PRIMARY KEY (id),
    CONSTRAINT FK_order_status_history_order FOREIGN KEY (order_id) REFERENCES dbo.orders (id),
    CONSTRAINT CK_order_status_history_transition CHECK (
        (from_status IS NULL AND to_status = 'DRAFT')
        OR (from_status IS NOT NULL AND (
            (from_status = 'DRAFT' AND to_status IN ('CONFIRMED', 'CANCELLED'))
            OR (from_status = 'CONFIRMED' AND to_status IN ('PROCESSING', 'CANCELLED'))
            OR (from_status = 'PROCESSING' AND to_status IN ('SHIPPED', 'CANCELLED'))
            OR (from_status = 'SHIPPED' AND to_status = 'DELIVERED')
        ))
    )
);

CREATE INDEX IX_order_status_history_order_time ON dbo.order_status_history (order_id, changed_at DESC, id DESC);
CREATE UNIQUE INDEX UX_order_status_history_initial_status ON dbo.order_status_history (order_id)
    WHERE from_status IS NULL;
