-- À exécuter une seule fois, avec un compte administrateur PostgreSQL :
--   psql -U postgres -f database/init.sql
-- Une base et un compte par service. psql demande chaque mot de passe.
\set ON_ERROR_STOP on
CREATE ROLE auth_user LOGIN;
\password auth_user
CREATE ROLE client_user LOGIN;
\password client_user
CREATE ROLE vehicle_user LOGIN;
\password vehicle_user
CREATE ROLE reservation_user LOGIN;
\password reservation_user
CREATE ROLE rental_user LOGIN;
\password rental_user
CREATE ROLE payment_user LOGIN;
\password payment_user

CREATE DATABASE auth_db        OWNER auth_user;
CREATE DATABASE client_db      OWNER client_user;
CREATE DATABASE vehicle_db     OWNER vehicle_user;
CREATE DATABASE reservation_db OWNER reservation_user;
CREATE DATABASE rental_db      OWNER rental_user;
CREATE DATABASE payment_db     OWNER payment_user;
