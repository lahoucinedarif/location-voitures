#!/bin/bash
# Lance Eureka puis la Gateway (Linux/macOS). Arrêt : Ctrl+C.
cd "$(dirname "$0")/.." || exit 1
mvn -q install -DskipTests
mvn -q -pl discovery-server spring-boot:run &
sleep 20
mvn -q -pl api-gateway spring-boot:run
