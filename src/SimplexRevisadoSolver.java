import java.util.ArrayList;
import java.util.List;

public final class SimplexRevisadoSolver {
    private static final double EPSILON = 1e-9;
    private static final double FEASIBILITY_EPSILON = 1e-7;
    private static final int MAX_ITERATIONS = 10000;

    public enum Relation {
        LESS_OR_EQUAL,
        GREATER_OR_EQUAL,
        EQUAL
    }

    public enum Status {
        OPTIMAL,
        INFEASIBLE,
        UNBOUNDED
    }

    public static final class Constraint {
        private final double[] coefficients;
        private final Relation relation;
        private final double rhs;

        /** Crea una restricción y conserva una copia de sus coeficientes. */
        public Constraint(double[] coefficients, Relation relation, double rhs) {
            if (coefficients == null) {
                throw new IllegalArgumentException("Los coeficientes de la restricción no pueden ser nulos.");
            }
            this.coefficients = coefficients.clone();
            this.relation = relation;
            this.rhs = rhs;
        }

        /** Devuelve una copia de los coeficientes de las variables. */
        public double[] getCoefficients() {
            return coefficients.clone();
        }

        /** Devuelve el operador de la restricción: <=, >= o =. */
        public Relation getRelation() {
            return relation;
        }

        /** Devuelve el lado derecho de la restricción. */
        public double getRhs() {
            return rhs;
        }
    }

    public static final class Result {
        private final Status status;
        private final double[] variableValues;
        private final double[] constraintSlacks;
        private final double objectiveValue;
        private final boolean multipleOptima;
        private final boolean degenerate;
        private final Sensitivity sensitivity;

        /** Construye internamente el resultado completo del problema resuelto. */
        private Result(Status status, double[] variableValues, double[] constraintSlacks,
                double objectiveValue, boolean multipleOptima, boolean degenerate, Sensitivity sensitivity) {
            this.status = status;
            this.variableValues = variableValues;
            this.constraintSlacks = constraintSlacks;
            this.objectiveValue = objectiveValue;
            this.multipleOptima = multipleOptima;
            this.degenerate = degenerate;
            this.sensitivity = sensitivity;
        }

        /** Indica si la solución es óptima, infactible o no acotada. */
        public Status getStatus() {
            return status;
        }

        /** Devuelve los valores óptimos de las variables de decisión. */
        public double[] getVariableValues() {
            return variableValues.clone();
        }

        /** Devuelve las holguras o excesos calculados para cada restricción. */
        public double[] getConstraintSlacks() {
            return constraintSlacks.clone();
        }

        /** Devuelve el valor obtenido al evaluar la función objetivo. */
        public double getObjectiveValue() {
            return objectiveValue;
        }

        /** Indica si el problema admite soluciones óptimas alternativas. */
        public boolean hasMultipleOptima() {
            return multipleOptima;
        }

        /** Indica si la solución óptima presenta una variable básica igual a cero. */
        public boolean isDegenerate() {
            return degenerate;
        }

        /** Devuelve la información de análisis de sensibilidad. */
        public Sensitivity getSensitivity() {
            return sensitivity;
        }
    }

    public static final class Sensitivity {
        private final boolean available;
        private final String message;
        private final double[] shadowPrices;
        private final double[] reducedCosts;
        private final double[][] objectiveCoefficientRanges;
        private final double[][] rhsRanges;

        /** Construye el reporte de precios sombra, costos reducidos y rangos válidos. */
        private Sensitivity(boolean available, String message, double[] shadowPrices, double[] reducedCosts,
                double[][] objectiveCoefficientRanges, double[][] rhsRanges) {
            this.available = available;
            this.message = message;
            this.shadowPrices = shadowPrices.clone();
            this.reducedCosts = reducedCosts.clone();
            this.objectiveCoefficientRanges = copyRanges(objectiveCoefficientRanges);
            this.rhsRanges = copyRanges(rhsRanges);
        }

        /** Indica si fue posible calcular la sensibilidad de forma confiable. */
        public boolean isAvailable() {
            return available;
        }

        /** Describe cómo interpretar la información de sensibilidad disponible. */
        public String getMessage() {
            return message;
        }

        /** Devuelve los precios sombra asociados a las restricciones. */
        public double[] getShadowPrices() {
            return shadowPrices.clone();
        }

        /** Devuelve el costo reducido de cada variable de decisión. */
        public double[] getReducedCosts() {
            return reducedCosts.clone();
        }

        /** Devuelve los intervalos válidos de los coeficientes objetivo. */
        public double[][] getObjectiveCoefficientRanges() {
            return copyRanges(objectiveCoefficientRanges);
        }

        /** Devuelve los intervalos válidos de los lados derechos. */
        public double[][] getRhsRanges() {
            return copyRanges(rhsRanges);
        }

        /** Realiza una copia profunda de una tabla bidimensional de rangos. */
        private static double[][] copyRanges(double[][] ranges) {
            double[][] copy = new double[ranges.length][];
            for (int row = 0; row < ranges.length; row++) {
                copy[row] = ranges[row].clone();
            }
            return copy;
        }
    }

    /** Impide crear instancias: esta clase se utiliza mediante su API estática. */
    private SimplexRevisadoSolver() {
    }

    /**
     * Resuelve el problema de programación lineal.
     * Normaliza las restricciones, ejecuta las fases I y II del simplex
     * revisado y calcula los resultados y rangos de sensibilidad.
     */
    public static Result solve(double[] objective, boolean maximize, List<Constraint> constraints) {
        validateInput(objective, constraints);
        int variableCount = objective.length;
        int rowCount = constraints.size();

        List<double[]> columns = new ArrayList<>();
        for (int variable = 0; variable < variableCount; variable++) {
            double[] column = new double[rowCount];
            for (int row = 0; row < rowCount; row++) {
                Constraint constraint = constraints.get(row);
                column[row] = (constraint.rhs < 0 ? -1 : 1) * constraint.coefficients[variable];
            }
            columns.add(column);
        }

        double[] rhs = new double[rowCount];
        int[] basis = new int[rowCount];
        List<Boolean> artificialColumns = new ArrayList<>();
        for (int variable = 0; variable < variableCount; variable++) {
            artificialColumns.add(false);
        }

        for (int row = 0; row < rowCount; row++) {
            Constraint constraint = constraints.get(row);
            double sign = constraint.rhs < 0 ? -1 : 1;
            rhs[row] = sign * constraint.rhs;
            Relation relation = sign < 0 ? reverse(constraint.relation) : constraint.relation;

            if (relation == Relation.LESS_OR_EQUAL) {
                basis[row] = addUnitColumn(columns, artificialColumns, row, 1, false);
            } else if (relation == Relation.GREATER_OR_EQUAL) {
                addUnitColumn(columns, artificialColumns, row, -1, false);
                basis[row] = addUnitColumn(columns, artificialColumns, row, 1, true);
            } else {
                basis[row] = addUnitColumn(columns, artificialColumns, row, 1, true);
            }
        }

        boolean[] artificial = new boolean[artificialColumns.size()];
        for (int column = 0; column < artificial.length; column++) {
            artificial[column] = artificialColumns.get(column);
        }

        double[] phaseOneCosts = new double[columns.size()];
        for (int column = 0; column < phaseOneCosts.length; column++) {
            phaseOneCosts[column] = artificial[column] ? -1 : 0;
        }
        Optimization phaseOne = optimize(columns, rhs, basis, phaseOneCosts, artificial, false);
        if (phaseOne.status == Status.UNBOUNDED) {
            throw new IllegalStateException("La primera fase del simplex no debe ser no acotada.");
        }
        if (phaseOne.objectiveValue < -FEASIBILITY_EPSILON) {
            return new Result(Status.INFEASIBLE, new double[variableCount], new double[rowCount],
                    Double.NaN, false, false, null);
        }

        double[] phaseTwoCosts = new double[columns.size()];
        for (int variable = 0; variable < variableCount; variable++) {
            phaseTwoCosts[variable] = maximize ? objective[variable] : -objective[variable];
        }
        int[] phaseTwoBasis = removeArtificialsFromBasis(columns, phaseOne.basis, artificial);
        Optimization phaseTwo = optimize(columns, rhs, phaseTwoBasis, phaseTwoCosts, artificial, true);
        if (phaseTwo.status == Status.UNBOUNDED) {
            return new Result(Status.UNBOUNDED, new double[variableCount], new double[rowCount],
                    Double.NaN, false, false, null);
        }

        double[] values = new double[variableCount];
        for (int row = 0; row < rowCount; row++) {
            int basicColumn = phaseTwo.basis[row];
            if (basicColumn < variableCount) {
                values[basicColumn] = clean(phaseTwo.basicValues[row]);
            }
        }

        double[] slacks = new double[rowCount];
        for (int row = 0; row < rowCount; row++) {
            Constraint constraint = constraints.get(row);
            double activity = dot(constraint.coefficients, values);
            double slack = constraint.relation == Relation.LESS_OR_EQUAL
                    ? constraint.rhs - activity
                    : constraint.relation == Relation.GREATER_OR_EQUAL ? activity - constraint.rhs : 0;
            slacks[row] = clean(slack);
        }

        double objectiveValue = dot(objective, values);
        return new Result(Status.OPTIMAL, values, slacks, clean(objectiveValue),
                phaseTwo.multipleOptima, phaseTwo.degenerate,
                calculateSensitivity(objective, maximize, constraints, columns, phaseTwo, artificial,
                        phaseTwo.degenerate, phaseTwo.multipleOptima));
    }

    /**
     * Al terminar la fase I puede quedar una variable artificial en la base con valor 0. Si su fila tiene
     * algún coeficiente distinto de cero en una variable real, se hace un pivote degenerado para sacarla:
     * así no puede volver a crecer en la fase II y producir un punto infactible. Si la fila no tiene
     * coeficientes (restricción redundante), la artificial se queda en 0 para siempre.
     */
    private static int[] removeArtificialsFromBasis(List<double[]> columns, int[] basis, boolean[] artificial) {
        int[] result = basis.clone();
        int rowCount = result.length;
        for (int row = 0; row < rowCount; row++) {
            if (!artificial[result[row]]) {
                continue;
            }
            boolean[] isBasic = new boolean[columns.size()];
            for (int basicColumn : result) {
                isBasic[basicColumn] = true;
            }
            double[] unit = new double[rowCount];
            unit[row] = 1;
            double[] inverseRow = solveLinearSystem(transpose(basisMatrix(columns, result)), unit);
            int best = -1;
            double bestMagnitude = EPSILON;
            for (int column = 0; column < columns.size(); column++) {
                if (artificial[column] || isBasic[column]) {
                    continue;
                }
                double magnitude = Math.abs(dot(inverseRow, columns.get(column)));
                if (magnitude > bestMagnitude) {
                    bestMagnitude = magnitude;
                    best = column;
                }
            }
            if (best >= 0) {
                result[row] = best;
            }
        }
        return result;
    }

    /**
     * Calcula precios sombra, costos reducidos y rangos de sensibilidad
     * a partir de la base óptima obtenida por el simplex.
     * Si la base conserva una artificial en 0 (restricción redundante), esa fila se omite del cálculo:
     * su precio sombra es 0 y su lado derecho solo puede cambiar de forma consistente con las demás.
     */
    private static Sensitivity calculateSensitivity(double[] objective, boolean maximize,
            List<Constraint> constraints, List<double[]> columns, Optimization optimum, boolean[] artificial,
            boolean degenerate, boolean multipleOptima) {
        int variableCount = objective.length;
        int rowCount = constraints.size();
        double[] shadowPrices = new double[rowCount];
        double[] reducedCosts = new double[variableCount];
        double[][] objectiveRanges = new double[variableCount][2];
        double[][] rhsRanges = new double[rowCount][2];
        double objectiveSign = maximize ? 1 : -1;

        for (double[] range : objectiveRanges) {
            range[0] = Double.NaN;
            range[1] = Double.NaN;
        }
        for (double[] range : rhsRanges) {
            range[0] = Double.NaN;
            range[1] = Double.NaN;
        }

        List<Integer> keptRows = new ArrayList<>();
        List<Integer> redundantRows = new ArrayList<>();
        for (int row = 0; row < rowCount; row++) {
            if (optimum.basis[row] < artificial.length && artificial[optimum.basis[row]]) {
                redundantRows.add(row);
            } else {
                keptRows.add(row);
            }
        }
        int size = keptRows.size();
        if (size == 0) {
            return new Sensitivity(false,
                    "Todas las restricciones son redundantes; no hay base real sobre la cual calcular rangos.",
                    shadowPrices, reducedCosts, objectiveRanges, rhsRanges);
        }
        int[] basisK = new int[size];
        double[] valuesK = new double[size];
        for (int index = 0; index < size; index++) {
            basisK[index] = optimum.basis[keptRows.get(index)];
            valuesK[index] = optimum.basicValues[keptRows.get(index)];
        }
        List<double[]> columnsK = new ArrayList<>();
        for (double[] column : columns) {
            double[] reduced = new double[size];
            for (int index = 0; index < size; index++) {
                reduced[index] = column[keptRows.get(index)];
            }
            columnsK.add(reduced);
        }

        double[] costs = new double[columns.size()];
        for (int variable = 0; variable < variableCount; variable++) {
            costs[variable] = objectiveSign * objective[variable];
        }
        double[][] basis = basisMatrix(columnsK, basisK);
        double[] basicCosts = new double[size];
        for (int index = 0; index < size; index++) {
            basicCosts[index] = costs[basisK[index]];
        }
        double[] dual = solveLinearSystem(transpose(basis), basicCosts);
        double[][] inverse = new double[size][size];
        for (int column = 0; column < size; column++) {
            double[] unit = new double[size];
            unit[column] = 1;
            double[] inverseColumn = solveLinearSystem(basis, unit);
            for (int row = 0; row < size; row++) {
                inverse[row][column] = inverseColumn[row];
            }
        }

        boolean[] isBasic = new boolean[columns.size()];
        int[] basisPosition = new int[variableCount];
        for (int index = 0; index < size; index++) {
            isBasic[basisK[index]] = true;
            if (basisK[index] < variableCount) {
                basisPosition[basisK[index]] = index;
            }
        }

        for (int row : redundantRows) {
            double rhsValue = constraints.get(row).rhs;
            shadowPrices[row] = 0;
            rhsRanges[row][0] = rhsValue;
            rhsRanges[row][1] = rhsValue;
        }
        for (int index = 0; index < size; index++) {
            int row = keptRows.get(index);
            double rhsSign = constraints.get(row).rhs < 0 ? -1 : 1;
            shadowPrices[row] = clean(objectiveSign * rhsSign * dual[index]);
            double lowerDelta = Double.NEGATIVE_INFINITY;
            double upperDelta = Double.POSITIVE_INFINITY;
            for (int basicRow = 0; basicRow < size; basicRow++) {
                double change = inverse[basicRow][index] * rhsSign;
                if (change > EPSILON) {
                    lowerDelta = Math.max(lowerDelta, -valuesK[basicRow] / change);
                } else if (change < -EPSILON) {
                    upperDelta = Math.min(upperDelta, -valuesK[basicRow] / change);
                }
            }
            rhsRanges[row][0] = cleanOrInfinity(constraints.get(row).rhs + lowerDelta);
            rhsRanges[row][1] = cleanOrInfinity(constraints.get(row).rhs + upperDelta);
        }

        for (int variable = 0; variable < variableCount; variable++) {
            double normalizedCost = costs[variable];
            double lowerDelta = Double.NEGATIVE_INFINITY;
            double upperDelta = Double.POSITIVE_INFINITY;
            if (!isBasic[variable]) {
                double reduced = normalizedCost - dot(dual, columnsK.get(variable));
                upperDelta = -reduced;
            } else {
                int position = basisPosition[variable];
                for (int column = 0; column < columns.size(); column++) {
                    if (isBasic[column] || artificial[column]) {
                        continue;
                    }
                    double[] enteringColumn = columnsK.get(column);
                    double reduced = costs[column] - dot(dual, enteringColumn);
                    double direction = 0;
                    for (int row = 0; row < size; row++) {
                        direction += inverse[position][row] * enteringColumn[row];
                    }
                    if (direction > EPSILON) {
                        lowerDelta = Math.max(lowerDelta, reduced / direction);
                    } else if (direction < -EPSILON) {
                        upperDelta = Math.min(upperDelta, reduced / direction);
                    }
                }
            }

            double low = normalizedCost + lowerDelta;
            double high = normalizedCost + upperDelta;
            if (objectiveSign < 0) {
                objectiveRanges[variable][0] = cleanOrInfinity(-high);
                objectiveRanges[variable][1] = cleanOrInfinity(-low);
            } else {
                objectiveRanges[variable][0] = cleanOrInfinity(low);
                objectiveRanges[variable][1] = cleanOrInfinity(high);
            }
            reducedCosts[variable] = clean(objectiveSign
                    * (normalizedCost - dot(dual, columnsK.get(variable))));
        }

        StringBuilder message = new StringBuilder(
                "Rangos válidos al variar un coeficiente o un lado derecho a la vez, manteniendo los demás fijos.");
        if (!redundantRows.isEmpty()) {
            message.append(" Las restricciones ");
            for (int index = 0; index < redundantRows.size(); index++) {
                message.append(index == 0 ? "" : ", ").append(redundantRows.get(index) + 1);
            }
            message.append(" son redundantes (combinación de otras): su precio sombra es 0 y los rangos se calculan "
                    + "sin ellas; su lado derecho solo puede cambiar de forma consistente con las demás.");
        }
        if (degenerate) {
            message.append(" La solución es degenerada: los precios sombra y los rangos pueden depender de la base "
                    + "elegida y no ser únicos.");
        }
        if (multipleOptima) {
            message.append(" Hay óptimos múltiples: un costo reducido igual a 0 en una variable no básica indica "
                    + "que existe otra solución óptima.");
        }
        return new Sensitivity(true, message.toString(),
                shadowPrices, reducedCosts, objectiveRanges, rhsRanges);
    }

    /**
     * Ejecuta una fase del algoritmo simplex revisado.
     * En cada iteración actualiza la base mediante el costo reducido y la prueba de razón.
     */
    private static Optimization optimize(List<double[]> columns, double[] rhs, int[] startingBasis,
            double[] costs, boolean[] artificial, boolean phaseTwo) {
        int rowCount = rhs.length;
        int[] basis = startingBasis.clone();

        for (int iteration = 0; iteration < MAX_ITERATIONS; iteration++) {
            double[][] basisMatrix = basisMatrix(columns, basis);
            double[] basicValues = solveLinearSystem(basisMatrix, rhs);
            for (int row = 0; row < rowCount; row++) {
                if (basicValues[row] < -FEASIBILITY_EPSILON) {
                    throw new IllegalStateException("La base del simplex perdió factibilidad numérica.");
                }
                if (basicValues[row] < 0) {
                    basicValues[row] = 0;
                }
            }

            double[] basicCosts = new double[rowCount];
            for (int row = 0; row < rowCount; row++) {
                basicCosts[row] = costs[basis[row]];
            }
            double[] dual = solveLinearSystem(transpose(basisMatrix), basicCosts);
            boolean[] isBasic = new boolean[columns.size()];
            for (int basicColumn : basis) {
                isBasic[basicColumn] = true;
            }

            int entering = -1;
            boolean multipleOptima = false;
            for (int column = 0; column < columns.size(); column++) {
                if (isBasic[column] || (phaseTwo && artificial[column])) {
                    continue;
                }
                double reducedCost = costs[column] - dot(dual, columns.get(column));
                if (reducedCost > EPSILON) {
                    entering = column;
                    break;
                }
                if (Math.abs(reducedCost) <= EPSILON && !artificial[column]) {
                    multipleOptima = true;
                }
            }

            if (entering < 0) {
                double value = 0;
                for (int row = 0; row < rowCount; row++) {
                    value += basicCosts[row] * basicValues[row];
                }
                boolean degenerate = false;
                for (double basicValue : basicValues) {
                    if (basicValue <= FEASIBILITY_EPSILON) {
                        degenerate = true;
                        break;
                    }
                }
                return new Optimization(Status.OPTIMAL, basis, basicValues, value,
                        multipleOptima, degenerate);
            }

            double[] direction = solveLinearSystem(basisMatrix, columns.get(entering));
            int leavingRow = -1;
            double minimumRatio = Double.POSITIVE_INFINITY;
            for (int row = 0; row < rowCount; row++) {
                if (direction[row] <= EPSILON) {
                    continue;
                }
                double ratio = basicValues[row] / direction[row];
                if (ratio < minimumRatio - EPSILON
                        || (Math.abs(ratio - minimumRatio) <= EPSILON
                                && (leavingRow < 0 || basis[row] < basis[leavingRow]))) {
                    minimumRatio = ratio;
                    leavingRow = row;
                }
            }
            if (leavingRow < 0) {
                return new Optimization(Status.UNBOUNDED, basis, basicValues,
                        Double.POSITIVE_INFINITY, false, false);
            }
            basis[leavingRow] = entering;
        }

        throw new IllegalStateException("El simplex excedió el límite de iteraciones.");
    }

    /** Valida que el objetivo y todas las restricciones sean consistentes y estén definidos. */
    private static void validateInput(double[] objective, List<Constraint> constraints) {
        if (objective == null || objective.length == 0) {
            throw new IllegalArgumentException("Debe ingresar al menos una variable.");
        }
        if (constraints == null) {
            throw new IllegalArgumentException("La lista de restricciones no puede ser nula.");
        }
        for (double coefficient : objective) {
            requireFinite(coefficient, "Los coeficientes del objetivo deben ser números finitos.");
        }
        for (Constraint constraint : constraints) {
            if (constraint == null || constraint.coefficients.length != objective.length) {
                throw new IllegalArgumentException("Las restricciones deben tener un coeficiente por variable.");
            }
            if (constraint.relation == null) {
                throw new IllegalArgumentException("Cada restricción debe tener una relación válida.");
            }
            requireFinite(constraint.rhs, "Los lados derechos deben ser números finitos.");
            for (double coefficient : constraint.coefficients) {
                requireFinite(coefficient, "Los coeficientes de las restricciones deben ser números finitos.");
            }
        }
    }

    /** Lanza una excepción si un valor numérico no es finito. */
    private static void requireFinite(double value, String message) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new IllegalArgumentException(message);
        }
    }

    /** Invierte el sentido de una relación al normalizar restricciones con lado derecho negativo. */
    private static Relation reverse(Relation relation) {
        if (relation == Relation.LESS_OR_EQUAL) {
            return Relation.GREATER_OR_EQUAL;
        }
        if (relation == Relation.GREATER_OR_EQUAL) {
            return Relation.LESS_OR_EQUAL;
        }
        return Relation.EQUAL;
    }

    /** Agrega una variable auxiliar o artificial como columna unitaria de la matriz. */
    private static int addUnitColumn(List<double[]> columns, List<Boolean> artificialColumns,
            int row, double value, boolean artificial) {
        double[] column = new double[columns.get(0).length];
        column[row] = value;
        columns.add(column);
        artificialColumns.add(artificial);
        return columns.size() - 1;
    }

    /** Construye la matriz formada únicamente por las columnas que están en la base actual. */
    private static double[][] basisMatrix(List<double[]> columns, int[] basis) {
        double[][] matrix = new double[basis.length][basis.length];
        for (int column = 0; column < basis.length; column++) {
            double[] values = columns.get(basis[column]);
            for (int row = 0; row < basis.length; row++) {
                matrix[row][column] = values[row];
            }
        }
        return matrix;
    }

    /**
     * Resuelve un sistema lineal cuadrado mediante eliminación de Gauss-Jordan
     * con pivoteo parcial por magnitud.
     */
    private static double[] solveLinearSystem(double[][] matrix, double[] values) {
        int size = values.length;
        double[][] augmented = new double[size][size + 1];
        for (int row = 0; row < size; row++) {
            System.arraycopy(matrix[row], 0, augmented[row], 0, size);
            augmented[row][size] = values[row];
        }

        for (int column = 0; column < size; column++) {
            int pivotRow = column;
            for (int row = column + 1; row < size; row++) {
                if (Math.abs(augmented[row][column]) > Math.abs(augmented[pivotRow][column])) {
                    pivotRow = row;
                }
            }
            if (Math.abs(augmented[pivotRow][column]) <= 1e-12) {
                throw new IllegalStateException("La matriz base del simplex es singular.");
            }
            double[] temporary = augmented[column];
            augmented[column] = augmented[pivotRow];
            augmented[pivotRow] = temporary;

            double pivot = augmented[column][column];
            for (int entry = column; entry <= size; entry++) {
                augmented[column][entry] /= pivot;
            }
            for (int row = 0; row < size; row++) {
                if (row == column) {
                    continue;
                }
                double factor = augmented[row][column];
                for (int entry = column; entry <= size; entry++) {
                    augmented[row][entry] -= factor * augmented[column][entry];
                }
            }
        }

        double[] solution = new double[size];
        for (int row = 0; row < size; row++) {
            solution[row] = augmented[row][size];
        }
        return solution;
    }

    /** Obtiene la matriz traspuesta sin modificar la matriz original. */
    private static double[][] transpose(double[][] matrix) {
        double[][] transposed = new double[matrix.length][matrix.length];
        for (int row = 0; row < matrix.length; row++) {
            for (int column = 0; column < matrix.length; column++) {
                transposed[row][column] = matrix[column][row];
            }
        }
        return transposed;
    }

    /** Calcula el producto punto de dos vectores numéricos. */
    private static double dot(double[] left, double[] right) {
        double value = 0;
        for (int index = 0; index < left.length; index++) {
            value += left[index] * right[index];
        }
        return value;
    }

    /** Convierte valores cercanos a cero en cero exacto para limpiar errores numéricos. */
    private static double clean(double value) {
        return Math.abs(value) <= EPSILON ? 0 : value;
    }

    /** Limpia un valor numérico sin alterar los límites infinitos usados en los rangos. */
    private static double cleanOrInfinity(double value) {
        return Double.isInfinite(value) ? value : clean(value);
    }

    /** Guarda el estado interno de una iteración de optimización del simplex. */
    private static final class Optimization {
        private final Status status;
        private final int[] basis;
        private final double[] basicValues;
        private final double objectiveValue;
        private final boolean multipleOptima;
        private final boolean degenerate;

        /** Crea el estado de una fase simplex con su base y valores asociados. */
        private Optimization(Status status, int[] basis, double[] basicValues, double objectiveValue,
                boolean multipleOptima, boolean degenerate) {
            this.status = status;
            this.basis = basis;
            this.basicValues = basicValues;
            this.objectiveValue = objectiveValue;
            this.multipleOptima = multipleOptima;
            this.degenerate = degenerate;
        }
    }
}
