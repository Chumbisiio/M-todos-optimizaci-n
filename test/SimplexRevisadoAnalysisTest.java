import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.JTable;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

public final class SimplexRevisadoAnalysisTest {
    private SimplexRevisadoAnalysisTest() {
    }

    public static void main(String[] args) {
        testLocaleIndependentNumberFormatting();
        testSensitivityTableDisplay();
        testChangingVariableCountPreservesModel();
        testConstraintTableHasVisibleRows();
        testThreeVariableSensitivityTables();
        testMaximizationSensitivityAndChart();
        testNegativeRightHandSideSensitivity();
        testMinimizationSensitivity();
        testNonbasicVariableAndRedundantConstraint();
        testUnboundedAndInfeasibleCharts();
        System.out.println("Todas las pruebas de gráfica y sensibilidad pasaron.");
    }

    private static void testLocaleIndependentNumberFormatting() {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("es-CO"));
            assertTrue("42".equals(SimplexRevisadoApp.format(42)),
                    "el resumen no debe terminar en coma por la configuración regional");
            assertTrue("42".equals(FeasibleRegionChart.format(42)),
                    "la gráfica no debe terminar en coma por la configuración regional");
            assertTrue("42.125".equals(FeasibleRegionChart.format(42.125)),
                    "la gráfica debe usar un separador decimal legible");
        } finally {
            Locale.setDefault(original);
        }
    }

    private static void testSensitivityTableDisplay() {
        JTable table = new JTable(new Object[][] {{"Restricción 1", "14"}},
                new Object[] {"Restricción", "Precio sombra"});
        SimplexRevisadoApp.configureSensitivityTable(table);
        Color expectedForeground = new Color(28, 48, 74);
        assertTrue(expectedForeground.equals(table.getSelectionForeground()),
                "el texto seleccionado debe conservar contraste");
        Component selectedCell = table.getCellRenderer(0, 0).getTableCellRendererComponent(
                table, "Restricción 1", true, false, 0, 0);
        assertTrue(expectedForeground.equals(selectedCell.getForeground()),
                "el texto de las celdas seleccionadas debe seguir visible");
        assertTrue(SimplexRevisadoApp.sensitivityRowHeight(120, 3) == 40,
                "pocas filas deben crecer para ocupar mejor el espacio disponible");
        assertTrue(SimplexRevisadoApp.sensitivityRowHeight(2400, 100) == 30,
                "muchas filas deben conservar un tamaño legible y desplazarse");
        assertTrue(SimplexRevisadoApp.constraintsViewportHeight(4, 30, 25)
                        > SimplexRevisadoApp.constraintsViewportHeight(3, 30, 25),
                "el área de restricciones debe crecer cuando se agregan filas");
        assertTrue(SimplexRevisadoApp.constraintsViewportHeight(20, 30, 25)
                        == SimplexRevisadoApp.constraintsViewportHeight(8, 30, 25),
                "la tabla debe limitar su altura y permitir desplazamiento para muchas filas");
    }

    private static void testChangingVariableCountPreservesModel() {
        SimplexRevisadoApp app = new SimplexRevisadoApp();
        app.updateVariableCount(3);
        DefaultTableModel model = (DefaultTableModel) fieldValue(app, "constraintsModel");
        JTextField objective = (JTextField) fieldValue(app, "objectiveCoefficients");
        assertTrue(model.getColumnCount() == 5, "tres variables deben crear cinco columnas");
        assertTrue("0".equals(model.getValueAt(0, 2)), "la variable nueva debe iniciar en cero");
        assertTrue("<=".equals(model.getValueAt(0, 3)), "la relación debe moverse tras las variables");
        assertTrue("100".equals(model.getValueAt(0, 4)), "debe conservarse el lado derecho");
        assertTrue("50, 80, 0".equals(objective.getText()),
                "el nuevo coeficiente objetivo debe iniciar en cero");
        app.addConstraint();
        assertTrue(model.getRowCount() == 4, "el botón de agregar debe crear una fila");
        assertTrue("0".equals(model.getValueAt(3, 0))
                        && "0".equals(model.getValueAt(3, 1))
                        && "0".equals(model.getValueAt(3, 2)),
                "la nueva restricción debe tener una celda por variable");
        assertTrue("<=".equals(model.getValueAt(3, 3)),
                "la relación de la nueva restricción debe seguir después de las variables");
        assertTrue("Restricciones (4)".equals(
                        ((javax.swing.JLabel) fieldValue(app, "constraintsCountLabel")).getText()),
                "el formulario debe indicar el número de restricciones agregadas");

        app.updateVariableCount(1);
        assertTrue(model.getColumnCount() == 3, "la interfaz debe permitir reducir las variables");
        assertTrue("<=".equals(model.getValueAt(0, 1)), "la relación debe conservar su posición");
        assertTrue("100".equals(model.getValueAt(0, 2)), "el lado derecho debe conservarse al reducir");
        assertTrue("50".equals(objective.getText()), "debe quitarse el coeficiente de la variable eliminada");
        app.updateVariableCount(0);
        assertTrue(model.getColumnCount() == 3, "debe mantenerse al menos una variable");
    }

    private static Object fieldValue(Object instance, String name) {
        try {
            Field field = SimplexRevisadoApp.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(instance);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("No se pudo leer el estado de prueba: " + name, exception);
        }
    }

    private static void testConstraintTableHasVisibleRows() {
        try {
            SimplexRevisadoApp app = new SimplexRevisadoApp();
            Method buildModelPanel = SimplexRevisadoApp.class.getDeclaredMethod("buildModelPanel");
            buildModelPanel.setAccessible(true);
            JPanel panel = (JPanel) buildModelPanel.invoke(app);
            panel.setSize(450, 700);
            layoutRecursively(panel);

            JTable table = (JTable) fieldValue(app, "constraintsTable");
            JScrollPane scroll = (JScrollPane) fieldValue(app, "constraintsScroll");
            assertTrue(table.getRowCount() == 3, "la tabla debe conservar las restricciones iniciales");
            assertTrue("2".equals(table.getValueAt(0, 0)),
                    "la tabla debe mostrar los coeficientes iniciales, no solo el encabezado");
            assertTrue(scroll.getViewport().getExtentSize().height >= table.getRowHeight() * table.getRowCount(),
                    "el área inicial debe mostrar las filas de restricciones");
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("No se pudo validar el layout de restricciones.", exception);
        }
    }

    private static void layoutRecursively(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container) {
                layoutRecursively((Container) child);
            }
        }
    }

    private static void testThreeVariableSensitivityTables() {
        List<SimplexRevisadoSolver.Constraint> constraints = List.of(
                constraint(1, 1, 1, SimplexRevisadoSolver.Relation.LESS_OR_EQUAL, 10),
                constraint(1, 2, 3, SimplexRevisadoSolver.Relation.LESS_OR_EQUAL, 15));
        SimplexRevisadoSolver.Result result =
                SimplexRevisadoSolver.solve(new double[] {3, 2, 1}, true, constraints);
        assertNear(10, result.getVariableValues()[0], "x1 con tres variables");
        assertTrue(result.getSensitivity().getReducedCosts().length == 3,
                "debe calcular costos reducidos para cada variable");
        assertTrue(result.getSensitivity().getShadowPrices().length == 2,
                "debe calcular precios sombra para cada restricción");

        Component content = new SimplexRevisadoApp().buildSensitivityContent(result.getSensitivity());
        List<JTable> tables = new ArrayList<>();
        collectTables(content, tables);
        assertTableRows(tables, "Restricción", 2);
        assertTableRows(tables, "Variable", 3);
        assertTableRows(tables, "Coeficiente", 3);
        assertTableRows(tables, "Lado derecho", 2);
    }

    private static void collectTables(Component component, List<JTable> tables) {
        if (component instanceof JTable) {
            tables.add((JTable) component);
        } else if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                collectTables(child, tables);
            }
        }
    }

    private static void assertTableRows(List<JTable> tables, String firstColumn, int expectedRows) {
        for (JTable table : tables) {
            if (firstColumn.equals(table.getColumnName(0))) {
                assertTrue(table.getRowCount() == expectedRows,
                        firstColumn + " debe tener " + expectedRows + " filas");
                return;
            }
        }
        throw new AssertionError("No se encontró la tabla " + firstColumn);
    }

    private static void testMaximizationSensitivityAndChart() {
        List<SimplexRevisadoSolver.Constraint> constraints = List.of(
                constraint(2, 1, SimplexRevisadoSolver.Relation.LESS_OR_EQUAL, 100),
                constraint(1, 3, SimplexRevisadoSolver.Relation.LESS_OR_EQUAL, 90),
                constraint(0, 1, SimplexRevisadoSolver.Relation.LESS_OR_EQUAL, 40));
        double[] objective = {50, 80};
        SimplexRevisadoSolver.Result result =
                SimplexRevisadoSolver.solve(objective, true, constraints);

        assertNear(42, result.getVariableValues()[0], "x1");
        assertNear(16, result.getVariableValues()[1], "x2");
        assertNear(3380, result.getObjectiveValue(), "Z");
        SimplexRevisadoSolver.Sensitivity sensitivity = result.getSensitivity();
        assertTrue(sensitivity.isAvailable(), "sensibilidad disponible");
        assertArrayNear(new double[] {14, 22, 0}, sensitivity.getShadowPrices(), "precios sombra");
        assertArrayNear(new double[] {0, 0}, sensitivity.getReducedCosts(), "costos reducidos");
        assertNear(26.6666666667, sensitivity.getObjectiveCoefficientRanges()[0][0],
                "límite inferior de c1");
        assertNear(160, sensitivity.getObjectiveCoefficientRanges()[0][1], "límite superior de c1");

        double[] increasedRhs = {100.01, 90, 40};
        assertNear(3380.14, solve(objective, true, constraints, increasedRhs).getObjectiveValue(),
                "interpretación del precio sombra");

        FeasibleRegionChart chart = new FeasibleRegionChart(objective, constraints, result);
        chart.setSize(620, 430);
        BufferedImage image = new BufferedImage(620, 430, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        chart.paint(graphics);
        graphics.dispose();
        Color interior = new Color(image.getRGB(110, 350), true);
        assertTrue(interior.getBlue() > interior.getRed(), "la región factible debe sombrearse");
    }

    private static void testNegativeRightHandSideSensitivity() {
        List<SimplexRevisadoSolver.Constraint> constraints = List.of(
                constraint(1, 0, SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL, -2),
                constraint(1, 0, SimplexRevisadoSolver.Relation.LESS_OR_EQUAL, 5),
                constraint(0, 1, SimplexRevisadoSolver.Relation.LESS_OR_EQUAL, 3));
        SimplexRevisadoSolver.Result result =
                SimplexRevisadoSolver.solve(new double[] {1, 2}, true, constraints);
        assertNear(5, result.getVariableValues()[0], "x1 con lado derecho negativo");
        assertNear(3, result.getVariableValues()[1], "x2 con lado derecho negativo");
        assertArrayNear(new double[] {0, 1, 2}, result.getSensitivity().getShadowPrices(),
                "precios sombra con lado derecho negativo");

        List<SimplexRevisadoSolver.Constraint> minConstraints = List.of(
                constraint(-1, 0, SimplexRevisadoSolver.Relation.LESS_OR_EQUAL, -2),
                constraint(1, 0, SimplexRevisadoSolver.Relation.LESS_OR_EQUAL, 5),
                constraint(0, 1, SimplexRevisadoSolver.Relation.LESS_OR_EQUAL, 3));
        SimplexRevisadoSolver.Result minResult =
                SimplexRevisadoSolver.solve(new double[] {1, 0}, false, minConstraints);
        assertNear(2, minResult.getVariableValues()[0], "mínimo con restricción de lado derecho negativo");
        assertNear(-1, minResult.getSensitivity().getShadowPrices()[0],
                "precio sombra de restricción normalizada");
    }

    private static void testMinimizationSensitivity() {
        List<SimplexRevisadoSolver.Constraint> constraints = List.of(
                constraint(1, 1, SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL, 4),
                constraint(1, 0, SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL, 1),
                constraint(0, 1, SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL, 1));
        SimplexRevisadoSolver.Result result =
                SimplexRevisadoSolver.solve(new double[] {3, 2}, false, constraints);
        assertNear(1, result.getVariableValues()[0], "x1 de minimización");
        assertNear(3, result.getVariableValues()[1], "x2 de minimización");
        assertNear(9, result.getObjectiveValue(), "Z de minimización");
        assertArrayNear(new double[] {2, 1, 0}, result.getSensitivity().getShadowPrices(),
                "precios sombra de minimización");
        assertTrue(result.getSensitivity().isAvailable(), "sensibilidad de minimización disponible");
        assertNear(2, result.getSensitivity().getObjectiveCoefficientRanges()[0][0],
                "límite inferior de c1 en minimización");
        assertTrue(Double.isInfinite(result.getSensitivity().getObjectiveCoefficientRanges()[0][1]),
                "límite superior ilimitado de c1 en minimización");
        assertNear(0, result.getSensitivity().getObjectiveCoefficientRanges()[1][0],
                "límite inferior de c2 en minimización");
        assertNear(3, result.getSensitivity().getObjectiveCoefficientRanges()[1][1],
                "límite superior de c2 en minimización");
    }

    private static void testNonbasicVariableAndRedundantConstraint() {
        List<SimplexRevisadoSolver.Constraint> constraints = List.of(
                constraint(1, 0, SimplexRevisadoSolver.Relation.LESS_OR_EQUAL, 5),
                constraint(0, 1, SimplexRevisadoSolver.Relation.LESS_OR_EQUAL, 3));
        SimplexRevisadoSolver.Result result =
                SimplexRevisadoSolver.solve(new double[] {1, 0}, true, constraints);
        double[][] ranges = result.getSensitivity().getObjectiveCoefficientRanges();
        assertTrue(Double.isInfinite(ranges[1][0]) && ranges[1][0] < 0,
                "límite inferior ilimitado para variable no básica");
        assertNear(0, ranges[1][1], "límite superior de variable no básica");

        List<SimplexRevisadoSolver.Constraint> redundant = List.of(
                constraint(1, 0, SimplexRevisadoSolver.Relation.LESS_OR_EQUAL, 1),
                constraint(0, 1, SimplexRevisadoSolver.Relation.LESS_OR_EQUAL, 1),
                constraint(0, 0, SimplexRevisadoSolver.Relation.EQUAL, 0));
        SimplexRevisadoSolver.Result redundantResult =
                SimplexRevisadoSolver.solve(new double[] {1, 1}, true, redundant);
        // Ahora la restricción redundante se omite del cálculo y se explica en el mensaje.
        assertTrue(redundantResult.getSensitivity().isAvailable(),
                "con una restricción redundante la sensibilidad debe calcularse sin ella");
        assertNear(0, redundantResult.getSensitivity().getShadowPrices()[2],
                "precio sombra de la restricción redundante");
        assertTrue(redundantResult.getSensitivity().getMessage().contains("redundantes"),
                "el mensaje debe explicar que hay restricciones redundantes");
    }

    private static void testUnboundedAndInfeasibleCharts() {
        List<SimplexRevisadoSolver.Constraint> unboundedConstraints = List.of(
                constraint(1, 0, SimplexRevisadoSolver.Relation.LESS_OR_EQUAL, 5));
        SimplexRevisadoSolver.Result unbounded =
                SimplexRevisadoSolver.solve(new double[] {1, 0}, true, unboundedConstraints);
        assertTrue(unbounded.getStatus() == SimplexRevisadoSolver.Status.OPTIMAL,
                "óptimo finito con región no acotada");
        BufferedImage unboundedImage = render(new FeasibleRegionChart(
                new double[] {1, 0}, unboundedConstraints, unbounded));
        assertTrue(new Color(unboundedImage.getRGB(100, 250), true).getBlue()
                > new Color(unboundedImage.getRGB(100, 250), true).getRed(),
                "la región no acotada debe aparecer recortada y sombreada");

        List<SimplexRevisadoSolver.Constraint> infeasibleConstraints = List.of(
                constraint(1, 0, SimplexRevisadoSolver.Relation.LESS_OR_EQUAL, 1),
                constraint(1, 0, SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL, 2));
        SimplexRevisadoSolver.Result infeasible =
                SimplexRevisadoSolver.solve(new double[] {1, 0}, true, infeasibleConstraints);
        assertTrue(infeasible.getStatus() == SimplexRevisadoSolver.Status.INFEASIBLE,
                "detectar modelo infactible");
        BufferedImage infeasibleImage = render(new FeasibleRegionChart(
                new double[] {1, 0}, infeasibleConstraints, infeasible));
        Color emptyArea = new Color(infeasibleImage.getRGB(100, 250), true);
        assertTrue(emptyArea.getBlue() <= emptyArea.getRed(),
                "un modelo infactible no debe sombrearse como región factible");
    }

    private static BufferedImage render(FeasibleRegionChart chart) {
        chart.setSize(620, 430);
        BufferedImage image = new BufferedImage(620, 430, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        chart.paint(graphics);
        graphics.dispose();
        return image;
    }

    private static SimplexRevisadoSolver.Constraint constraint(double x1, double x2,
            SimplexRevisadoSolver.Relation relation, double rhs) {
        return new SimplexRevisadoSolver.Constraint(new double[] {x1, x2}, relation, rhs);
    }

    private static SimplexRevisadoSolver.Constraint constraint(double x1, double x2, double x3,
            SimplexRevisadoSolver.Relation relation, double rhs) {
        return new SimplexRevisadoSolver.Constraint(new double[] {x1, x2, x3}, relation, rhs);
    }

    private static SimplexRevisadoSolver.Result solve(double[] objective, boolean maximize,
            List<SimplexRevisadoSolver.Constraint> constraints, double[] rhs) {
        List<SimplexRevisadoSolver.Constraint> changed = new java.util.ArrayList<>();
        for (int row = 0; row < constraints.size(); row++) {
            SimplexRevisadoSolver.Constraint constraint = constraints.get(row);
            changed.add(new SimplexRevisadoSolver.Constraint(constraint.getCoefficients(),
                    constraint.getRelation(), rhs[row]));
        }
        return SimplexRevisadoSolver.solve(objective, maximize, changed);
    }

    private static void assertArrayNear(double[] expected, double[] actual, String name) {
        assertTrue(expected.length == actual.length, name + " tiene longitud esperada");
        for (int index = 0; index < expected.length; index++) {
            assertNear(expected[index], actual[index], name + "[" + index + "]");
        }
    }

    private static void assertNear(double expected, double actual, String name) {
        if (Math.abs(expected - actual) > 1e-6) {
            throw new AssertionError(name + ": se esperaba " + expected + ", se obtuvo " + actual);
        }
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
