import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.JPanel;

@SuppressWarnings("serial")
public final class FeasibleRegionChart extends JPanel {
    private static final double EPSILON = 1e-8;
    private static final Color NAVY = new Color(28, 48, 74);
    private static final Color MUTED = new Color(78, 96, 116);
    private final double[] objective;
    private final List<SimplexRevisadoSolver.Constraint> constraints;
    private final SimplexRevisadoSolver.Result result;

    /** Recibe el modelo y el resultado para preparar el panel gráfico. */
    public FeasibleRegionChart(double[] objective,
            List<SimplexRevisadoSolver.Constraint> constraints,
            SimplexRevisadoSolver.Result result) {
        this.objective = objective.clone();
        this.constraints = new ArrayList<>(constraints);
        this.result = result;
        setBackground(Color.WHITE);
        setPreferredSize(new Dimension(700, 500));
    }

    /**
     * Dibuja en cada actualización los ejes, restricciones, región factible,
     * vértices y recta del objetivo óptimo.
     */
    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int left = 78;
        int right = getWidth() - 36;
        int top = 64;
        int bottom = getHeight() - 68;
        if (right <= left || bottom <= top) {
            g.dispose();
            return;
        }

        double[] bounds = chartBounds();
        double xMax = bounds[0];
        double yMax = bounds[1];
        drawHeading(g);
        drawGrid(g, left, top, right, bottom, xMax, yMax);
        if (result.getStatus() != SimplexRevisadoSolver.Status.INFEASIBLE) {
            drawRegion(g, clippedRegion(xMax, yMax), left, top, right, bottom, xMax, yMax);
        }
        drawConstraints(g, left, top, right, bottom, xMax, yMax);
        drawAxes(g, left, top, right, bottom);

        if (result.getStatus() == SimplexRevisadoSolver.Status.INFEASIBLE) {
            drawMessage(g, "El modelo es infactible: no existe región factible.");
        } else {
            drawVertices(g, findVertices(), left, top, right, bottom, xMax, yMax);
            if (result.getStatus() == SimplexRevisadoSolver.Status.OPTIMAL) {
                drawObjectiveLine(g, left, top, right, bottom, xMax, yMax);
            }
            String note = isRegionUnbounded()
                    ? "Región no acotada; se muestra una ventana recortada."
                    : result.getStatus() == SimplexRevisadoSolver.Status.UNBOUNDED
                            ? "La función objetivo no tiene óptimo finito."
                            : "Región factible acotada.";
            g.setColor(MUTED);
            g.setFont(getFont().deriveFont(12f));
            g.drawString(note, 20, bottom + 46);
        }
        g.dispose();
    }

    /** Dibuja el título de la gráfica y la indicación de variables no negativas. */
    private void drawHeading(Graphics2D g) {
        g.setColor(NAVY);
        g.setFont(getFont().deriveFont(Font.BOLD, 18f));
        g.drawString("Región factible y vértices", 20, 28);
        g.setFont(getFont().deriveFont(13f));
        g.setColor(MUTED);
        g.drawString("Variables no negativas: x1, x2 ≥ 0", 20, 50);
    }

    /** Traza la cuadrícula y escribe las etiquetas numéricas de ambos ejes. */
    private void drawGrid(Graphics2D g, int left, int top, int right, int bottom,
            double xMax, double yMax) {
        g.setFont(getFont().deriveFont(12f));
        for (int tick = 0; tick <= 5; tick++) {
            int x = left + (right - left) * tick / 5;
            int y = bottom - (bottom - top) * tick / 5;
            g.setColor(new Color(235, 239, 244));
            g.drawLine(x, top, x, bottom);
            g.drawLine(left, y, right, y);
            g.setColor(MUTED);
            g.drawString(format(xMax * tick / 5.0), x - 12, bottom + 20);
            g.drawString(format(yMax * tick / 5.0), 8, y + 5);
        }
    }

    /** Dibuja los ejes coordenados y sus nombres. */
    private void drawAxes(Graphics2D g, int left, int top, int right, int bottom) {
        g.setColor(NAVY);
        g.drawLine(left, bottom, right, bottom);
        g.drawLine(left, bottom, left, top);
        g.setFont(getFont().deriveFont(Font.BOLD, 13f));
        g.drawString("x1", right - 16, bottom + 42);
        g.drawString("x2", left - 38, top + 10);
    }

    /** Rellena y contornea el polígono que representa la región factible. */
    private void drawRegion(Graphics2D g, List<double[]> region, int left, int top, int right,
            int bottom, double xMax, double yMax) {
        if (region.size() < 3) {
            return;
        }
        Path2D path = new Path2D.Double();
        for (int index = 0; index < region.size(); index++) {
            double[] point = region.get(index);
            int x = screenX(point[0], left, right, xMax);
            int y = screenY(point[1], top, bottom, yMax);
            if (index == 0) {
                path.moveTo(x, y);
            } else {
                path.lineTo(x, y);
            }
        }
        path.closePath();
        g.setColor(new Color(210, 232, 249, 170));
        g.fill(path);
        g.setColor(new Color(112, 163, 207));
        g.draw(path);
    }

    /** Representa cada restricción como una línea y la identifica con R1, R2, etc. */
    private void drawConstraints(Graphics2D g, int left, int top, int right, int bottom,
            double xMax, double yMax) {
        Color[] colors = {
            new Color(211, 93, 71), new Color(65, 139, 101),
            new Color(141, 101, 178), new Color(211, 151, 54)
        };
        for (int index = 0; index < constraints.size(); index++) {
            SimplexRevisadoSolver.Constraint constraint = constraints.get(index);
            double[] coefficients = constraint.getCoefficients();
            List<double[]> points = lineIntersections(coefficients[0], coefficients[1],
                    constraint.getRhs(), xMax, yMax);
            if (points.size() < 2) {
                continue;
            }
            g.setColor(colors[index % colors.length]);
            g.setStroke(new BasicStroke(1.5f));
            double[] first = points.get(0);
            double[] second = points.get(1);
            g.drawLine(screenX(first[0], left, right, xMax), screenY(first[1], top, bottom, yMax),
                    screenX(second[0], left, right, xMax), screenY(second[1], top, bottom, yMax));
            g.setFont(getFont().deriveFont(Font.BOLD, 12f));
            g.drawString("R" + (index + 1), screenX(first[0], left, right, xMax) + 4,
                    screenY(first[1], top, bottom, yMax) - 4);
        }
    }

    /** Marca los vértices factibles y muestra sus coordenadas y valor de Z. */
    private void drawVertices(Graphics2D g, List<double[]> vertices, int left, int top, int right,
            int bottom, double xMax, double yMax) {
        g.setFont(getFont().deriveFont(12f));
        FontMetrics metrics = g.getFontMetrics();
        List<Rectangle> labelBounds = new ArrayList<>();
        for (int index = 0; index < vertices.size(); index++) {
            double[] vertex = vertices.get(index);
            int x = screenX(vertex[0], left, right, xMax);
            int y = screenY(vertex[1], top, bottom, yMax);
            double z = objective[0] * vertex[0] + objective[1] * vertex[1];
            String label = "V" + (index + 1) + " (" + format(vertex[0]) + ", " + format(vertex[1])
                    + ") Z=" + format(z);
            int width = metrics.stringWidth(label);
            int height = metrics.getHeight();
            Rectangle bounds = findLabelBounds(x, y, width, height, left, top, right, bottom, labelBounds);
            if (bounds == null) {
                continue;
            }
            g.setColor(NAVY);
            g.fillOval(x - 4, y - 4, 8, 8);
            g.setColor(new Color(255, 255, 255, 230));
            g.fillRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, 8, 8);
            g.setColor(new Color(190, 204, 219));
            g.drawRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, 8, 8);
            g.setColor(NAVY);
            g.drawString(label, bounds.x + 5, bounds.y + 3 + metrics.getAscent());
            labelBounds.add(bounds);
        }
    }

    /** Ubica la etiqueta del vértice cerca de su punto sin chocar con otras etiquetas. */
    private Rectangle findLabelBounds(int x, int y, int textWidth, int textHeight, int left, int top,
            int right, int bottom, List<Rectangle> occupied) {
        int width = textWidth + 10;
        int height = textHeight + 6;
        int gap = 8;
        int[][] offsets = {
            {gap, -height - gap}, {gap, gap}, {-width - gap, -height - gap},
            {-width - gap, gap}, {-width / 2, -height - gap}, {-width / 2, gap},
            {gap, -height * 2}, {-width - gap, -height * 2}
        };
        for (int[] offset : offsets) {
            Rectangle candidate = new Rectangle(x + offset[0], y + offset[1], width, height);
            if (candidate.x < left || candidate.y < top
                    || candidate.x + candidate.width > right || candidate.y + candidate.height > bottom) {
                continue;
            }
            boolean overlaps = false;
            for (Rectangle existing : occupied) {
                if (candidate.intersects(existing)) {
                    overlaps = true;
                    break;
                }
            }
            if (!overlaps) {
                return candidate;
            }
        }
        return null;
    }

    /** Traza la recta correspondiente al valor óptimo de la función objetivo. */
    private void drawObjectiveLine(Graphics2D g, int left, int top, int right, int bottom,
            double xMax, double yMax) {
        if (objective[0] == 0 && objective[1] == 0) {
            return;
        }
        List<double[]> points = lineIntersections(objective[0], objective[1],
                result.getObjectiveValue(), xMax, yMax);
        if (points.size() < 2) {
            return;
        }
        g.setColor(new Color(30, 93, 173));
        g.setStroke(new BasicStroke(2f));
        double[] first = points.get(0);
        double[] second = points.get(1);
        g.drawLine(screenX(first[0], left, right, xMax), screenY(first[1], top, bottom, yMax),
                screenX(second[0], left, right, xMax), screenY(second[1], top, bottom, yMax));
        g.setFont(getFont().deriveFont(Font.BOLD, 13f));
        g.drawString("Z óptima = " + format(result.getObjectiveValue()), right - 150, top + 18);
    }

    /** Muestra un mensaje central de estado dentro del panel gráfico. */
    private void drawMessage(Graphics2D g, String message) {
        g.setColor(NAVY);
        g.setFont(getFont().deriveFont(Font.BOLD, 16f));
        g.drawString(message, 92, 96);
    }

    /** Convierte una coordenada x del modelo a una posición horizontal de pantalla. */
    private int screenX(double x, int left, int right, double xMax) {
        return left + (int) Math.round((right - left) * x / xMax);
    }

    /** Convierte una coordenada y del modelo a una posición vertical de pantalla. */
    private int screenY(double y, int top, int bottom, double yMax) {
        return bottom - (int) Math.round((bottom - top) * y / yMax);
    }

    /** Calcula los límites máximos visibles de los ejes con un margen adicional. */
    private double[] chartBounds() {
        double xMax = 0;
        double yMax = 0;
        for (double[] vertex : findVertices()) {
            xMax = Math.max(xMax, vertex[0]);
            yMax = Math.max(yMax, vertex[1]);
        }
        for (SimplexRevisadoSolver.Constraint constraint : constraints) {
            double[] coefficients = constraint.getCoefficients();
            if (Math.abs(coefficients[0]) > EPSILON) {
                xMax = Math.max(xMax, Math.abs(constraint.getRhs() / coefficients[0]));
            }
            if (Math.abs(coefficients[1]) > EPSILON) {
                yMax = Math.max(yMax, Math.abs(constraint.getRhs() / coefficients[1]));
            }
        }
        if (result.getStatus() == SimplexRevisadoSolver.Status.OPTIMAL) {
            double[] values = result.getVariableValues();
            xMax = Math.max(xMax, values[0]);
            yMax = Math.max(yMax, values[1]);
        }
        return new double[] {
            Math.min(1_000_000, Math.max(10, xMax * 1.15)),
            Math.min(1_000_000, Math.max(10, yMax * 1.15))
        };
    }

    /**
     * Intersecta los ejes y todas las restricciones, y conserva solo las
     * intersecciones que pertenecen a la región factible.
     */
    private List<double[]> findVertices() {
        List<double[]> lines = new ArrayList<>();
        lines.add(new double[] {1, 0, 0});
        lines.add(new double[] {0, 1, 0});
        for (SimplexRevisadoSolver.Constraint constraint : constraints) {
            double[] coefficients = constraint.getCoefficients();
            lines.add(new double[] {coefficients[0], coefficients[1], constraint.getRhs()});
        }
        List<double[]> vertices = new ArrayList<>();
        for (int first = 0; first < lines.size(); first++) {
            for (int second = first + 1; second < lines.size(); second++) {
                double[] a = lines.get(first);
                double[] b = lines.get(second);
                double determinant = a[0] * b[1] - b[0] * a[1];
                if (Math.abs(determinant) <= EPSILON) {
                    continue;
                }
                double x = (a[2] * b[1] - b[2] * a[1]) / determinant;
                double y = (a[0] * b[2] - b[0] * a[2]) / determinant;
                double[] candidate = {x, y};
                if (isFeasible(candidate) && !containsPoint(vertices, candidate)) {
                    vertices.add(candidate);
                }
            }
        }
        return vertices;
    }

    /** Comprueba si un punto cumple la no negatividad y todas las restricciones. */
    private boolean isFeasible(double[] point) {
        if (point[0] < -EPSILON || point[1] < -EPSILON) {
            return false;
        }
        for (SimplexRevisadoSolver.Constraint constraint : constraints) {
            double[] coefficients = constraint.getCoefficients();
            double difference = coefficients[0] * point[0] + coefficients[1] * point[1]
                    - constraint.getRhs();
            if ((constraint.getRelation() == SimplexRevisadoSolver.Relation.LESS_OR_EQUAL
                            && difference > EPSILON)
                    || (constraint.getRelation() == SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL
                            && difference < -EPSILON)
                    || (constraint.getRelation() == SimplexRevisadoSolver.Relation.EQUAL
                            && Math.abs(difference) > EPSILON)) {
                return false;
            }
        }
        return true;
    }

    /** Evita agregar puntos repetidos dentro de una lista de vértices o líneas. */
    private boolean containsPoint(List<double[]> points, double[] candidate) {
        for (double[] point : points) {
            if (Math.abs(point[0] - candidate[0]) <= EPSILON
                    && Math.abs(point[1] - candidate[1]) <= EPSILON) {
                return true;
            }
        }
        return false;
    }

    /**
     * Recorta el rectángulo visible mediante todas las restricciones
     * para obtener el polígono factible mostrado en la gráfica.
     */
    private List<double[]> clippedRegion(double xMax, double yMax) {
        List<double[]> polygon = new ArrayList<>();
        polygon.add(new double[] {0, 0});
        polygon.add(new double[] {xMax, 0});
        polygon.add(new double[] {xMax, yMax});
        polygon.add(new double[] {0, yMax});
        for (SimplexRevisadoSolver.Constraint constraint : constraints) {
            double[] coefficients = constraint.getCoefficients();
            double a = coefficients[0];
            double b = coefficients[1];
            double rhs = constraint.getRhs();
            SimplexRevisadoSolver.Relation relation = constraint.getRelation();
            if (relation == SimplexRevisadoSolver.Relation.LESS_OR_EQUAL) {
                polygon = clip(polygon, a, b, rhs);
            } else if (relation == SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL) {
                polygon = clip(polygon, -a, -b, -rhs);
            } else {
                polygon = clip(polygon, a, b, rhs);
                polygon = clip(polygon, -a, -b, -rhs);
            }
        }
        return polygon;
    }

    /** Aplica una restricción lineal a un polígono mediante recorte de Sutherland-Hodgman. */
    private List<double[]> clip(List<double[]> polygon, double a, double b, double rhs) {
        List<double[]> clipped = new ArrayList<>();
        if (polygon.isEmpty()) {
            return clipped;
        }
        double[] previous = polygon.get(polygon.size() - 1);
        double previousValue = a * previous[0] + b * previous[1] - rhs;
        for (double[] current : polygon) {
            double currentValue = a * current[0] + b * current[1] - rhs;
            boolean previousInside = previousValue <= EPSILON;
            boolean currentInside = currentValue <= EPSILON;
            if (previousInside != currentInside) {
                double ratio = previousValue / (previousValue - currentValue);
                clipped.add(new double[] {
                    previous[0] + ratio * (current[0] - previous[0]),
                    previous[1] + ratio * (current[1] - previous[1])
                });
            }
            if (currentInside) {
                clipped.add(current.clone());
            }
            previous = current;
            previousValue = currentValue;
        }
        return clipped;
    }

    /** Obtiene los puntos donde una recta cruza los bordes visibles de la gráfica. */
    private List<double[]> lineIntersections(double a, double b, double rhs, double xMax, double yMax) {
        List<double[]> points = new ArrayList<>();
        if (Math.abs(b) > EPSILON) {
            addLinePoint(points, 0, rhs / b, xMax, yMax);
            addLinePoint(points, xMax, (rhs - a * xMax) / b, xMax, yMax);
        }
        if (Math.abs(a) > EPSILON) {
            addLinePoint(points, rhs / a, 0, xMax, yMax);
            addLinePoint(points, (rhs - b * yMax) / a, yMax, xMax, yMax);
        }
        return points;
    }

    /** Valida un punto de una recta y lo agrega sin duplicados si está dentro de la ventana. */
    private void addLinePoint(List<double[]> points, double x, double y, double xMax, double yMax) {
        if (x < -EPSILON || x > xMax + EPSILON || y < -EPSILON || y > yMax + EPSILON) {
            return;
        }
        double[] point = {Math.max(0, x), Math.max(0, y)};
        if (!containsPoint(points, point)) {
            points.add(point);
        }
    }

    /**
     * Evalúa si el conjunto factible es no acotado según sus restricciones
     * y el recorte realizado sobre el primer cuadrante.
     */
    private boolean isRegionUnbounded() {
        double low = 0;
        double high = 1;
        for (SimplexRevisadoSolver.Constraint constraint : constraints) {
            double[] coefficients = constraint.getCoefficients();
            double intercept = coefficients[1];
            double slope = coefficients[0] - coefficients[1];
            SimplexRevisadoSolver.Relation relation = constraint.getRelation();
            if (Math.abs(slope) <= EPSILON) {
                if ((relation == SimplexRevisadoSolver.Relation.LESS_OR_EQUAL && intercept > EPSILON)
                        || (relation == SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL
                                && intercept < -EPSILON)
                        || (relation == SimplexRevisadoSolver.Relation.EQUAL
                                && Math.abs(intercept) > EPSILON)) {
                    return false;
                }
                continue;
            }
            double boundary = -intercept / slope;
            if (relation == SimplexRevisadoSolver.Relation.LESS_OR_EQUAL) {
                if (slope > 0) {
                    high = Math.min(high, boundary);
                } else {
                    low = Math.max(low, boundary);
                }
            } else if (relation == SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL) {
                if (slope > 0) {
                    low = Math.max(low, boundary);
                } else {
                    high = Math.min(high, boundary);
                }
            } else {
                low = Math.max(low, boundary);
                high = Math.min(high, boundary);
            }
            if (low > high + EPSILON) {
                return false;
            }
        }
        return low <= high + EPSILON;
    }

    /** Formatea una coordenada con tres decimales como máximo y sin ceros finales. */
    static String format(double value) {
        return String.format(Locale.ROOT, "%.3f", value).replaceAll("\\.?0+$", "");
    }
}
