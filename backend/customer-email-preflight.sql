-- Read-only. Reports duplicate groups by customer identifiers without printing email addresses.
SET NOCOUNT ON;

IF DB_NAME() <> N'OrderAppDB'
    THROW 51007, 'Run this read-only preflight against OrderAppDB.', 1;

SELECT DB_NAME() AS database_name,
       CONVERT(sysname, DATABASEPROPERTYEX(DB_NAME(), 'Collation')) AS database_collation,
       c.collation_name AS email_collation,
       TYPE_NAME(c.user_type_id) AS email_type,
       c.max_length / 2 AS email_max_characters,
       c.is_nullable AS email_is_nullable
FROM sys.columns AS c
WHERE c.object_id = OBJECT_ID(N'dbo.customers') AND c.name = N'email';

DECLARE @whitespace nvarchar(40) = CONCAT(N' ',
    NCHAR(9), NCHAR(10), NCHAR(11), NCHAR(12), NCHAR(13), NCHAR(28), NCHAR(29), NCHAR(30),
    NCHAR(31), NCHAR(133), NCHAR(160), NCHAR(5760), NCHAR(8192), NCHAR(8193), NCHAR(8194), NCHAR(8195),
    NCHAR(8196), NCHAR(8197), NCHAR(8198), NCHAR(8199), NCHAR(8200), NCHAR(8201), NCHAR(8202), NCHAR(8232),
    NCHAR(8233), NCHAR(8239), NCHAR(8287), NCHAR(12288));

WITH customer_emails AS (
    SELECT id, customer_number, archived_at,
           TRIM(@whitespace FROM email COLLATE Latin1_General_100_BIN2)
               COLLATE Latin1_General_100_CI_AS_KS_WS_SC AS email_key
    FROM dbo.customers
    WHERE email IS NOT NULL
), duplicates AS (
    SELECT id, customer_number, archived_at,
           COUNT(*) OVER (PARTITION BY email_key) AS group_size,
           MIN(id) OVER (PARTITION BY email_key) AS group_id
    FROM customer_emails
)
SELECT group_id, id AS customer_id, customer_number, archived_at, group_size
FROM duplicates
WHERE group_size > 1
ORDER BY group_id, id;

SELECT COUNT(*) AS customers_checked, COUNT(email) AS emails_checked FROM dbo.customers;
