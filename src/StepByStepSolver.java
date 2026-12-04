import java.util.ArrayList;
import java.util.List;

/**
 * Modo paso a paso: simplex revisado de dos fases con fracciones exactas.
 *
 * <p>Resuelve el mismo problema que {@link SimplexRevisadoSolver}, pero registra cada decisión del
 * método (forma estándar, variable que entra, razón mínima, variable que sale, pivote, B⁻¹, variables
 * básicas, multiplicadores y costos reducidos) como páginas HTML que muestra {@link StepByStepPanel}.
 * Regla de entrada: primera variable con costo reducido positivo (Bland); regla de salida: razón mínima
 * con desempate por menor índice (Bland). Así el método nunca cicla en problemas degenerados.
 */
public final class StepByStepSolver {
    public enum Status {
        OPTIMAL,
        INFEASIBLE,
        UNBOUNDED
    }

    /** Una pantalla del paso a paso: título para el selector y contenido HTML. */
    public static final class Page {
        private final String title;
        private final String html;

        private Page(String title, String html) {
            this.title = title;
            this.html = html;
        }

        public String getTitle() {
            return title;
        }

        public String getHtml() {
            return html;
        }
    }

    /** Resultado exacto del proceso completo. */
    public static final class Report {
        private Status status;
        private final List<Page> pages = new ArrayList<>();
        private Fraction[] variables;
        private Fraction objective;
        private Fraction[] slacks;
        private boolean degenerate;
        private boolean multipleOptima;
        private boolean unboundedOptimalSet;
        private Fraction[] alternativeVertex;
        private int iterations;

        public Status getStatus() {
            return status;
        }

        public List<Page> getPages() {
            return pages;
        }

        /** Valores exactos de x1..xn (null si no hay óptimo). */
        public Fraction[] getVariables() {
            return variables;
        }

        /** Valor exacto de Z en el sentido original del problema (null si no hay óptimo). */
        public Fraction getObjective() {
            return objective;
        }

        /** Holgura (≤), exceso (≥) o 0 (=) de cada restricción. */
        public Fraction[] getSlacks() {
            return slacks;
        }

        public boolean isDegenerate() {
            return degenerate;
        }

        /** Verdadero solo si se encontró otro óptimo distinto (no basta un costo reducido cero). */
        public boolean hasMultipleOptima() {
            return multipleOptima;
        }

        /** Verdadero si el conjunto de óptimos alternos no está acotado (hay un rayo óptimo). */
        public boolean hasUnboundedOptimalSet() {
            return unboundedOptimalSet;
        }

        /** Segundo vértice óptimo, o null si no hay (o si los óptimos forman un rayo). */
        public Fraction[] getAlternativeVertex() {
            return alternativeVertex;
        }

        /** Número total de pivotes realizados (fase I + fase II). */
        public int getIterations() {
            return iterations;
        }
    }

    /** Impide crear instancias: se usa mediante {@link #solve}. */
    private StepByStepSolver() {
    }

    /** Resuelve y documenta el problema. Lanza IllegalArgumentException si los datos son inválidos. */
    public static Report solve(double[] objective, boolean maximize,
            List<SimplexRevisadoSolver.Constraint> constraints) {
        if (objective == null || objective.length == 0) {
            throw new IllegalArgumentException("Debe ingresar al menos una variable.");
        }
        if (constraints == null || constraints.isEmpty()) {
            throw new IllegalArgumentException("Agregue al menos una restricción.");
        }
        for (SimplexRevisadoSolver.Constraint constraint : constraints) {
            if (constraint.getCoefficients().length != objective.length) {
                throw new IllegalArgumentException("Las restricciones deben tener un coeficiente por variable.");
            }
        }
        return new Run(objective, maximize, constraints).execute();
    }

    /** Celda destacada en las tablas HTML. */
    private static final class Hl {
        private final String text;

        private Hl(String text) {
            this.text = text;
        }
    }

    /** Estado y lógica de una ejecución. */
    private static final class Run {
        private final boolean maximize;
        private final List<SimplexRevisadoSolver.Constraint> constraints;
        private final int n;
        private final int m;
        private final Fraction[] originalCost;
        private final List<String> names = new ArrayList<>();
        private final List<Fraction[]> columns = new ArrayList<>();
        private final List<Boolean> artificial = new ArrayList<>();
        private final Fraction[] b;
        private final boolean[] flipped;
        private final SimplexRevisadoSolver.Relation[] normalizedRelation;
        private int[] basis;
        private Fraction[][] binv;
        private final Report report = new Report();
        private boolean hasArtificial;
        private Fraction[] unboundedDirection;
        private Fraction[] unboundedFrom;

        private Run(double[] objective, boolean maximize, List<SimplexRevisadoSolver.Constraint> constraints) {
            this.maximize = maximize;
            this.constraints = constraints;
            this.n = objective.length;
            this.m = constraints.size();
            this.originalCost = new Fraction[n];
            for (int j = 0; j < n; j++) {
                originalCost[j] = Fraction.of(objective[j]);
            }
            this.b = new Fraction[m];
            this.flipped = new boolean[m];
            this.normalizedRelation = new SimplexRevisadoSolver.Relation[m];
        }

        private Report execute() {
            buildStandardForm();
            if (!hasArtificial) {
                Fraction[] cost = phaseTwoCost();
                if (!runPhase("Simplex", cost, true)) {
                    return finishUnbounded();
                }
                return finishOptimal();
            }

            Fraction[] phaseOne = new Fraction[columns.size()];
            for (int j = 0; j < phaseOne.length; j++) {
                phaseOne[j] = artificial.get(j) ? Fraction.of(-1) : Fraction.ZERO;
            }
            runPhase("Fase I", phaseOne, false);
            Fraction[] xB = multiply(binv, b);
            Fraction sumArtificial = Fraction.ZERO;
            for (int i = 0; i < m; i++) {
                if (artificial.get(basis[i])) {
                    sumArtificial = sumArtificial.add(xB[i]);
                }
            }
            if (sumArtificial.signum() > 0) {
                return finishInfeasible(sumArtificial, xB);
            }
            transitionToPhaseTwo();
            if (!runPhase("Fase II", phaseTwoCost(), true)) {
                return finishUnbounded();
            }
            return finishOptimal();
        }

        // ---------- Forma estándar ----------

        private void buildStandardForm() {
            for (int j = 0; j < n; j++) {
                names.add("x" + (j + 1));
                columns.add(new Fraction[m]);
                artificial.add(false);
            }
            basis = new int[m];
            List<String> notes = new ArrayList<>();
            for (int i = 0; i < m; i++) {
                SimplexRevisadoSolver.Constraint constraint = constraints.get(i);
                double[] coefficients = constraint.getCoefficients();
                flipped[i] = constraint.getRhs() < 0;
                Fraction sign = Fraction.of(flipped[i] ? -1 : 1);
                for (int j = 0; j < n; j++) {
                    columns.get(j)[i] = Fraction.of(coefficients[j]).multiply(sign);
                }
                b[i] = Fraction.of(constraint.getRhs()).multiply(sign);
                SimplexRevisadoSolver.Relation relation = constraint.getRelation();
                if (flipped[i]) {
                    relation = relation == SimplexRevisadoSolver.Relation.LESS_OR_EQUAL
                            ? SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL
                            : relation == SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL
                                    ? SimplexRevisadoSolver.Relation.LESS_OR_EQUAL : relation;
                    notes.add("Restricción " + (i + 1) + ": el lado derecho es negativo; se multiplica por −1 "
                            + "(la desigualdad se invierte) para que quede b ≥ 0.");
                }
                normalizedRelation[i] = relation;
                if (relation == SimplexRevisadoSolver.Relation.LESS_OR_EQUAL) {
                    basis[i] = addColumn("s" + (i + 1), i, 1, false);
                    notes.add("Restricción " + (i + 1) + " (≤): se suma la holgura s" + (i + 1)
                            + " ≥ 0, que será la variable básica inicial.");
                } else if (relation == SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL) {
                    addColumn("e" + (i + 1), i, -1, false);
                    basis[i] = addColumn("a" + (i + 1), i, 1, true);
                    notes.add("Restricción " + (i + 1) + " (≥): se resta el exceso e" + (i + 1)
                            + " ≥ 0 y se suma la artificial a" + (i + 1) + " ≥ 0 para tener una base inicial.");
                    hasArtificial = true;
                } else {
                    basis[i] = addColumn("a" + (i + 1), i, 1, true);
                    notes.add("Restricción " + (i + 1) + " (=): se suma la artificial a" + (i + 1)
                            + " ≥ 0 para tener una base inicial.");
                    hasArtificial = true;
                }
            }
            for (Fraction[] column : columns) {
                for (int i = 0; i < m; i++) {
                    if (column[i] == null) {
                        column[i] = Fraction.ZERO;
                    }
                }
            }
            binv = identity(m);

            StringBuilder html = new StringBuilder();
            html.append("<h2>Forma estándar</h2>");
            StringBuilder modelBlock = new StringBuilder("<h3>Modelo original</h3><p>")
                    .append(maximize ? "Max" : "Min").append(" Z = ")
                    .append(linear(originalCost, names.subList(0, n))).append("<br>s.a.<br>");
            for (int i = 0; i < m; i++) {
                SimplexRevisadoSolver.Constraint constraint = constraints.get(i);
                Fraction[] row = new Fraction[n];
                for (int j = 0; j < n; j++) {
                    row[j] = Fraction.of(constraint.getCoefficients()[j]);
                }
                modelBlock.append("&nbsp;&nbsp;(").append(i + 1).append(") ")
                        .append(linear(row, names.subList(0, n)))
                        .append(" ").append(symbol(constraint.getRelation())).append(" ")
                        .append(Fraction.of(constraint.getRhs())).append("<br>");
            }
            modelBlock.append("&nbsp;&nbsp;x ≥ 0</p>");

            modelBlock.append("<h3>Transformaciones</h3><ul>");
            if (!maximize) {
                modelBlock.append("<li>Minimización: se resuelve Max Z' = −Z, es decir, Z' = ")
                        .append(linear(negate(originalCost), names.subList(0, n)))
                        .append(". Al final Z = −Z'.</li>");
            }
            for (String note : notes) {
                modelBlock.append("<li>").append(note).append("</li>");
            }
            modelBlock.append("</ul>");

            StringBuilder standardBlock = new StringBuilder("<h3>Sistema en forma estándar</h3>"
                    + "<p>(Todas las variables ≥ 0)</p><p>");
            for (int i = 0; i < m; i++) {
                Fraction[] row = new Fraction[columns.size()];
                for (int j = 0; j < row.length; j++) {
                    row[j] = columns.get(j)[i];
                }
                standardBlock.append("(").append(i + 1).append(") ").append(linear(row, names)).append(" = ")
                        .append(b[i]).append("<br>");
            }
            standardBlock.append("</p>");
            html.append(twoColumn(modelBlock.toString(), standardBlock.toString()));

            html.append("<h3>Matriz [A | b]</h3>");
            Object[][] cells = new Object[m][columns.size() + 1];
            String[] rowHeads = new String[m];
            for (int i = 0; i < m; i++) {
                rowHeads[i] = "(" + (i + 1) + ")";
                for (int j = 0; j < columns.size(); j++) {
                    cells[i][j] = columns.get(j)[i].toString();
                }
                cells[i][columns.size()] = b[i].toString();
            }
            List<String> heads = new ArrayList<>(names);
            heads.add("b");
            html.append(table("", heads, rowHeads, cells));

            StringBuilder basisBlock = new StringBuilder("<p><b>Base inicial:</b> ")
                    .append(basisNames()).append(" (B = I, B⁻¹ = I).</p>");
            StringBuilder methodBlock = new StringBuilder();
            if (hasArtificial) {
                methodBlock.append("<p><b>Método:</b> simplex revisado de dos fases (equivale a la Gran M con M → ∞). "
                        + "<b>Fase I</b>: se maximiza W = −(suma de artificiales); si el máximo es 0 hay solución "
                        + "factible. <b>Fase II</b>: se optimiza el objetivo real partiendo de esa base.</p>");
            } else {
                methodBlock.append("<p><b>Método:</b> simplex revisado. No hacen falta artificiales: la base inicial "
                        + "son las holguras y se pasa directo a optimizar.</p>");
            }
            methodBlock.append("<p><i>Reglas: entra la primera variable con costo reducido c<sub>j</sub> − z<sub>j</sub> "
                    + "&gt; 0; sale la de razón mínima x<sub>B</sub>/d (solo filas con d &gt; 0), con desempate por "
                    + "menor índice (regla de Bland, evita ciclos).</i></p>");
            html.append(twoColumn(basisBlock.toString(), methodBlock.toString()));
            report.pages.add(new Page("Forma estándar", html.toString()));
        }

        private int addColumn(String name, int row, int value, boolean isArtificial) {
            Fraction[] column = new Fraction[m];
            for (int i = 0; i < m; i++) {
                column[i] = Fraction.ZERO;
            }
            column[row] = Fraction.of(value);
            names.add(name);
            columns.add(column);
            artificial.add(isArtificial);
            return columns.size() - 1;
        }

        private Fraction[] phaseTwoCost() {
            Fraction[] cost = new Fraction[columns.size()];
            for (int j = 0; j < cost.length; j++) {
                cost[j] = j < n ? (maximize ? originalCost[j] : originalCost[j].negate()) : Fraction.ZERO;
            }
            return cost;
        }

        // ---------- Iteraciones ----------

        /** Ejecuta una fase. Devuelve false si el problema resulta no acotado. */
        private boolean runPhase(String label, Fraction[] cost, boolean phaseTwo) {
            int iteration = 0;
            while (true) {
                Fraction[] xB = multiply(binv, b);
                Fraction[] y = new Fraction[m];
                for (int i = 0; i < m; i++) {
                    y[i] = Fraction.ZERO;
                    for (int r = 0; r < m; r++) {
                        y[i] = y[i].add(cost[basis[r]].multiply(binv[r][i]));
                    }
                }
                boolean[] isBasic = new boolean[columns.size()];
                for (int index : basis) {
                    isBasic[index] = true;
                }
                Fraction[] reduced = new Fraction[columns.size()];
                Fraction[] zValue = new Fraction[columns.size()];
                for (int j = 0; j < reduced.length; j++) {
                    zValue[j] = dot(y, columns.get(j));
                    reduced[j] = cost[j].subtract(zValue[j]);
                }
                int entering = -1;
                for (int j = 0; j < reduced.length; j++) {
                    boolean eligible = !isBasic[j] && !(phaseTwo && artificial.get(j));
                    if (eligible && reduced[j].signum() > 0) {
                        entering = j;
                        break;
                    }
                }

                String title = label + " · Iteración " + iteration;
                StringBuilder html = new StringBuilder("<h2>" + title + "</h2>");
                appendState(html, cost, xB, y, reduced, zValue, isBasic, phaseTwo, entering, label);

                if (entering < 0) {
                    html.append("<h3>Decisión: óptimo de ").append(label).append("</h3><p>Ninguna variable "
                            + "no básica tiene c<sub>j</sub> − z<sub>j</sub> &gt; 0, así que no se puede mejorar "
                            + "el objetivo: <b>la base actual es óptima</b>.</p>");
                    report.pages.add(new Page(title + " (óptimo)", html.toString()));
                    return true;
                }

                Fraction[] d = multiply(binv, columns.get(entering));
                int leaving = -1;
                Fraction minimum = null;
                for (int i = 0; i < m; i++) {
                    if (d[i].signum() <= 0) {
                        continue;
                    }
                    Fraction ratio = xB[i].divide(d[i]);
                    int comparison = minimum == null ? -1 : ratio.compareTo(minimum);
                    if (comparison < 0 || (comparison == 0 && basis[i] < basis[leaving])) {
                        minimum = ratio;
                        leaving = i;
                    }
                }

                StringBuilder enteringBlock = new StringBuilder("<h3>Variable que entra: ")
                        .append(names.get(entering)).append("</h3>");
                List<String> candidates = new ArrayList<>();
                for (int j = 0; j < reduced.length; j++) {
                    boolean eligible = !isBasic[j] && !(phaseTwo && artificial.get(j));
                    if (eligible && reduced[j].signum() > 0) {
                        candidates.add(names.get(j) + " (" + reduced[j] + ")");
                    }
                }
                enteringBlock.append("<p>Candidatas con c<sub>j</sub> − z<sub>j</sub> &gt; 0: ")
                        .append(String.join(", ", candidates)).append(". Entra <b>").append(names.get(entering))
                        .append("</b> por ser la de menor índice (regla de Bland); al aumentarla, el objetivo "
                                + "mejora ").append(reduced[entering]).append(" por unidad.</p>");

                StringBuilder ratioBlock = new StringBuilder("<h3>Prueba de la razón mínima</h3><p>d = B⁻¹·a<sub>")
                        .append(names.get(entering))
                        .append("</sub>. Solo se consideran filas con d &gt; 0; θ = x<sub>B</sub> / d.</p>");
                Object[][] ratioCells = new Object[m][4];
                String[] ratioRows = new String[m];
                for (int i = 0; i < m; i++) {
                    ratioRows[i] = "fila " + (i + 1);
                    boolean chosen = i == leaving;
                    ratioCells[i][0] = names.get(basis[i]);
                    ratioCells[i][1] = xB[i].toString();
                    ratioCells[i][2] = d[i].toString();
                    String ratioText = d[i].signum() > 0 ? xB[i].divide(d[i]).toString() : "— (d ≤ 0)";
                    ratioCells[i][3] = chosen ? new Hl(ratioText) : ratioText;
                }
                ratioBlock.append(table("", List.of("Básica", "x<sub>B</sub>", "d", "θ = x<sub>B</sub>/d"),
                        ratioRows, ratioCells));
                html.append(twoColumn(enteringBlock.toString(), ratioBlock.toString()));

                if (leaving < 0) {
                    StringBuilder conclusionBlock = new StringBuilder(
                            "<h3>Decisión: problema no acotado</h3><p>Todos los d ≤ 0: ninguna variable "
                                    + "básica se anula al aumentar ")
                            .append(names.get(entering)).append(", de modo que ")
                            .append(names.get(entering)).append(" puede crecer sin límite y el objetivo mejora sin "
                                    + "cota. <b>La solución no está acotada.</b></p>");
                    unboundedFrom = originalValues(xB, null, null);
                    unboundedDirection = direction(d, entering);
                    String growthBlock = "<h3>Dirección factible</h3><p>Dirección de crecimiento (x1..xn): "
                            + vector(unboundedDirection) + ", partiendo de x = " + vector(unboundedFrom) + ".</p>";
                    html.append(twoColumn(conclusionBlock.toString(), growthBlock));
                    report.pages.add(new Page(title + " (no acotado)", html.toString()));
                    return false;
                }

                String leavingName = names.get(basis[leaving]);
                int ties = 0;
                for (int i = 0; i < m; i++) {
                    if (d[i].signum() > 0 && xB[i].divide(d[i]).compareTo(minimum) == 0) {
                        ties++;
                    }
                }
                StringBuilder leavingBlock = new StringBuilder("<h3>Variable que sale: ")
                        .append(leavingName).append("</h3><p>La razón mínima es θ = ")
                        .append(minimum).append(" en la fila ").append(leaving + 1).append(", donde está la básica <b>")
                        .append(leavingName).append("</b>; es la primera variable básica que llega a 0 al aumentar ")
                        .append(names.get(entering)).append(".");
                if (ties > 1) {
                    leavingBlock.append(" Hay empate de razones; se elige la de menor índice (Bland).");
                }
                if (minimum.isZero()) {
                    leavingBlock.append(" <b>θ = 0: iteración degenerada</b> (cambia la base, pero no la solución ni Z).");
                }
                leavingBlock.append("</p>");
                StringBuilder pivotBlock = new StringBuilder("<h3>Pivote</h3><p>Elemento pivote = d<sub>")
                        .append(leaving + 1).append("</sub> = <b>")
                        .append(d[leaving]).append("</b> (fila ").append(leaving + 1).append(", columna ")
                        .append(names.get(entering)).append("). Nueva base: ");
                int[] next = basis.clone();
                next[leaving] = entering;
                StringBuilder nextNames = new StringBuilder();
                for (int i = 0; i < m; i++) {
                    nextNames.append(i == 0 ? "" : ", ").append(names.get(next[i]));
                }
                pivotBlock.append("{").append(nextNames).append("}. Se actualiza B⁻¹ dividiendo la fila del pivote entre ")
                        .append(d[leaving]).append(" y anulando d en las demás filas.</p>");
                html.append(twoColumn(leavingBlock.toString(), pivotBlock.toString()));
                report.pages.add(new Page(title, html.toString()));

                pivot(leaving, entering, d);
                report.iterations++;
                iteration++;
            }
        }

        private void appendState(StringBuilder html, Fraction[] cost, Fraction[] xB, Fraction[] y,
                Fraction[] reduced, Fraction[] zValue, boolean[] isBasic, boolean phaseTwo, int entering,
                String label) {
            StringBuilder baseBlock = new StringBuilder("<h3>1. Base actual</h3><p>Variables básicas: ")
                    .append(basisNames()).append(".</p>");
            String[] rowHeads = new String[m];
            for (int i = 0; i < m; i++) {
                rowHeads[i] = names.get(basis[i]);
            }
            List<String> invHeads = new ArrayList<>();
            for (int i = 0; i < m; i++) {
                invHeads.add("col " + (i + 1));
            }
            Object[][] invCells = new Object[m][m];
            for (int i = 0; i < m; i++) {
                for (int j = 0; j < m; j++) {
                    invCells[i][j] = binv[i][j].toString();
                }
            }
            baseBlock.append("<p>B⁻¹</p>").append(table("", invHeads, rowHeads, invCells));
            Object[][] valueCells = new Object[m][1];
            for (int i = 0; i < m; i++) {
                valueCells[i][0] = xB[i].toString();
            }
            baseBlock.append("<p>Valores de las básicas: x<sub>B</sub> = B⁻¹·b</p>")
                    .append(table("", List.of("x<sub>B</sub>"), rowHeads, valueCells));

            Fraction objectiveValue = Fraction.ZERO;
            for (int i = 0; i < m; i++) {
                objectiveValue = objectiveValue.add(cost[basis[i]].multiply(xB[i]));
            }
            if (phaseTwo) {
                baseBlock.append("<p>Valor actual: ").append(maximize ? "Z" : "Z'").append(" = ").append(objectiveValue)
                        .append(maximize ? "" : "  (Z = " + objectiveValue.negate() + ")").append("</p>");
            } else {
                baseBlock.append("<p>Valor actual de W = −(suma de artificiales) = ")
                        .append(objectiveValue).append("</p>");
            }

            StringBuilder costsBlock = new StringBuilder("<h3>2. Multiplicadores y costos reducidos</h3>"
                    + "<p>y = c<sub>B</sub>·B⁻¹ = ")
                    .append(vector(y)).append("</p>");
            List<String> costHeads = List.of("c<sub>j</sub>", "z<sub>j</sub> = y·a<sub>j</sub>",
                    "c<sub>j</sub> − z<sub>j</sub>", "Estado");
            Object[][] costCells = new Object[columns.size()][4];
            String[] costRows = new String[columns.size()];
            for (int j = 0; j < columns.size(); j++) {
                costRows[j] = names.get(j);
                costCells[j][0] = cost[j].toString();
                costCells[j][1] = zValue[j].toString();
                String text = reduced[j].toString();
                costCells[j][2] = j == entering ? new Hl(text) : text;
                costCells[j][3] = isBasic[j] ? "básica" : (phaseTwo && artificial.get(j)) ? "excluida (artificial)"
                        : reduced[j].signum() > 0 ? "mejora (&gt; 0)" : "no mejora";
            }
            costsBlock.append(table("", costHeads, costRows, costCells));
            html.append(twoColumn(baseBlock.toString(), costsBlock.toString()));

            html.append("<h3>3. Tablero equivalente</h3><p>Fila i = B⁻¹·[A | b]; última fila = c<sub>j</sub> − z<sub>j</sub> "
                    + "y el valor del objetivo.</p>");
            List<String> tableauHeads = new ArrayList<>(names);
            tableauHeads.add("b");
            Object[][] tableau = new Object[m + 1][columns.size() + 1];
            String[] tableauRows = new String[m + 1];
            for (int i = 0; i < m; i++) {
                tableauRows[i] = names.get(basis[i]);
            }
            tableauRows[m] = phaseTwo ? "c − z" : "c − z (W)";
            for (int j = 0; j < columns.size(); j++) {
                Fraction[] column = multiply(binv, columns.get(j));
                for (int i = 0; i < m; i++) {
                    tableau[i][j] = column[i].toString();
                }
                tableau[m][j] = j == entering ? new Hl(reduced[j].toString()) : reduced[j].toString();
            }
            for (int i = 0; i < m; i++) {
                tableau[i][columns.size()] = xB[i].toString();
            }
            tableau[m][columns.size()] = objectiveValue.toString();
            html.append(table("Base", tableauHeads, tableauRows, tableau));
        }

        private void pivot(int row, int column, Fraction[] d) {
            Fraction pivotValue = d[row];
            for (int j = 0; j < m; j++) {
                binv[row][j] = binv[row][j].divide(pivotValue);
            }
            for (int i = 0; i < m; i++) {
                if (i != row && !d[i].isZero()) {
                    for (int j = 0; j < m; j++) {
                        binv[i][j] = binv[i][j].subtract(d[i].multiply(binv[row][j]));
                    }
                }
            }
            basis[row] = column;
        }

        // ---------- Transición de fase ----------

        private void transitionToPhaseTwo() {
            StringBuilder html = new StringBuilder("<h2>Fin de la Fase I</h2><p>El máximo de W es 0: todas las "
                    + "artificiales valen 0, por lo tanto <b>el problema tiene solución factible</b>.</p>");
            boolean any = false;
            for (int row = 0; row < m; row++) {
                if (!artificial.get(basis[row])) {
                    continue;
                }
                any = true;
                String name = names.get(basis[row]);
                int target = -1;
                Fraction alpha = Fraction.ZERO;
                for (int j = 0; j < columns.size() && target < 0; j++) {
                    boolean isBasic = false;
                    for (int index : basis) {
                        isBasic |= index == j;
                    }
                    if (artificial.get(j) || isBasic) {
                        continue;
                    }
                    Fraction value = dot(binv[row], columns.get(j));
                    if (!value.isZero()) {
                        target = j;
                        alpha = value;
                    }
                }
                if (target >= 0) {
                    Fraction[] d = multiply(binv, columns.get(target));
                    html.append("<p>La artificial <b>").append(name).append("</b> sigue en la base con valor 0 "
                            + "(fila ").append(row + 1).append("). Se saca con un pivote degenerado sobre ")
                            .append(names.get(target)).append(" (elemento ").append(alpha).append("); Z no cambia.</p>");
                    pivot(row, target, d);
                    report.iterations++;
                } else {
                    html.append("<p>La artificial <b>").append(name).append("</b> sigue en la base con valor 0 y "
                            + "su fila no tiene coeficientes en las demás variables: la restricción ")
                            .append(row + 1).append(" es <b>redundante</b> (combinación de las otras). Se deja en 0 "
                                    + "y no puede volver a crecer.</p>");
                }
            }
            if (!any) {
                html.append("<p>Ninguna artificial quedó en la base.</p>");
            }
            html.append("<p>Fase II: se descartan las columnas artificiales y se optimiza el objetivo real")
                    .append(maximize ? "" : " (Max Z' = −Z)").append(" desde esta base factible: ")
                    .append(basisNames()).append(".</p>");
            report.pages.add(new Page("Transición Fase I → II", html.toString()));
        }

        // ---------- Resultados ----------

        private Report finishInfeasible(Fraction sumArtificial, Fraction[] xB) {
            StringBuilder html = new StringBuilder("<h2>Resultado: problema infactible</h2>");
            StringBuilder explanation = new StringBuilder("<h3>Conclusión</h3><p>La Fase I terminó con W = −")
                    .append(sumArtificial).append(" &lt; 0: no se pudo "
                    + "anular la suma de artificiales.</p>");
            StringBuilder artificialValues = new StringBuilder("<h3>Variables artificiales positivas</h3><ul>");
            for (int i = 0; i < m; i++) {
                if (artificial.get(basis[i]) && xB[i].signum() > 0) {
                    artificialValues.append("<li>").append(names.get(basis[i])).append(" = ")
                            .append(xB[i]).append("</li>");
                }
            }
            artificialValues.append("</ul>");
            explanation.append("<p><b>El modelo no tiene solución factible</b>: las restricciones son "
                    + "contradictorias entre sí.</p>");
            html.append(twoColumn(explanation.toString(), artificialValues.toString()));
            report.pages.add(new Page("Resultado", html.toString()));
            report.status = Status.INFEASIBLE;
            return report;
        }

        private Report finishUnbounded() {
            StringBuilder html = new StringBuilder("<h2>Resultado: solución no acotada</h2>");
            String explanation = "<h3>Conclusión</h3><p>Existe una dirección de crecimiento sin límite que mejora "
                    + "el objetivo y mantiene "
                    + "la factibilidad. <b>La función objetivo no está acotada</b>, por lo tanto no existe un "
                    + "óptimo finito.</p>";
            String direction = "<h3>Dirección factible</h3>";
            if (unboundedDirection != null) {
                direction += "<p>Punto de partida: x = " + vector(unboundedFrom)
                        + "<br>Dirección: Δx = " + vector(unboundedDirection)
                        + "<br>Puntos factibles: x + t·Δx, t ≥ 0.</p>";
            }
            html.append(twoColumn(explanation, direction));
            report.pages.add(new Page("Resultado", html.toString()));
            report.status = Status.UNBOUNDED;
            return report;
        }

        private Report finishOptimal() {
            Fraction[] xB = multiply(binv, b);
            Fraction[] x = originalValues(xB, null, null);
            Fraction z = Fraction.ZERO;
            for (int j = 0; j < n; j++) {
                z = z.add(originalCost[j].multiply(x[j]));
            }
            Fraction[] slacks = new Fraction[m];
            for (int i = 0; i < m; i++) {
                SimplexRevisadoSolver.Constraint constraint = constraints.get(i);
                Fraction activity = Fraction.ZERO;
                double[] coefficients = constraint.getCoefficients();
                for (int j = 0; j < n; j++) {
                    activity = activity.add(Fraction.of(coefficients[j]).multiply(x[j]));
                }
                Fraction rhs = Fraction.of(constraint.getRhs());
                slacks[i] = constraint.getRelation() == SimplexRevisadoSolver.Relation.LESS_OR_EQUAL
                        ? rhs.subtract(activity)
                        : constraint.getRelation() == SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL
                                ? activity.subtract(rhs) : Fraction.ZERO;
            }
            List<String> zeroBasics = new ArrayList<>();
            for (int i = 0; i < m; i++) {
                if (xB[i].isZero() && !artificial.get(basis[i])) {
                    zeroBasics.add(names.get(basis[i]));
                }
            }
            report.degenerate = !zeroBasics.isEmpty();
            findAlternativeOptimum(xB, x);

            StringBuilder html = new StringBuilder("<h2>Resultado: solución óptima</h2>");
            String[] variableRows = new String[n];
            Object[][] variableCells = new Object[n][1];
            for (int j = 0; j < n; j++) {
                variableRows[j] = names.get(j);
                variableCells[j][0] = x[j].toStringWithDecimal();
            }
            String variableTable = table("Variable", List.of("Valor"), variableRows, variableCells);
            String[] slackRows = new String[m];
            Object[][] slackCells = new Object[m][2];
            for (int i = 0; i < m; i++) {
                SimplexRevisadoSolver.Relation relation = constraints.get(i).getRelation();
                slackRows[i] = "Restricción " + (i + 1);
                slackCells[i][0] = relation == SimplexRevisadoSolver.Relation.LESS_OR_EQUAL ? "holgura"
                        : relation == SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL ? "exceso" : "igualdad";
                slackCells[i][1] = slacks[i].toStringWithDecimal()
                        + (slacks[i].isZero() && relation != SimplexRevisadoSolver.Relation.EQUAL ? " (activa)" : "");
            }
            String slackTable = table("", List.of("Tipo", "Valor"), slackRows, slackCells);
            html.append("<table width='100%' border='0' cellspacing='0' cellpadding='10'><tr>"
                    + "<td align='center' bgcolor='#E8F2FD'><h2>Z = ")
                    .append(z.toStringWithDecimal()).append("</h2></td></tr></table>");
            html.append(twoColumn("<h3>Variables óptimas</h3>" + variableTable,
                    "<h3>Holguras y excesos</h3>" + slackTable));

            if (report.degenerate) {
                html.append("<h3>Degeneración</h3><p>La solución es <b>degenerada</b>: la variable básica ")
                        .append(String.join(", ", zeroBasics)).append(" vale 0 en el óptimo (más restricciones "
                                + "activas que variables independientes).</p>");
            }
            if (report.unboundedOptimalSet) {
                html.append("<h3>Óptimos múltiples</h3><p>Hay <b>soluciones óptimas múltiples</b>: existe un "
                        + "rayo de puntos óptimos (conjunto óptimo no acotado) con el mismo Z.</p>");
            } else if (report.multipleOptima) {
                html.append("<h3>Óptimos múltiples</h3><p>Hay <b>soluciones óptimas múltiples</b>: una variable no "
                        + "básica tiene costo reducido 0, y al hacerla entrar se llega a otro vértice óptimo con "
                        + "el mismo Z = ").append(z).append(".</p><p>Vértice A = ").append(vector(x))
                        .append("<br>Vértice B = ").append(vector(report.alternativeVertex))
                        .append("<br>Todos los puntos λ·A + (1 − λ)·B con 0 ≤ λ ≤ 1 son óptimos.</p>");
            }
            report.pages.add(new Page("Resultado", html.toString()));
            report.status = Status.OPTIMAL;
            report.variables = x;
            report.objective = z;
            report.slacks = slacks;
            return report;
        }

        /** Busca otro vértice óptimo haciendo entrar una no básica con costo reducido cero. */
        private void findAlternativeOptimum(Fraction[] xB, Fraction[] x) {
            Fraction[] cost = phaseTwoCost();
            Fraction[] y = new Fraction[m];
            for (int i = 0; i < m; i++) {
                y[i] = Fraction.ZERO;
                for (int r = 0; r < m; r++) {
                    y[i] = y[i].add(cost[basis[r]].multiply(binv[r][i]));
                }
            }
            boolean[] isBasic = new boolean[columns.size()];
            for (int index : basis) {
                isBasic[index] = true;
            }
            for (int j = 0; j < columns.size(); j++) {
                if (isBasic[j] || artificial.get(j) || !cost[j].subtract(dot(y, columns.get(j))).isZero()) {
                    continue;
                }
                Fraction[] d = multiply(binv, columns.get(j));
                int leaving = -1;
                Fraction minimum = null;
                for (int i = 0; i < m; i++) {
                    if (d[i].signum() > 0) {
                        Fraction ratio = xB[i].divide(d[i]);
                        if (minimum == null || ratio.compareTo(minimum) < 0) {
                            minimum = ratio;
                            leaving = i;
                        }
                    }
                }
                if (leaving < 0) {
                    report.multipleOptima = true;
                    report.unboundedOptimalSet = true;
                    return;
                }
                if (minimum.isZero()) {
                    continue;
                }
                Fraction[] alternative = originalValues(xB, d, minimum);
                alternative = adjust(alternative, j, minimum);
                if (!java.util.Arrays.equals(alternative, x)) {
                    report.multipleOptima = true;
                    report.alternativeVertex = alternative;
                    return;
                }
            }
        }

        /** Si la variable entrante es una de decisión, su valor es θ. */
        private Fraction[] adjust(Fraction[] values, int entering, Fraction theta) {
            if (entering < n) {
                values[entering] = theta;
            }
            return values;
        }

        /** Valores de x1..xn dado xB, aplicando opcionalmente un movimiento xB − θ·d. */
        private Fraction[] originalValues(Fraction[] xB, Fraction[] d, Fraction theta) {
            Fraction[] x = new Fraction[n];
            for (int j = 0; j < n; j++) {
                x[j] = Fraction.ZERO;
            }
            for (int i = 0; i < m; i++) {
                if (basis[i] < n) {
                    Fraction value = xB[i];
                    if (d != null) {
                        value = value.subtract(theta.multiply(d[i]));
                    }
                    x[basis[i]] = value;
                }
            }
            return x;
        }

        private Fraction[] direction(Fraction[] d, int entering) {
            Fraction[] direction = new Fraction[n];
            for (int j = 0; j < n; j++) {
                direction[j] = Fraction.ZERO;
            }
            if (entering < n) {
                direction[entering] = Fraction.ONE;
            }
            for (int i = 0; i < m; i++) {
                if (basis[i] < n) {
                    direction[basis[i]] = d[i].negate();
                }
            }
            return direction;
        }

        // ---------- Utilidades de texto ----------

        private String basisNames() {
            StringBuilder text = new StringBuilder("{");
            for (int i = 0; i < m; i++) {
                text.append(i == 0 ? "" : ", ").append(names.get(basis[i]));
            }
            return text.append("}").toString();
        }

        private static String symbol(SimplexRevisadoSolver.Relation relation) {
            return relation == SimplexRevisadoSolver.Relation.LESS_OR_EQUAL ? "≤"
                    : relation == SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL ? "≥" : "=";
        }

        private static String vector(Fraction[] values) {
            StringBuilder text = new StringBuilder("(");
            for (int i = 0; i < values.length; i++) {
                text.append(i == 0 ? "" : ", ").append(values[i]);
            }
            return text.append(")").toString();
        }

        private static String linear(Fraction[] coefficients, List<String> variableNames) {
            StringBuilder text = new StringBuilder();
            for (int j = 0; j < coefficients.length; j++) {
                Fraction c = coefficients[j];
                if (c.isZero()) {
                    continue;
                }
                boolean negative = c.signum() < 0;
                Fraction magnitude = negative ? c.negate() : c;
                if (text.length() > 0) {
                    text.append(negative ? " − " : " + ");
                } else if (negative) {
                    text.append("−");
                }
                text.append(magnitude.equals(Fraction.ONE) ? "" : magnitude.toString()).append(variableNames.get(j));
            }
            return text.length() == 0 ? "0" : text.toString();
        }

        private static String table(String corner, List<String> columnHeads, String[] rowHeads, Object[][] cells) {
            StringBuilder html = new StringBuilder(
                    "<table align=\"center\" border=\"1\" cellspacing=\"0\" cellpadding=\"4\">");
            html.append("<tr bgcolor=\"#E8F2FD\"><th>").append(corner).append("</th>");
            for (String head : columnHeads) {
                html.append("<th>").append(head).append("</th>");
            }
            html.append("</tr>");
            for (int i = 0; i < cells.length; i++) {
                html.append("<tr><td bgcolor=\"#E8F2FD\"><b>").append(rowHeads[i]).append("</b></td>");
                for (Object cell : cells[i]) {
                    if (cell instanceof Hl) {
                        html.append("<td align=\"center\" bgcolor=\"#FFE9A8\"><b>").append(((Hl) cell).text)
                                .append("</b></td>");
                    } else {
                        html.append("<td align=\"center\">").append(cell).append("</td>");
                    }
                }
                html.append("</tr>");
            }
            return html.append("</table>").toString();
        }

        private static String twoColumn(String left, String right) {
            return "<table width='100%' border='0' cellspacing='8' cellpadding='8'><tr>"
                    + "<td width='50%' valign='top' bgcolor='#F4F8FC'>" + left + "</td>"
                    + "<td width='50%' valign='top' bgcolor='#F4F8FC'>" + right + "</td>"
                    + "</tr></table>";
        }

        private static Fraction[][] identity(int size) {
            Fraction[][] matrix = new Fraction[size][size];
            for (int i = 0; i < size; i++) {
                for (int j = 0; j < size; j++) {
                    matrix[i][j] = i == j ? Fraction.ONE : Fraction.ZERO;
                }
            }
            return matrix;
        }

        private static Fraction[] negate(Fraction[] values) {
            Fraction[] result = new Fraction[values.length];
            for (int i = 0; i < values.length; i++) {
                result[i] = values[i].negate();
            }
            return result;
        }

        private static Fraction[] multiply(Fraction[][] matrix, Fraction[] vector) {
            Fraction[] result = new Fraction[matrix.length];
            for (int i = 0; i < matrix.length; i++) {
                result[i] = dot(matrix[i], vector);
            }
            return result;
        }

        private static Fraction dot(Fraction[] left, Fraction[] right) {
            Fraction sum = Fraction.ZERO;
            for (int i = 0; i < left.length; i++) {
                if (!left[i].isZero() && !right[i].isZero()) {
                    sum = sum.add(left[i].multiply(right[i]));
                }
            }
            return sum;
        }
    }
}
