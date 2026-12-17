-- À exécuter une seule fois, avec un compte administrateur PostgreSQL :
--   psql -U postgres -f database/init.sql
-- Une base et un compte par service. Remplacer les mots de passe avant usage.
CREATE ROLE auth_user        LOGIN PASSWORD 'pass';
CREATE ROLE client_user      LOGIN PASSWORD 'pass';
CREATE ROLE vehicle_user     LOGIN PASSWORD 'pass';
CREATE ROLE reservation_user LOGIN PASSWORD 'pass';
CREATE ROLE rental_user      LOGIN PASSWORD 'pass';
CREATE ROLE payment_user     LOGIN PASSWORD 'pass';

CREATE DATABASE auth_db        OWNER auth_user;
CREATE DATABASE client_db      OWNER client_user;
CREATE DATABASE vehicle_db     OWNER vehicle_user;
CREATE DATABASE reservation_db OWNER reservation_user;
CREATE DATABASE rental_db      OWNER rental_user;
CREATE DATABASE payment_db     OWNER payment_user;
