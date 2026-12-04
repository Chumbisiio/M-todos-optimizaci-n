import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Guarda y carga modelos en el formato JSON de la aplicación. */
public final class ProblemJsonService {
    private ProblemJsonService() {
    }

    public static final class ProblemData {
        private final boolean maximize;
        private final double[] objective;
        private final List<SimplexRevisadoSolver.Constraint> constraints;

        private ProblemData(boolean maximize, double[] objective,
                List<SimplexRevisadoSolver.Constraint> constraints) {
            this.maximize = maximize;
            this.objective = objective.clone();
            this.constraints = Collections.unmodifiableList(new ArrayList<>(constraints));
        }

        public boolean isMaximize() {
            return maximize;
        }

        public double[] getObjective() {
            return objective.clone();
        }

        public List<SimplexRevisadoSolver.Constraint> getConstraints() {
            return constraints;
        }
    }

    public static void save(Path path, boolean maximize, double[] objective,
            List<SimplexRevisadoSolver.Constraint> constraints) throws IOException {
        validateProblem(objective, constraints);
        StringBuilder json = new StringBuilder();
        json.append("{\n  \"version\": 1,\n  \"objective\": \"")
                .append(maximize ? "MAX" : "MIN")
                .append("\",\n  \"coefficients\": ");
        appendNumbers(json, objective);
        json.append(",\n  \"constraints\": [");
        for (int row = 0; row < constraints.size(); row++) {
            SimplexRevisadoSolver.Constraint constraint = constraints.get(row);
            json.append(row == 0 ? "\n    {" : ",\n    {")
                    .append("\n      \"coefficients\": ");
            appendNumbers(json, constraint.getCoefficients());
            json.append(",\n      \"relation\": \"")
                    .append(relationText(constraint.getRelation()))
                    .append("\",\n      \"rhs\": ")
                    .append(Double.toString(constraint.getRhs()))
                    .append("\n    }");
        }
        json.append("\n  ]\n}\n");
        Files.write(path, json.toString().getBytes(StandardCharsets.UTF_8));
    }

    public static ProblemData load(Path path) throws IOException {
        String json = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        Object value;
        try {
            value = new JsonParser(json).parse();
        } catch (IllegalArgumentException exception) {
            throw new IOException("El archivo JSON no es válido: " + exception.getMessage(), exception);
        }

        Map<?, ?> root = requireObject(value, "El contenido debe ser un objeto JSON.");
        double version = requireNumber(root.get("version"), "version");
        if (version != 1) {
            throw new IOException("La versión del archivo JSON no es compatible: " + version + ".");
        }
        String objectiveType = requireString(root.get("objective"), "objective");
        boolean maximize;
        if ("MAX".equals(objectiveType)) {
            maximize = true;
        } else if ("MIN".equals(objectiveType)) {
            maximize = false;
        } else {
            throw new IOException("El campo «objective» debe ser «MAX» o «MIN».");
        }

        double[] objective = requireNumberArray(root.get("coefficients"), "coefficients");
        Object constraintsValue = root.get("constraints");
        if (!(constraintsValue instanceof List<?>)) {
            throw new IOException("El campo «constraints» debe ser una lista.");
        }
        List<?> constraintItems = (List<?>) constraintsValue;
        if (constraintItems.isEmpty()) {
            throw new IOException("El archivo debe contener al menos una restricción.");
        }
        List<SimplexRevisadoSolver.Constraint> constraints = new ArrayList<>();
        for (int row = 0; row < constraintItems.size(); row++) {
            Map<?, ?> constraint = requireObject(constraintItems.get(row),
                    "La restricción " + (row + 1) + " debe ser un objeto.");
            double[] coefficients = requireNumberArray(constraint.get("coefficients"),
                    "coefficients de la restricción " + (row + 1));
            if (coefficients.length != objective.length) {
                throw new IOException("La restricción " + (row + 1) + " debe tener "
                        + objective.length + " coeficientes.");
            }
            String relation = requireString(constraint.get("relation"),
                    "relation de la restricción " + (row + 1));
            SimplexRevisadoSolver.Relation parsedRelation;
            if ("<=".equals(relation)) {
                parsedRelation = SimplexRevisadoSolver.Relation.LESS_OR_EQUAL;
            } else if (">=".equals(relation)) {
                parsedRelation = SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL;
            } else if ("=".equals(relation)) {
                parsedRelation = SimplexRevisadoSolver.Relation.EQUAL;
            } else {
                throw new IOException("La relación de la restricción " + (row + 1)
                        + " debe ser «<=», «>=» o «=».");
            }
            double rhs = requireNumber(constraint.get("rhs"), "rhs de la restricción " + (row + 1));
            constraints.add(new SimplexRevisadoSolver.Constraint(coefficients, parsedRelation, rhs));
        }
        try {
            validateProblem(objective, constraints);
        } catch (IllegalArgumentException exception) {
            throw new IOException(exception.getMessage(), exception);
        }
        return new ProblemData(maximize, objective, constraints);
    }

    private static void validateProblem(double[] objective,
            List<SimplexRevisadoSolver.Constraint> constraints) {
        if (objective == null || objective.length == 0) {
            throw new IllegalArgumentException("El modelo debe tener al menos una variable.");
        }
        if (constraints == null || constraints.isEmpty()) {
            throw new IllegalArgumentException("El modelo debe tener al menos una restricción.");
        }
        for (int variable = 0; variable < objective.length; variable++) {
            if (!Double.isFinite(objective[variable])) {
                throw new IllegalArgumentException("El coeficiente x" + (variable + 1)
                        + " de la función objetivo debe ser finito.");
            }
        }
        for (int row = 0; row < constraints.size(); row++) {
            SimplexRevisadoSolver.Constraint constraint = constraints.get(row);
            if (constraint.getCoefficients().length != objective.length) {
                throw new IllegalArgumentException("La restricción " + (row + 1) + " debe tener "
                        + objective.length + " coeficientes.");
            }
            for (double coefficient : constraint.getCoefficients()) {
                if (!Double.isFinite(coefficient)) {
                    throw new IllegalArgumentException("Los coeficientes de la restricción "
                            + (row + 1) + " deben ser finitos.");
                }
            }
            if (!Double.isFinite(constraint.getRhs())) {
                throw new IllegalArgumentException("El lado derecho de la restricción "
                        + (row + 1) + " debe ser finito.");
            }
        }
    }

    private static void appendNumbers(StringBuilder json, double[] values) {
        json.append('[');
        for (int index = 0; index < values.length; index++) {
            json.append(index == 0 ? "" : ", ").append(Double.toString(values[index]));
        }
        json.append(']');
    }

    private static String relationText(SimplexRevisadoSolver.Relation relation) {
        if (relation == SimplexRevisadoSolver.Relation.LESS_OR_EQUAL) {
            return "<=";
        }
        if (relation == SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL) {
            return ">=";
        }
        return "=";
    }

    private static Map<?, ?> requireObject(Object value, String message) throws IOException {
        if (!(value instanceof Map<?, ?>)) {
            throw new IOException(message);
        }
        return (Map<?, ?>) value;
    }

    private static String requireString(Object value, String field) throws IOException {
        if (!(value instanceof String)) {
            throw new IOException("El campo «" + field + "» debe ser texto.");
        }
        return (String) value;
    }

    private static double requireNumber(Object value, String field) throws IOException {
        if (!(value instanceof Number)) {
            throw new IOException("El campo «" + field + "» debe ser numérico.");
        }
        double number = ((Number) value).doubleValue();
        if (!Double.isFinite(number)) {
            throw new IOException("El campo «" + field + "» debe ser finito.");
        }
        return number;
    }

    private static double[] requireNumberArray(Object value, String field) throws IOException {
        if (!(value instanceof List<?>)) {
            throw new IOException("El campo «" + field + "» debe ser una lista numérica.");
        }
        List<?> values = (List<?>) value;
        if (values.isEmpty()) {
            throw new IOException("El campo «" + field + "» no puede estar vacío.");
        }
        double[] result = new double[values.size()];
        for (int index = 0; index < values.size(); index++) {
            result[index] = requireNumber(values.get(index), field + "[" + index + "]");
        }
        return result;
    }

    private static final class JsonParser {
        private final String text;
        private int position;

        private JsonParser(String text) {
            this.text = text;
        }

        private Object parse() {
            Object value = parseValue();
            skipWhitespace();
            if (position != text.length()) {
                fail("Hay contenido adicional después del objeto.");
            }
            return value;
        }

        private Object parseValue() {
            skipWhitespace();
            if (position >= text.length()) {
                return fail("El archivo está vacío o incompleto.");
            }
            char current = text.charAt(position);
            if (current == '{') {
                return parseObject();
            }
            if (current == '[') {
                return parseArray();
            }
            if (current == '"') {
                return parseString();
            }
            if (current == 't') {
                return parseLiteral("true", Boolean.TRUE);
            }
            if (current == 'f') {
                return parseLiteral("false", Boolean.FALSE);
            }
            if (current == 'n') {
                return parseLiteral("null", null);
            }
            if (current == '-' || isDigit(current)) {
                return parseNumber();
            }
            return fail("Se encontró un valor inesperado.");
        }

        private Map<String, Object> parseObject() {
            expect('{');
            skipWhitespace();
            Map<String, Object> object = new LinkedHashMap<>();
            if (consume('}')) {
                return object;
            }
            while (true) {
                skipWhitespace();
                if (position >= text.length() || text.charAt(position) != '"') {
                    return fail("Se esperaba una clave entre comillas.");
                }
                String key = parseString();
                if (object.containsKey(key)) {
                    return fail("La clave «" + key + "» está repetida.");
                }
                skipWhitespace();
                expect(':');
                object.put(key, parseValue());
                skipWhitespace();
                if (consume('}')) {
                    return object;
                }
                expect(',');
            }
        }

        private List<Object> parseArray() {
            expect('[');
            skipWhitespace();
            List<Object> array = new ArrayList<>();
            if (consume(']')) {
                return array;
            }
            while (true) {
                array.add(parseValue());
                skipWhitespace();
                if (consume(']')) {
                    return array;
                }
                expect(',');
            }
        }

        private String parseString() {
            expect('"');
            StringBuilder result = new StringBuilder();
            while (position < text.length()) {
                char current = text.charAt(position++);
                if (current == '"') {
                    return result.toString();
                }
                if (current == '\\') {
                    if (position >= text.length()) {
                        return fail("La secuencia de escape está incompleta.");
                    }
                    char escaped = text.charAt(position++);
                    switch (escaped) {
                        case '"':
                        case '\\':
                        case '/':
                            result.append(escaped);
                            break;
                        case 'b':
                            result.append('\b');
                            break;
                        case 'f':
                            result.append('\f');
                            break;
                        case 'n':
                            result.append('\n');
                            break;
                        case 'r':
                            result.append('\r');
                            break;
                        case 't':
                            result.append('\t');
                            break;
                        case 'u':
                            result.append(parseUnicodeEscape());
                            break;
                        default:
                            return fail("La secuencia de escape no es válida.");
                    }
                } else if (current < 0x20) {
                    return fail("Una cadena contiene un carácter de control sin escapar.");
                } else {
                    result.append(current);
                }
            }
            return fail("Una cadena quedó sin cerrar.");
        }

        private char parseUnicodeEscape() {
            if (position + 4 > text.length()) {
                return fail("El escape Unicode está incompleto.");
            }
            int value = 0;
            for (int index = 0; index < 4; index++) {
                int digit = Character.digit(text.charAt(position++), 16);
                if (digit < 0) {
                    return fail("El escape Unicode no es válido.");
                }
                value = value * 16 + digit;
            }
            return (char) value;
        }

        private Object parseNumber() {
            int start = position;
            consume('-');
            if (consume('0')) {
                if (position < text.length() && isDigit(text.charAt(position))) {
                    return fail("Un número no puede tener ceros iniciales.");
                }
            } else {
                if (!consumeDigits()) {
                    return fail("El número no es válido.");
                }
            }
            if (consume('.')) {
                if (!consumeDigits()) {
                    return fail("La parte decimal del número no es válida.");
                }
            }
            if (consume('e') || consume('E')) {
                if (!consume('+')) {
                    consume('-');
                }
                if (!consumeDigits()) {
                    return fail("El exponente del número no es válido.");
                }
            }
            try {
                double number = Double.parseDouble(text.substring(start, position));
                if (!Double.isFinite(number)) {
                    return fail("El número excede el rango permitido.");
                }
                return number;
            } catch (NumberFormatException exception) {
                return fail("El número no es válido.");
            }
        }

        private boolean consumeDigits() {
            int start = position;
            while (position < text.length() && isDigit(text.charAt(position))) {
                position++;
            }
            return position > start;
        }

        private Object parseLiteral(String literal, Object value) {
            if (!text.startsWith(literal, position)) {
                return fail("El valor JSON no es válido.");
            }
            position += literal.length();
            return value;
        }

        private void expect(char expected) {
            skipWhitespace();
            if (!consume(expected)) {
                fail("Se esperaba «" + expected + "».");
            }
        }

        private boolean consume(char expected) {
            if (position < text.length() && text.charAt(position) == expected) {
                position++;
                return true;
            }
            return false;
        }

        private void skipWhitespace() {
            while (position < text.length() && Character.isWhitespace(text.charAt(position))) {
                position++;
            }
        }

        private boolean isDigit(char character) {
            return character >= '0' && character <= '9';
        }

        private <T> T fail(String message) {
            throw new IllegalArgumentException(message + " (posición " + (position + 1) + ").");
        }
    }
}
