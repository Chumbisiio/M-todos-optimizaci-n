# Simplex Revisado — Aplicación de Programación Lineal

Proyecto de Optimización (Universidad de Antioquia). Aplicación de escritorio en **Java Swing** que resuelve
problemas de programación lineal con un **simplex revisado de dos fases implementado por el equipo**
(no usa librerías de optimización) y muestra el proceso completo, no solo la respuesta.

**Integrantes:** Juan Esteban Agudelo, Jerónimo Betancur, Juan Manuel Ocpampo y _(completar el nombre del cuarto integrante)_.

## Qué hace

| Requisito de la guía | Dónde está |
|---|---|
| Entrada Max/Min, n variables, m restricciones (≤, ≥, =), lados derechos de cualquier signo; validación | `SimplexRevisadoApp` |
| Método propio (simplex revisado, dos fases) | `SimplexRevisadoSolver` |
| **Dos modos:** solución directa o **paso a paso** (forma estándar; en cada iteración: B⁻¹, básicas, costos reducidos, variable que entra, razón mínima, variable que sale, pivote y tablero equivalente, con la justificación de cada decisión) | `StepByStepSolver`, `StepByStepPanel` |
| Fracciones exactas en todo el paso a paso (`2/5`, no `0.4000001`) | `Fraction`, `StepByStepSolver` |
| Solución óptima: variables, Z, holgura/exceso por restricción | pestaña **Resumen** |
| Método gráfico (2 variables): región, vértices con Z, recta de Z en el óptimo; avisa si n > 2 | `FeasibleRegionChart` |
| Sensibilidad: precios sombra, costos reducidos, rangos de c y de b, con interpretación | pestaña **Sensibilidad** |
| Infactible, no acotado, óptimos múltiples (muestra el segundo vértice), degenerado, restricciones redundantes | mensajes claros, nunca un error del programa |

## Requisitos

- **JDK 11 o superior** (`java -version` y `javac -version` deben funcionar). No requiere ninguna librería externa.

## Instalación y ejecución

**Opción A — ejecutable listo** (no hace falta compilar):

```bash
java -jar dist/SimplexRevisado.jar
```

**Opción B — compilar y ejecutar desde el código fuente:**

```bash
# Linux / macOS
./ejecutar.sh

# Windows
ejecutar.bat

# o a mano, desde la carpeta del proyecto
mkdir out
javac -encoding UTF-8 -d out src/*.java
java -cp out SimplexRevisadoApp
```

## Pruebas automatizadas

```bash
./probar.sh        # Linux / macOS      (en Windows: probar.bat)
```

Ejecuta dos suites (sin abrir ventanas):

- `SimplexRevisadoAnalysisTest`: formato, tablas de la interfaz, cambio de variables, gráfica y sensibilidad.
- `SimplexCasosEvaluacionTest` (~24 000 verificaciones):
  - los **7 problemas de la guía** con resultados exactos (x₁=42, x₂=16, Z=3380; Z=17/5; infactible; no acotado;
    óptimos múltiples entre (0, 5/2) y (3, 1); degeneración con una básica en 0);
  - problemas adicionales: 4 variables con mezcla de ≤ ≥ =, ejemplo clásico de ciclado, no acotado detectado tras la Fase I,
    igualdades redundantes;
  - 3 000 problemas aleatorios: el solver directo y el exacto deben coincidir en estado y Z, y toda solución debe ser factible;
  - validación de la sensibilidad **cambiando de verdad el problema y re-resolviendo** (el precio sombra debe predecir el
    cambio de Z; dentro del rango de c la solución óptima no cambia);
  - contenido del paso a paso (entra / razón mínima / sale / pivote / B⁻¹ / tablero) y modo de la interfaz.

## Uso rápido

1. Elija **Maximizar/Minimizar** e ingrese los coeficientes de Z separados por comas (`50, 80`).
2. Use **+ Variable / − Variable** y **+ Agregar restricción / Quitar seleccionada**; complete coeficientes, relación y lado derecho.
3. Elija el **Modo de solución**: _Solución directa_ o _Paso a paso_ y pulse **Resolver modelo**.
4. Revise las pestañas **Resumen**, **Paso a paso** (con ◀ Anterior / Siguiente ▶ y un selector de iteración), **Gráfica** y **Sensibilidad**.
5. Puede editar el modelo y volver a resolver sin reiniciar. Más detalle en `docs/Manual_de_usuario.pdf`.

## Decisiones de diseño

- **Método:** simplex revisado de dos fases (equivale a la Gran M con M → ∞, sin números gigantes). Fase I minimiza la suma de
  artificiales; si no llega a 0, el problema es infactible.
- **Anticiclado:** entra la primera variable con costo reducido positivo y sale la de razón mínima con desempate por menor índice
  (regla de Bland), por lo que el método termina incluso en problemas degenerados.
- **Artificiales en la base:** al terminar la Fase I, toda artificial que quede en 0 se saca con un pivote degenerado; si su fila
  no tiene coeficientes, la restricción es redundante y se informa.
- **Óptimos múltiples:** un costo reducido 0 no basta (en degeneración puede dar el mismo punto); la aplicación busca un segundo
  vértice distinto y lo muestra, o indica que el conjunto óptimo es un rayo.
- **Sensibilidad:** con restricciones redundantes se calcula omitiéndolas (precio sombra 0) y se explica en pantalla; con
  degeneración o óptimos múltiples se advierte que los valores pueden no ser únicos.
- **Dos solvers:** el directo trabaja en `double`; el paso a paso, en fracciones exactas (`BigInteger`). Las pruebas los comparan
  entre sí.

## Estructura

```
src/    SimplexRevisadoApp, SimplexRevisadoSolver, StepByStepSolver, StepByStepPanel, Fraction, FeasibleRegionChart
test/   SimplexRevisadoAnalysisTest, SimplexCasosEvaluacionTest
docs/   Manual_de_usuario.pdf, Guion_video.md, capturas/
dist/   SimplexRevisado.jar
```

## Referencias

Algoritmos estándar de programación lineal (simplex revisado, método de dos fases, regla de Bland, análisis de sensibilidad),
según Hillier & Lieberman, _Introducción a la investigación de operaciones_, y Taha, _Investigación de operaciones_.
El código fue escrito por el equipo; las herramientas de IA se usaron como apoyo y cada integrante debe poder explicarlo.
