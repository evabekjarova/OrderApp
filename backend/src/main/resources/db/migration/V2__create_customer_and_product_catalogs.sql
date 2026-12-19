CREATE TABLE dbo.customers (
    id BIGINT IDENTITY(1,1) NOT NULL,
    business_sequence BIGINT NOT NULL CONSTRAINT DF_customers_business_sequence DEFAULT (NEXT VALUE FOR dbo.customer_number_seq),
    customer_number AS CONVERT(VARCHAR(23), 'CUS-' + CASE
        WHEN business_sequence < 1000000 THEN RIGHT('000000' + CONVERT(VARCHAR(19), business_sequence), 6)
        ELSE CONVERT(VARCHAR(19), business_sequence)
    END) PERSISTED NOT NULL,
    name NVARCHAR(200) NOT NULL,
    email NVARCHAR(254) NULL,
    phone NVARCHAR(40) NULL,
    billing_address NVARCHAR(500) NULL,
    archived_at DATETIME2(3) NULL,
    created_at DATETIME2(3) NOT NULL CONSTRAINT DF_customers_created_at DEFAULT SYSUTCDATETIME(),
    updated_at DATETIME2(3) NOT NULL CONSTRAINT DF_customers_updated_at DEFAULT SYSUTCDATETIME(),
    version BIGINT NOT NULL CONSTRAINT DF_customers_version DEFAULT (0),
    CONSTRAINT PK_customers PRIMARY KEY (id),
    CONSTRAINT UQ_customers_customer_number UNIQUE (customer_number),
    CONSTRAINT CK_customers_business_sequence CHECK (business_sequence > 0),
    CONSTRAINT CK_customers_name CHECK (LEN(LTRIM(RTRIM(name))) > 0)
);

CREATE INDEX IX_customers_active_name ON dbo.customers (name, id)
    INCLUDE (customer_number, archived_at) WHERE archived_at IS NULL;

CREATE TABLE dbo.products (
    id BIGINT IDENTITY(1,1) NOT NULL,
    business_sequence BIGINT NOT NULL CONSTRAINT DF_products_business_sequence DEFAULT (NEXT VALUE FOR dbo.product_number_seq),
    product_number AS CONVERT(VARCHAR(23), 'PRD-' + CASE
        WHEN business_sequence < 1000000 THEN RIGHT('000000' + CONVERT(VARCHAR(19), business_sequence), 6)
        ELSE CONVERT(VARCHAR(19), business_sequence)
    END) PERSISTED NOT NULL,
    name NVARCHAR(200) NOT NULL,
    unit_price DECIMAL(12,2) NOT NULL,
    stock_quantity BIGINT NOT NULL CONSTRAINT DF_products_stock_quantity DEFAULT (0),
    low_stock_threshold BIGINT NOT NULL CONSTRAINT DF_products_low_stock_threshold DEFAULT (0),
    archived_at DATETIME2(3) NULL,
    created_at DATETIME2(3) NOT NULL CONSTRAINT DF_products_created_at DEFAULT SYSUTCDATETIME(),
    updated_at DATETIME2(3) NOT NULL CONSTRAINT DF_products_updated_at DEFAULT SYSUTCDATETIME(),
    version BIGINT NOT NULL CONSTRAINT DF_products_version DEFAULT (0),
    CONSTRAINT PK_products PRIMARY KEY (id),
    CONSTRAINT UQ_products_product_number UNIQUE (product_number),
    CONSTRAINT CK_products_business_sequence CHECK (business_sequence > 0),
    CONSTRAINT CK_products_name CHECK (LEN(LTRIM(RTRIM(name))) > 0),
    CONSTRAINT CK_products_unit_price CHECK (unit_price >= 0),
    CONSTRAINT CK_products_stock CHECK (stock_quantity >= 0 AND low_stock_threshold >= 0)
);

CREATE INDEX IX_products_active_name ON dbo.products (name, id)
    INCLUDE (product_number, unit_price, archived_at) WHERE archived_at IS NULL;
