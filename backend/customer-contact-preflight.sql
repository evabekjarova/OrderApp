-- Read-only. Returns identifiers and missing-field flags without printing contact details.
SET NOCOUNT ON;

IF DB_NAME() <> N'OrderAppDB'
    THROW 51006, 'Run this read-only preflight against OrderAppDB.', 1;

DECLARE @whitespace nvarchar(40) = CONCAT(N' ',
    NCHAR(9), NCHAR(10), NCHAR(11), NCHAR(12), NCHAR(13), NCHAR(28), NCHAR(29), NCHAR(30),
    NCHAR(31), NCHAR(133), NCHAR(160), NCHAR(5760), NCHAR(8192), NCHAR(8193), NCHAR(8194), NCHAR(8195),
    NCHAR(8196), NCHAR(8197), NCHAR(8198), NCHAR(8199), NCHAR(8200), NCHAR(8201), NCHAR(8202), NCHAR(8232),
    NCHAR(8233), NCHAR(8239), NCHAR(8287), NCHAR(12288));

SELECT customer_number, archived_at,
       CASE WHEN COALESCE(LEN(TRIM(@whitespace FROM name COLLATE Latin1_General_100_BIN2)), 0) = 0 THEN 1 ELSE 0 END AS missing_name,
       CASE WHEN COALESCE(LEN(TRIM(@whitespace FROM email COLLATE Latin1_General_100_BIN2)), 0) = 0 THEN 1 ELSE 0 END AS missing_email,
       CASE WHEN COALESCE(LEN(TRIM(@whitespace FROM phone COLLATE Latin1_General_100_BIN2)), 0) = 0 THEN 1 ELSE 0 END AS missing_phone,
       CASE WHEN COALESCE(LEN(TRIM(@whitespace FROM billing_address COLLATE Latin1_General_100_BIN2)), 0) = 0 THEN 1 ELSE 0 END AS missing_billing_address
FROM dbo.customers
WHERE COALESCE(LEN(TRIM(@whitespace FROM name COLLATE Latin1_General_100_BIN2)), 0) = 0
   OR COALESCE(LEN(TRIM(@whitespace FROM email COLLATE Latin1_General_100_BIN2)), 0) = 0
   OR COALESCE(LEN(TRIM(@whitespace FROM phone COLLATE Latin1_General_100_BIN2)), 0) = 0
   OR COALESCE(LEN(TRIM(@whitespace FROM billing_address COLLATE Latin1_General_100_BIN2)), 0) = 0
ORDER BY customer_number;
