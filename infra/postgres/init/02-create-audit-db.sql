-- Base de datos de auditoría. En un volumen NUEVO se crea sola; en uno ya existente la crea scripts\iniciar-sistema.ps1.
CREATE USER audit_user WITH PASSWORD 'audit_dev';
CREATE DATABASE audit_db OWNER audit_user;
REVOKE CONNECT ON DATABASE audit_db FROM PUBLIC;
