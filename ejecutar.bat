@echo off
rem Compila y abre la aplicación gráfica (requiere JDK 11 o superior en el PATH).
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out
dir /s /b src\*.java > fuentes.txt
javac -encoding UTF-8 --release 11 -d out @fuentes.txt
if errorlevel 1 goto :compile_error
del fuentes.txt
java -cp out SimplexRevisadoApp
exit /b %errorlevel%

:compile_error
del fuentes.txt
echo Error: no se pudo compilar el proyecto.
exit /b 1
