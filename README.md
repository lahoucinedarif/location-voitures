# Gestion de location de voitures

Lot 1 : socle (POM parent, `common`, `discovery-server`, `api-gateway`) et script de création des bases.

## Prérequis
JDK 21, Maven 3.9, PostgreSQL.

## Compiler et tester
    mvn verify

## Créer les bases (une fois)
    psql -U postgres -f database/init.sql

## Lancer
    scripts/start-infra.sh        (Windows : scripts\start-infra.bat)

## Vérifier
- Eureka : http://localhost:8761 (la Gateway doit apparaître)
- `GET http://localhost:8080/api/clients` sans jeton : 401
