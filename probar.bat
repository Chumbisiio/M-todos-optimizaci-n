@echo off
rem Compila y ejecuta las pruebas automatizadas (requiere JDK 11 o superior en el PATH).
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out
dir /s /b src\*.java test\*.java > fuentes.txt
javac -encoding UTF-8 --release 11 -d out @fuentes.txt
del fuentes.txt
java -Djava.awt.headless=true -cp out SimplexRevisadoAnalysisTest
java -Djava.awt.headless=true -cp out SimplexCasosEvaluacionTest
