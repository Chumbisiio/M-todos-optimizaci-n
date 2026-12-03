#!/usr/bin/env bash
# Compila y abre la aplicación gráfica.
set -e
cd "$(dirname "$0")"
./compilar.sh
java -cp out SimplexRevisadoApp
