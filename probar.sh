#!/usr/bin/env bash
# Compila y ejecuta todas las pruebas automatizadas.
set -e
cd "$(dirname "$0")"
./compilar.sh
java -Djava.awt.headless=true -cp out SimplexRevisadoAnalysisTest
java -Djava.awt.headless=true -cp out SimplexCasosEvaluacionTest
