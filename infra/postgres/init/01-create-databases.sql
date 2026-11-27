-- Solo para desarrollo local. En Azure las claves vendrán de Key Vault.
CREATE USER auth_user         WITH PASSWORD 'auth_dev';
CREATE USER customer_user     WITH PASSWORD 'customer_dev';
CREATE USER account_user      WITH PASSWORD 'account_dev';
CREATE USER transaction_user  WITH PASSWORD 'transaction_dev';
CREATE USER interbank_user    WITH PASSWORD 'interbank_dev';
CREATE USER notification_user WITH PASSWORD 'notification_dev';

CREATE DATABASE auth_db         OWNER auth_user;
CREATE DATABASE customer_db     OWNER customer_user;
CREATE DATABASE account_db      OWNER account_user;
CREATE DATABASE transaction_db  OWNER transaction_user;
CREATE DATABASE interbank_db    OWNER interbank_user;
CREATE DATABASE notification_db OWNER notification_user;

-- Nadie más puede conectarse a una base ajena
REVOKE CONNECT ON DATABASE auth_db         FROM PUBLIC;
REVOKE CONNECT ON DATABASE customer_db     FROM PUBLIC;
REVOKE CONNECT ON DATABASE account_db      FROM PUBLIC;
REVOKE CONNECT ON DATABASE transaction_db  FROM PUBLIC;
REVOKE CONNECT ON DATABASE interbank_db    FROM PUBLIC;
REVOKE CONNECT ON DATABASE notification_db FROM PUBLIC;