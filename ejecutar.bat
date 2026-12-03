@echo off
rem Compila y abre la aplicación gráfica (requiere JDK 11 o superior en el PATH).
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out
dir /s /b src\*.java > fuentes.txt
javac -encoding UTF-8 --release 11 -d out @fuentes.txt
del fuentes.txt
java -cp out SimplexRevisadoApp
