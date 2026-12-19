CREATE TABLE dbo.email_notifications (
    id BIGINT IDENTITY(1,1) NOT NULL,
    status_history_id BIGINT NOT NULL,
    notification_type VARCHAR(24) COLLATE Latin1_General_100_BIN2 NOT NULL,
    recipient_email NVARCHAR(254) NOT NULL,
    subject NVARCHAR(255) NOT NULL,
    message_body NVARCHAR(MAX) NOT NULL,
    pdf_attachment_required BIT NOT NULL CONSTRAINT DF_email_notifications_pdf_attachment_required DEFAULT (0),
    delivery_status VARCHAR(16) COLLATE Latin1_General_100_BIN2 NOT NULL CONSTRAINT DF_email_notifications_delivery_status DEFAULT ('PENDING'),
    attempt_count INT NOT NULL CONSTRAINT DF_email_notifications_attempt_count DEFAULT (0),
    next_attempt_at DATETIME2(3) NOT NULL CONSTRAINT DF_email_notifications_next_attempt_at DEFAULT SYSUTCDATETIME(),
    claim_token UNIQUEIDENTIFIER NULL,
    lease_expires_at DATETIME2(3) NULL,
    sent_at DATETIME2(3) NULL,
    last_error NVARCHAR(1000) NULL,
    created_at DATETIME2(3) NOT NULL CONSTRAINT DF_email_notifications_created_at DEFAULT SYSUTCDATETIME(),
    updated_at DATETIME2(3) NOT NULL CONSTRAINT DF_email_notifications_updated_at DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_email_notifications PRIMARY KEY (id),
    CONSTRAINT FK_email_notifications_status_history FOREIGN KEY (status_history_id) REFERENCES dbo.order_status_history (id),
    CONSTRAINT UQ_email_notifications_status_history_type UNIQUE (status_history_id, notification_type),
    CONSTRAINT CK_email_notifications_type CHECK (notification_type IN ('ORDER_CONFIRMATION', 'ORDER_STATUS_CHANGED')),
    CONSTRAINT CK_email_notifications_pdf_attachment CHECK (notification_type <> 'ORDER_CONFIRMATION' OR pdf_attachment_required = 1),
    CONSTRAINT CK_email_notifications_delivery_status CHECK (delivery_status IN ('PENDING', 'SENDING', 'RETRY', 'SENT', 'FAILED')),
    CONSTRAINT CK_email_notifications_attempt_count CHECK (attempt_count >= 0),
    CONSTRAINT CK_email_notifications_recipient CHECK (LEN(LTRIM(RTRIM(recipient_email))) > 0),
    CONSTRAINT CK_email_notifications_subject CHECK (LEN(LTRIM(RTRIM(subject))) > 0),
    CONSTRAINT CK_email_notifications_claim CHECK (
        (delivery_status = 'SENDING' AND claim_token IS NOT NULL AND lease_expires_at IS NOT NULL)
        OR (delivery_status <> 'SENDING' AND claim_token IS NULL AND lease_expires_at IS NULL)
    ),
    CONSTRAINT CK_email_notifications_sent CHECK (
        (delivery_status = 'SENT' AND sent_at IS NOT NULL)
        OR (delivery_status <> 'SENT' AND sent_at IS NULL)
    )
);

CREATE INDEX IX_email_notifications_pending ON dbo.email_notifications (delivery_status, next_attempt_at, id);
CREATE INDEX IX_email_notifications_lease ON dbo.email_notifications (delivery_status, lease_expires_at, id);
