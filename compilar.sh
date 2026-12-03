#!/usr/bin/env bash
# Compila el proyecto en la carpeta out/ (requiere JDK 11 o superior).
set -e
cd "$(dirname "$0")"
rm -rf out && mkdir -p out
javac -encoding UTF-8 --release 11 -d out src/*.java test/*.java
echo "Compilación terminada: out/"
