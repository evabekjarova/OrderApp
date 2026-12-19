CREATE TABLE dbo.orders (
    id BIGINT IDENTITY(1,1) NOT NULL,
    business_sequence BIGINT NOT NULL CONSTRAINT DF_orders_business_sequence DEFAULT (NEXT VALUE FOR dbo.order_number_seq),
    order_number AS CONVERT(VARCHAR(23), 'ORD-' + CASE
        WHEN business_sequence < 1000000 THEN RIGHT('000000' + CONVERT(VARCHAR(19), business_sequence), 6)
        ELSE CONVERT(VARCHAR(19), business_sequence)
    END) PERSISTED NOT NULL,
    order_date DATE NOT NULL,
    customer_id BIGINT NOT NULL,
    customer_name NVARCHAR(200) NOT NULL,
    customer_email NVARCHAR(254) NULL,
    customer_billing_address NVARCHAR(500) NULL,
    note NVARCHAR(2000) NULL,
    currency_code CHAR(3) COLLATE Latin1_General_100_BIN2 NOT NULL CONSTRAINT DF_orders_currency_code DEFAULT ('EUR'),
    status VARCHAR(16) COLLATE Latin1_General_100_BIN2 NOT NULL CONSTRAINT DF_orders_status DEFAULT ('DRAFT'),
    confirmed_at DATETIME2(3) NULL,
    deleted_at DATETIME2(3) NULL,
    created_at DATETIME2(3) NOT NULL CONSTRAINT DF_orders_created_at DEFAULT SYSUTCDATETIME(),
    updated_at DATETIME2(3) NOT NULL CONSTRAINT DF_orders_updated_at DEFAULT SYSUTCDATETIME(),
    version BIGINT NOT NULL CONSTRAINT DF_orders_version DEFAULT (0),
    CONSTRAINT PK_orders PRIMARY KEY (id),
    CONSTRAINT UQ_orders_order_number UNIQUE (order_number),
    CONSTRAINT FK_orders_customer FOREIGN KEY (customer_id) REFERENCES dbo.customers (id),
    CONSTRAINT CK_orders_business_sequence CHECK (business_sequence > 0),
    CONSTRAINT CK_orders_customer_name CHECK (LEN(LTRIM(RTRIM(customer_name))) > 0),
    CONSTRAINT CK_orders_currency_code CHECK (currency_code = 'EUR'),
    CONSTRAINT CK_orders_status CHECK (status IN ('DRAFT', 'CONFIRMED', 'PROCESSING', 'SHIPPED', 'DELIVERED', 'CANCELLED')),
    CONSTRAINT CK_orders_confirmed_at CHECK (
        (status = 'DRAFT' AND confirmed_at IS NULL)
        OR (status IN ('CONFIRMED', 'PROCESSING', 'SHIPPED', 'DELIVERED') AND confirmed_at IS NOT NULL)
        OR status = 'CANCELLED'
    ),
    CONSTRAINT CK_orders_deleted_at CHECK (deleted_at IS NULL OR status = 'DRAFT')
);

CREATE INDEX IX_orders_active_date ON dbo.orders (order_date DESC, id DESC)
    INCLUDE (order_number, customer_name, status, deleted_at) WHERE deleted_at IS NULL;
CREATE INDEX IX_orders_active_status_date ON dbo.orders (status, order_date DESC, id DESC)
    INCLUDE (deleted_at) WHERE deleted_at IS NULL;
CREATE INDEX IX_orders_customer_date ON dbo.orders (customer_id, order_date DESC, id DESC);

CREATE TABLE dbo.order_items (
    id BIGINT IDENTITY(1,1) NOT NULL,
    order_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    product_name NVARCHAR(200) NOT NULL,
    quantity INT NOT NULL,
    unit_price DECIMAL(12,2) NOT NULL,
    created_at DATETIME2(3) NOT NULL CONSTRAINT DF_order_items_created_at DEFAULT SYSUTCDATETIME(),
    updated_at DATETIME2(3) NOT NULL CONSTRAINT DF_order_items_updated_at DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_order_items PRIMARY KEY (id),
    CONSTRAINT FK_order_items_order FOREIGN KEY (order_id) REFERENCES dbo.orders (id),
    CONSTRAINT FK_order_items_product FOREIGN KEY (product_id) REFERENCES dbo.products (id),
    CONSTRAINT UQ_order_items_order_product UNIQUE (order_id, product_id),
    CONSTRAINT CK_order_items_product_name CHECK (LEN(LTRIM(RTRIM(product_name))) > 0),
    CONSTRAINT CK_order_items_quantity CHECK (quantity > 0),
    CONSTRAINT CK_order_items_unit_price CHECK (unit_price >= 0)
);

CREATE INDEX IX_order_items_product ON dbo.order_items (product_id, order_id);
