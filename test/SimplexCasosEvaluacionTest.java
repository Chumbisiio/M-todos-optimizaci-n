import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import javax.swing.JComboBox;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

/**
 * Pruebas de los casos de evaluación de la guía (problemas 1 a 7), de los casos especiales
 * (óptimos múltiples, degeneración, no acotación, infactibilidad, redundancia), del modo paso a paso
 * y de comparación aleatoria entre el solver directo y el exacto.
 * Ejecución: java -cp out SimplexCasosEvaluacionTest
 */
public final class SimplexCasosEvaluacionTest {
    private static final SimplexRevisadoSolver.Relation LE = SimplexRevisadoSolver.Relation.LESS_OR_EQUAL;
    private static final SimplexRevisadoSolver.Relation GE = SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL;
    private static final SimplexRevisadoSolver.Relation EQ = SimplexRevisadoSolver.Relation.EQUAL;
    private static int checks;

    private SimplexCasosEvaluacionTest() {
    }

    public static void main(String[] args) throws Exception {
        testFraction();
        testProblem1StandardForm();
        testProblem2MinimizationWithArtificials();
        testProblem3ThreeVariables();
        testProblem4Infeasible();
        testProblem5Unbounded();
        testProblem6MultipleOptima();
        testProblem7Degenerate();
        testAdditionalHarderProblems();
        testRedundantEquality();
        testStepByStepContent();
        testInvalidInputIsRejected();
        testRandomAgreementBetweenSolvers();
        testSensitivityByPerturbation();
        testSensitivityWithRedundantConstraintExplained();
        testApplicationStepMode();
        System.out.println("Todas las pruebas de casos de evaluación pasaron (" + checks + " verificaciones).");
    }

    // ---------- Fracciones ----------

    private static void testFraction() {
        check(Fraction.of(0.1).toString().equals("1/10"), "0.1 debe convertirse a 1/10 exacto");
        check(Fraction.of(2.5).toString().equals("5/2"), "2.5 = 5/2");
        check(Fraction.of(-4).toString().equals("-4"), "enteros sin denominador");
        Fraction third = new Fraction(java.math.BigInteger.ONE, java.math.BigInteger.valueOf(3));
        check(third.add(third).add(third).equals(Fraction.ONE), "1/3 + 1/3 + 1/3 = 1 sin error de redondeo");
        check(new Fraction(java.math.BigInteger.valueOf(6), java.math.BigInteger.valueOf(-4)).toString()
                .equals("-3/2"), "se reduce y el signo va al numerador");
    }

    // ---------- Problemas de la guía ----------

    private static void testProblem1StandardForm() {
        List<SimplexRevisadoSolver.Constraint> constraints = List.of(
                con(LE, 100, 2, 1), con(LE, 90, 1, 3), con(LE, 40, 0, 1));
        Both both = solveBoth(new double[] {50, 80}, true, constraints);
        expectOptimal(both, "3380", "42", "16");
        check(both.step.getSlacks()[2].toString().equals("24"), "x2 <= 40 es redundante: holgura 24");
        check(both.step.getSlacks()[0].isZero() && both.step.getSlacks()[1].isZero(),
                "las restricciones 1 y 2 están activas");
        check(!both.step.hasMultipleOptima() && !both.step.isDegenerate(), "problema 1 sin casos especiales");
    }

    private static void testProblem2MinimizationWithArtificials() {
        List<SimplexRevisadoSolver.Constraint> constraints = List.of(
                con(EQ, 3, 3, 1), con(GE, 6, 4, 3), con(GE, -4, -1, -2));
        Both both = solveBoth(new double[] {4, 1}, false, constraints);
        expectOptimal(both, "17/5", "2/5", "9/5");
        check(both.step.getPages().get(0).getHtml().contains("a1") && both.step.getPages().get(0).getHtml()
                .contains("e2"), "la forma estándar muestra artificiales y exceso");
        boolean hasPhaseOne = false;
        for (StepByStepSolver.Page page : both.step.getPages()) {
            hasPhaseOne |= page.getTitle().startsWith("Fase I");
        }
        check(hasPhaseOne, "el problema con = y ≥ requiere Fase I");
    }

    private static void testProblem3ThreeVariables() {
        List<SimplexRevisadoSolver.Constraint> constraints = List.of(
                con(LE, 430, 1, 2, 1), con(LE, 460, 3, 0, 2), con(LE, 420, 1, 4, 0));
        Both both = solveBoth(new double[] {3, 2, 5}, true, constraints);
        expectOptimal(both, "1350", "0", "100", "230");
    }

    private static void testProblem4Infeasible() {
        List<SimplexRevisadoSolver.Constraint> constraints = List.of(con(LE, 2, 1, 1), con(GE, 5, 1, 1));
        Both both = solveBoth(new double[] {1, 1}, true, constraints);
        check(both.direct.getStatus() == SimplexRevisadoSolver.Status.INFEASIBLE, "directo: infactible");
        check(both.step.getStatus() == StepByStepSolver.Status.INFEASIBLE, "paso a paso: infactible");
        check(lastPage(both.step).contains("no tiene solución factible"), "mensaje claro de infactibilidad");
    }

    private static void testProblem5Unbounded() {
        List<SimplexRevisadoSolver.Constraint> constraints = List.of(con(LE, 1, 1, -1), con(LE, 2, -1, 1));
        Both both = solveBoth(new double[] {1, 1}, true, constraints);
        check(both.direct.getStatus() == SimplexRevisadoSolver.Status.UNBOUNDED, "directo: no acotado");
        check(both.step.getStatus() == StepByStepSolver.Status.UNBOUNDED, "paso a paso: no acotado");
        check(lastPage(both.step).contains("no está acotada"), "mensaje claro de no acotación");
        check(lastPage(both.step).contains("Dirección"), "se muestra la dirección de crecimiento sin cota");
    }

    private static void testProblem6MultipleOptima() {
        List<SimplexRevisadoSolver.Constraint> constraints = List.of(con(LE, 5, 1, 2), con(LE, 4, 1, 1));
        Both both = solveBoth(new double[] {2, 4}, true, constraints);
        check(both.direct.hasMultipleOptima(), "directo: detecta óptimos múltiples");
        check(both.step.hasMultipleOptima(), "paso a paso: detecta óptimos múltiples");
        check(both.step.getObjective().toString().equals("10"), "Z = 10");
        Fraction[] a = both.step.getVariables();
        Fraction[] b = both.step.getAlternativeVertex();
        check(b != null, "debe informar el segundo vértice óptimo");
        // Los dos vértices deben ser (3, 1) y (0, 5/2), en cualquier orden.
        String pair = a[0] + "," + a[1] + "|" + b[0] + "," + b[1];
        check(pair.equals("3,1|0,5/2") || pair.equals("0,5/2|3,1"), "segmento entre (0, 5/2) y (3, 1): " + pair);
        for (Fraction[] vertex : List.of(a, b)) {
            Fraction z = Fraction.of(2).multiply(vertex[0]).add(Fraction.of(4).multiply(vertex[1]));
            check(z.toString().equals("10"), "Z = 10 en cada vértice del segmento");
        }
        check(lastPage(both.step).contains("múltiples"), "el resultado explica los óptimos múltiples");
    }

    private static void testProblem7Degenerate() {
        List<SimplexRevisadoSolver.Constraint> constraints = List.of(con(LE, 8, 1, 4), con(LE, 4, 1, 2));
        Both both = solveBoth(new double[] {3, 9}, true, constraints);
        expectOptimal(both, "18", "0", "2");
        check(both.direct.isDegenerate() && both.step.isDegenerate(), "ambos detectan la degeneración");
        check(!both.direct.hasMultipleOptima() && !both.step.hasMultipleOptima(),
                "la degeneración no debe confundirse con óptimos múltiples");
        check(lastPage(both.step).contains("degenerada"), "el resultado explica la degeneración");
        check(lastPage(both.step).contains("s1"), "se indica que la básica nula es s1");
    }

    // ---------- Problemas adicionales (igual o mayor dificultad) ----------

    private static void testAdditionalHarderProblems() {
        // Min con cuatro variables, mezcla de relaciones y un lado derecho negativo.
        Both four = solveBoth(new double[] {2, 3, 1, 4}, false, List.of(
                con(GE, 10, 1, 1, 1, 1), con(LE, 8, 1, -1, 0, 2), con(GE, -6, -1, 0, -1, 0),
                con(EQ, 4, 0, 1, 1, 0)));
        check(four.step.getStatus() == StepByStepSolver.Status.OPTIMAL, "problema de cuatro variables óptimo");
        assertFeasible(four.step.getVariables(), List.of(
                con(GE, 10, 1, 1, 1, 1), con(LE, 8, 1, -1, 0, 2), con(GE, -6, -1, 0, -1, 0),
                con(EQ, 4, 0, 1, 1, 0)));

        // Óptimos múltiples con tres variables: el objetivo es paralelo a la restricción x1 + x2 + x3 <= 6.
        Both three = solveBoth(new double[] {1, 1, 1}, true, List.of(con(LE, 6, 1, 1, 1), con(LE, 4, 1, 0, 0)));
        check(three.step.hasMultipleOptima() && three.direct.hasMultipleOptima(), "óptimos múltiples en 3 variables");
        check(three.step.getObjective().toString().equals("6"), "Z = 6");

        // No acotado con restricción ≥ (necesita Fase I antes de detectar la no acotación).
        Both unbounded = solveBoth(new double[] {1, 2}, true, List.of(con(GE, 2, 1, 1)));
        check(unbounded.direct.getStatus() == SimplexRevisadoSolver.Status.UNBOUNDED
                && unbounded.step.getStatus() == StepByStepSolver.Status.UNBOUNDED, "no acotado tras la Fase I");

        // Degeneración en el vértice inicial y varios empates en la razón mínima.
        Both degenerate = solveBoth(new double[] {10, -57, -9, -24}, true, List.of(
                con(LE, 0, 0.5, -5.5, -2.5, 9), con(LE, 0, 0.5, -1.5, -0.5, 1), con(LE, 1, 1, 0, 0, 0)));
        check(degenerate.step.getStatus() == StepByStepSolver.Status.OPTIMAL, "ejemplo clásico de ciclado termina");
        check(degenerate.step.getObjective().toString().equals("1"), "Z = 1 (la regla de Bland evita el ciclo)");
        check(degenerate.direct.getStatus() == SimplexRevisadoSolver.Status.OPTIMAL
                && Math.abs(degenerate.direct.getObjectiveValue() - 1) < 1e-9, "el solver directo también termina");
    }

    private static void testRedundantEquality() {
        // Dos igualdades proporcionales: la segunda es redundante y deja una artificial en la base.
        List<SimplexRevisadoSolver.Constraint> constraints = List.of(
                con(EQ, 4, 1, 1), con(EQ, 8, 2, 2), con(LE, 3, 1, 0));
        Both both = solveBoth(new double[] {1, 2}, true, constraints);
        expectOptimal(both, "8", "0", "4");
        assertFeasible(both.step.getVariables(), constraints);
        double[] values = both.direct.getVariableValues();
        check(Math.abs(values[0] + values[1] - 4) < 1e-9, "el directo debe devolver un punto factible");
        check(joinedHtml(both.step).contains("redundante"), "el paso a paso explica la restricción redundante");
    }

    // ---------- Paso a paso ----------

    private static void testStepByStepContent() {
        List<SimplexRevisadoSolver.Constraint> constraints = List.of(
                con(LE, 100, 2, 1), con(LE, 90, 1, 3), con(LE, 40, 0, 1));
        StepByStepSolver.Report report = StepByStepSolver.solve(new double[] {50, 80}, true, constraints);
        String all = joinedHtml(report);
        for (String required : new String[] {"Forma estándar", "holgura s1", "Variable que entra",
            "Prueba de la razón mínima", "Variable que sale", "Pivote", "B⁻¹", "Variables básicas",
            "c<sub>j</sub> − z<sub>j</sub>", "Tablero equivalente", "regla de Bland", "óptima"}) {
            check(all.contains(required), "el paso a paso debe mostrar: " + required);
        }
        check(report.getPages().size() >= 4, "forma estándar + iteraciones + resultado");
        check(report.getIterations() == 2, "el problema 1 requiere 2 pivotes");
        // Todos los números de las iteraciones son fracciones exactas: sin decimales como 0.3333.
        for (int index = 1; index < report.getPages().size() - 1; index++) {
            check(!report.getPages().get(index).getHtml().matches("(?s).*\\d\\.\\d.*"),
                    "las iteraciones usan fracciones, no decimales (página " + index + ")");
        }
        // Un problema con coeficientes fraccionarios produce fracciones exactas, no 0.33333.
        StepByStepSolver.Report thirds = StepByStepSolver.solve(new double[] {1, 1}, true,
                List.of(con(LE, 1, 3, 0), con(LE, 1, 0, 3)));
        check(thirds.getVariables()[0].toString().equals("1/3"), "x1 = 1/3 exacto");
    }

    private static void testInvalidInputIsRejected() {
        try {
            StepByStepSolver.solve(new double[] {1, 1}, true, new ArrayList<>());
            check(false, "sin restricciones debe rechazarse");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("restricción"), "mensaje claro sin restricciones");
        }
        try {
            StepByStepSolver.solve(new double[] {1, 1}, true, List.of(con(LE, 1, 1, 1, 1)));
            check(false, "dimensiones inconsistentes deben rechazarse");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("coeficiente"), "mensaje claro de dimensiones");
        }
    }

    // ---------- Comparaciones aleatorias ----------

    private static void testRandomAgreementBetweenSolvers() {
        Random random = new Random(2026);
        SimplexRevisadoSolver.Relation[] relations = SimplexRevisadoSolver.Relation.values();
        int optimal = 0;
        for (int trial = 0; trial < 3000; trial++) {
            int n = 1 + random.nextInt(4);
            int m = 1 + random.nextInt(4);
            double[] objective = new double[n];
            for (int j = 0; j < n; j++) {
                objective[j] = random.nextInt(11) - 3;
            }
            List<SimplexRevisadoSolver.Constraint> constraints = new ArrayList<>();
            for (int i = 0; i < m; i++) {
                double[] coefficients = new double[n];
                for (int j = 0; j < n; j++) {
                    coefficients[j] = random.nextInt(7) - 2;
                }
                if (i > 0 && random.nextInt(5) == 0) {
                    coefficients = constraints.get(random.nextInt(i)).getCoefficients();
                    coefficients[0] *= 2;
                }
                constraints.add(new SimplexRevisadoSolver.Constraint(coefficients,
                        relations[random.nextInt(3)], random.nextInt(13) - 3));
            }
            boolean maximize = random.nextBoolean();
            Both both = solveBoth(objective, maximize, constraints);
            check(both.direct.getStatus().name().equals(both.step.getStatus().name()),
                    "mismo estado en el problema aleatorio " + trial);
            if (both.step.getStatus() == StepByStepSolver.Status.OPTIMAL) {
                optimal++;
                check(Math.abs(both.direct.getObjectiveValue() - both.step.getObjective().toDouble()) < 1e-6,
                        "mismo Z en el problema aleatorio " + trial);
                assertFeasible(both.step.getVariables(), constraints);
                assertFeasible(toFractions(both.direct.getVariableValues()), constraints);
            }
        }
        check(optimal > 500, "la muestra aleatoria debe incluir suficientes problemas óptimos");
    }

    /** Valida la sensibilidad cambiando de verdad el problema y volviendo a resolver. */
    private static void testSensitivityByPerturbation() {
        Random random = new Random(11);
        SimplexRevisadoSolver.Relation[] relations = SimplexRevisadoSolver.Relation.values();
        int verified = 0;
        for (int trial = 0; trial < 3000; trial++) {
            int n = 2 + random.nextInt(3);
            int m = 1 + random.nextInt(4);
            double[] objective = new double[n];
            for (int j = 0; j < n; j++) {
                objective[j] = random.nextInt(9) - 2;
            }
            List<SimplexRevisadoSolver.Constraint> constraints = new ArrayList<>();
            for (int i = 0; i < m; i++) {
                double[] coefficients = new double[n];
                for (int j = 0; j < n; j++) {
                    coefficients[j] = random.nextInt(6) - 1;
                }
                constraints.add(new SimplexRevisadoSolver.Constraint(coefficients,
                        relations[random.nextInt(3)], random.nextInt(12) + 1));
            }
            boolean maximize = random.nextBoolean();
            SimplexRevisadoSolver.Result base = SimplexRevisadoSolver.solve(objective, maximize, constraints);
            if (base.getStatus() != SimplexRevisadoSolver.Status.OPTIMAL || base.isDegenerate()
                    || base.hasMultipleOptima() || !base.getSensitivity().isAvailable()) {
                continue;
            }
            SimplexRevisadoSolver.Sensitivity sensitivity = base.getSensitivity();
            verified++;
            for (int row = 0; row < m; row++) {
                double rhs = constraints.get(row).getRhs();
                double low = sensitivity.getRhsRanges()[row][0];
                double high = sensitivity.getRhsRanges()[row][1];
                double target = !Double.isInfinite(high) ? (rhs + high) / 2
                        : !Double.isInfinite(low) ? (rhs + low) / 2 : rhs + 1;
                if (Math.abs(target - rhs) < 1e-9) {
                    continue;
                }
                List<SimplexRevisadoSolver.Constraint> changed = new ArrayList<>();
                for (int other = 0; other < m; other++) {
                    SimplexRevisadoSolver.Constraint c = constraints.get(other);
                    changed.add(new SimplexRevisadoSolver.Constraint(c.getCoefficients(), c.getRelation(),
                            other == row ? target : c.getRhs()));
                }
                SimplexRevisadoSolver.Result moved = SimplexRevisadoSolver.solve(objective, maximize, changed);
                check(moved.getStatus() == SimplexRevisadoSolver.Status.OPTIMAL,
                        "dentro del rango del lado derecho el problema sigue siendo factible");
                double expected = base.getObjectiveValue() + sensitivity.getShadowPrices()[row] * (target - rhs);
                check(Math.abs(expected - moved.getObjectiveValue()) < 1e-6,
                        "el precio sombra predice el cambio de Z (restricción " + (row + 1) + ")");
            }
            for (int variable = 0; variable < n; variable++) {
                double low = sensitivity.getObjectiveCoefficientRanges()[variable][0];
                double high = sensitivity.getObjectiveCoefficientRanges()[variable][1];
                double coefficient = objective[variable];
                check(coefficient >= low - 1e-7 && coefficient <= high + 1e-7,
                        "el coeficiente actual está dentro de su rango");
                double target = !Double.isInfinite(high) ? (coefficient + high) / 2
                        : !Double.isInfinite(low) ? (coefficient + low) / 2 : coefficient + 1;
                double[] changed = objective.clone();
                changed[variable] = target;
                SimplexRevisadoSolver.Result moved = SimplexRevisadoSolver.solve(changed, maximize, constraints);
                check(moved.getStatus() == SimplexRevisadoSolver.Status.OPTIMAL
                        && Math.abs(moved.getVariableValues()[variable] - base.getVariableValues()[variable]) < 1e-6,
                        "dentro del rango del coeficiente la solución óptima no cambia (x" + (variable + 1) + ")");
            }
        }
        check(verified > 300, "la validación de sensibilidad debe cubrir suficientes problemas: " + verified);
    }

    private static void testSensitivityWithRedundantConstraintExplained() {
        List<SimplexRevisadoSolver.Constraint> constraints = List.of(
                con(EQ, 4, 1, 1), con(EQ, 8, 2, 2), con(LE, 3, 1, 0));
        SimplexRevisadoSolver.Sensitivity sensitivity =
                SimplexRevisadoSolver.solve(new double[] {1, 2}, true, constraints).getSensitivity();
        check(sensitivity.isAvailable(), "sensibilidad disponible aunque haya una restricción redundante");
        check(sensitivity.getMessage().contains("redundantes"), "el mensaje explica la redundancia");
        SimplexRevisadoSolver.Sensitivity degenerate = SimplexRevisadoSolver.solve(new double[] {3, 9}, true,
                List.of(con(LE, 8, 1, 4), con(LE, 4, 1, 2))).getSensitivity();
        check(degenerate.getMessage().contains("degenerada"),
                "el mensaje advierte que la degeneración afecta la sensibilidad");
    }

    // ---------- Interfaz ----------

    private static void testApplicationStepMode() throws Exception {
        System.setProperty("java.awt.headless", "true");
        SimplexRevisadoApp app = new SimplexRevisadoApp();
        Method buildContent = SimplexRevisadoApp.class.getDeclaredMethod("buildContent");
        buildContent.setAccessible(true);
        buildContent.invoke(app);
        DefaultTableModel model = (DefaultTableModel) field(app, "constraintsModel");
        ((JTextField) field(app, "objectiveCoefficients")).setText("3, 9");
        model.setValueAt("1", 0, 0);
        model.setValueAt("4", 0, 1);
        model.setValueAt("8", 0, 3);
        model.setValueAt("1", 1, 0);
        model.setValueAt("2", 1, 1);
        model.setValueAt("4", 1, 3);
        model.removeRow(2);
        JComboBox<?> mode = (JComboBox<?>) field(app, "solveMode");
        check(mode.getItemCount() == 2, "el usuario puede elegir entre dos modos");
        Method solve = SimplexRevisadoApp.class.getDeclaredMethod("solveProblem");
        solve.setAccessible(true);

        mode.setSelectedIndex(1);
        solve.invoke(app);
        StepByStepPanel panel = (StepByStepPanel) field(app, "stepPanel");
        JTabbedPane tabs = (JTabbedPane) field(app, "resultTabs");
        check(panel.pageCount() >= 3, "el modo paso a paso carga las iteraciones");
        check(tabs.getTitleAt(tabs.getSelectedIndex()).equals("Paso a paso"), "se abre la pestaña Paso a paso");
        check(panel.currentHtml().contains("Forma est"), "la primera pantalla es la forma estándar");

        mode.setSelectedIndex(0);
        solve.invoke(app);
        check(panel.pageCount() == 0, "en modo directo no se carga el paso a paso");
        check(tabs.getSelectedIndex() == 0, "en modo directo se muestra el resumen");
    }

    // ---------- Utilidades ----------

    private static final class Both {
        private SimplexRevisadoSolver.Result direct;
        private StepByStepSolver.Report step;
    }

    private static Both solveBoth(double[] objective, boolean maximize,
            List<SimplexRevisadoSolver.Constraint> constraints) {
        Both both = new Both();
        both.direct = SimplexRevisadoSolver.solve(objective, maximize, constraints);
        both.step = StepByStepSolver.solve(objective, maximize, constraints);
        return both;
    }

    private static void expectOptimal(Both both, String z, String... variables) {
        check(both.direct.getStatus() == SimplexRevisadoSolver.Status.OPTIMAL, "directo: óptimo");
        check(both.step.getStatus() == StepByStepSolver.Status.OPTIMAL, "paso a paso: óptimo");
        check(both.step.getObjective().toString().equals(z), "Z exacto = " + z + ", fue " + both.step.getObjective());
        check(Math.abs(both.direct.getObjectiveValue() - Fraction.of(0).add(parse(z)).toDouble()) < 1e-9,
                "Z directo = " + z);
        for (int index = 0; index < variables.length; index++) {
            check(both.step.getVariables()[index].toString().equals(variables[index]),
                    "x" + (index + 1) + " exacto = " + variables[index] + ", fue " + both.step.getVariables()[index]);
            check(Math.abs(both.direct.getVariableValues()[index] - parse(variables[index]).toDouble()) < 1e-9,
                    "x" + (index + 1) + " directo = " + variables[index]);
        }
    }

    private static Fraction parse(String text) {
        String[] parts = text.split("/");
        return parts.length == 1 ? Fraction.of(Long.parseLong(parts[0]))
                : Fraction.of(Long.parseLong(parts[0])).divide(Fraction.of(Long.parseLong(parts[1])));
    }

    private static Fraction[] toFractions(double[] values) {
        Fraction[] result = new Fraction[values.length];
        for (int index = 0; index < values.length; index++) {
            result[index] = Fraction.of(Math.round(values[index] * 1e9) / 1e9);
        }
        return result;
    }

    private static void assertFeasible(Fraction[] x, List<SimplexRevisadoSolver.Constraint> constraints) {
        for (Fraction value : x) {
            check(value.signum() >= 0 || value.toDouble() > -1e-6, "x >= 0");
        }
        for (SimplexRevisadoSolver.Constraint constraint : constraints) {
            double activity = 0;
            double[] coefficients = constraint.getCoefficients();
            for (int j = 0; j < x.length; j++) {
                activity += coefficients[j] * x[j].toDouble();
            }
            boolean ok = constraint.getRelation() == LE ? activity <= constraint.getRhs() + 1e-6
                    : constraint.getRelation() == GE ? activity >= constraint.getRhs() - 1e-6
                            : Math.abs(activity - constraint.getRhs()) <= 1e-6;
            check(ok, "la solución debe cumplir cada restricción: " + Arrays.toString(coefficients));
        }
    }

    private static String lastPage(StepByStepSolver.Report report) {
        return report.getPages().get(report.getPages().size() - 1).getHtml();
    }

    private static String joinedHtml(StepByStepSolver.Report report) {
        StringBuilder all = new StringBuilder();
        for (StepByStepSolver.Page page : report.getPages()) {
            all.append(page.getHtml());
        }
        return all.toString();
    }

    private static SimplexRevisadoSolver.Constraint con(SimplexRevisadoSolver.Relation relation, double rhs,
            double... coefficients) {
        return new SimplexRevisadoSolver.Constraint(coefficients, relation, rhs);
    }

    private static Object field(Object instance, String name) throws Exception {
        Field field = instance.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(instance);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
