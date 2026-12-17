@echo off
rem Lance Eureka puis la Gateway (Windows). Fermer les fenetres pour arreter.
cd /d "%~dp0.."
call mvn -q install -DskipTests
start "discovery-server" cmd /k mvn -q -pl discovery-server spring-boot:run
timeout /t 20
start "api-gateway" cmd /k mvn -q -pl api-gateway spring-boot:run
