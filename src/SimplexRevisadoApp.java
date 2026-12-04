import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.print.PrinterException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

public class SimplexRevisadoApp {
    private static final Color NAVY = new Color(28, 48, 74);
    private static final Color BLUE = new Color(35, 111, 190);
    private static final Color PALE_BLUE = new Color(232, 242, 253);
    private static final Color MUTED = new Color(78, 96, 116);
    private static final Color BORDER = new Color(205, 217, 230);
    private int variableCount = 2;

    private final DefaultTableModel constraintsModel = new DefaultTableModel(
            new Object[][] {
                {"2", "1", "<=", "100"},
                {"1", "3", "<=", "90"},
                {"0", "1", "<=", "40"}
            },
            new Object[] {"x1", "x2", "Relación", "Lado derecho"}) {
        /** Mantiene todas las celdas de restricciones como texto editable. */
        @Override
        public Class<?> getColumnClass(int columnIndex) {
            return String.class;
        }
    };

    private final JTable constraintsTable = new JTable(constraintsModel);
    private JScrollPane constraintsScroll;
    private final JLabel constraintsCountLabel = new JLabel("Restricciones (3)");
    private final JLabel statusLabel = new JLabel(" Por: Juan Esteban Agudelo, Jerónimo Betancur, Juan Manuel Ocpampo ");
    private final JComboBox<String> objectiveType = new JComboBox<>(new String[] {"Maximizar", "Minimizar"});
    private final javax.swing.JTextField objectiveCoefficients = textField("50, 80");
    private final JLabel variableCountLabel = new JLabel("n = 2 (x ≥ 0)");
    private final JButton removeVariableButton = new JButton("− Variable");
    private final JLabel stateValue = new JLabel("Sin resolver");
    private final JLabel objectiveValue = new JLabel("—");
    private final JLabel variablesValue = new JLabel("x1: —     x2: —");
    private final JLabel solutionDetails = new JLabel(
            "<html><div style='text-align:center'>Resuelva el modelo para ver las holguras y excesos.</div></html>",
            SwingConstants.CENTER);
    private final JPanel slackCardsPanel = new JPanel(new GridBagLayout());
    private final JPanel directDetailsPanel = new JPanel(new BorderLayout(0, 10));
    private final JComboBox<String> solveMode = new JComboBox<>(new String[] {"Solución directa", "Paso a paso"});
    private final StepByStepPanel stepPanel = new StepByStepPanel();
    private final JButton exportPdfButton = new JButton("Exportar PDF");
    private JFrame mainFrame;
    private JTabbedPane resultTabs;
    private JPanel solutionTab;
    private JPanel solutionSummary;
    private final JPanel graphTab = new JPanel(new BorderLayout());
    private final JPanel sensitivityTab = new JPanel(new BorderLayout());
    private double[] lastObjective;
    private List<SimplexRevisadoSolver.Constraint> lastConstraints;
    private StepByStepSolver.Report lastStepReport;

    /** Inicia la interfaz gráfica Swing desde el hilo de eventos correspondiente. */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            configureLookAndFeel();
            configureFonts();
            new SimplexRevisadoApp().show();
        });
    }

    /** Carga el estilo del sistema antes de crear los componentes. */
    private static void configureLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception exception) {
            throw new IllegalStateException("No se pudo cargar el estilo del sistema.", exception);
        }
    }

    /** Aumenta el tamaño base para que controles, tablas y pestañas sean legibles. */
    private static void configureFonts() {
        Font regular = new Font("SansSerif", Font.PLAIN, 14);
        Font bold = new Font("SansSerif", Font.BOLD, 14);
        UIManager.put("Label.font", regular);
        UIManager.put("Button.font", bold);
        UIManager.put("TextField.font", regular);
        UIManager.put("ComboBox.font", regular);
        UIManager.put("Table.font", regular);
        UIManager.put("TableHeader.font", bold);
        UIManager.put("TabbedPane.font", bold);
        UIManager.put("OptionPane.messageFont", regular);
        UIManager.put("OptionPane.buttonFont", bold);
    }

    /** Abre la ventana principal. */
    private void show() {
        mainFrame = new JFrame("Simplex Revisado | Programación Lineal");
        mainFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        mainFrame.setMinimumSize(new Dimension(1200, 780));
        mainFrame.setContentPane(buildContent());
        mainFrame.pack();
        mainFrame.setLocationRelativeTo(null);
        mainFrame.setVisible(true);
    }

    /** Construye la composición general: encabezado, área de trabajo y barra de estado. */
    private JPanel buildContent() {
        JPanel content = new JPanel(new BorderLayout());
        content.setBackground(Color.WHITE);
        content.add(buildHeader(), BorderLayout.NORTH);

        JPanel workspace = new JPanel(new BorderLayout(16, 0));
        workspace.setBackground(new Color(246, 248, 251));
        workspace.setBorder(BorderFactory.createEmptyBorder(20, 22, 14, 22));
        workspace.add(buildModelPanel(), BorderLayout.WEST);
        workspace.add(buildResultsPanel(), BorderLayout.CENTER);

        JPanel body = new JPanel(new BorderLayout());
        body.add(workspace, BorderLayout.CENTER);
        body.add(buildStatusBar(), BorderLayout.SOUTH);
        content.add(body, BorderLayout.CENTER);
        return content;
    }

    /** Crea la barra superior con el nombre de la aplicación. */
    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(NAVY);
        header.setBorder(BorderFactory.createEmptyBorder(18, 24, 18, 24));

        JLabel title = new JLabel("Simplex Revisado");
        title.setForeground(Color.WHITE);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
        header.add(title, BorderLayout.WEST);

        JPanel fileActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        fileActions.setOpaque(false);
        JButton loadButton = new JButton("Cargar JSON");
        JButton saveButton = new JButton("Guardar JSON");
        styleHeaderButton(loadButton);
        styleHeaderButton(saveButton);
        styleHeaderButton(exportPdfButton);
        exportPdfButton.setEnabled(false);
        loadButton.addActionListener(event -> loadProblem());
        saveButton.addActionListener(event -> saveProblem());
        exportPdfButton.addActionListener(event -> exportPdf());
        fileActions.add(loadButton);
        fileActions.add(saveButton);
        fileActions.add(exportPdfButton);
        header.add(fileActions, BorderLayout.EAST);
        return header;
    }

    private void styleHeaderButton(JButton button) {
        button.setBackground(PALE_BLUE);
        button.setForeground(NAVY);
        button.setFocusPainted(false);
    }

    /** Construye el formulario para ingresar objetivo, coeficientes y restricciones. */
    private JPanel buildModelPanel() {
        JPanel panel = cardPanel();
        panel.setPreferredSize(new Dimension(450, 0));
        panel.setLayout(new BorderLayout(0, 12));
        panel.add(sectionHeading("Problema", "Ingresar datos"), BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 0, 5, 8);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;

        addFormRow(form, c, 0, "Objetivo", objectiveType);
        addFormRow(form, c, 1, "Coeficientes de Z", objectiveCoefficients);
        objectiveType.addActionListener(event -> invalidateStepReport());
        objectiveCoefficients.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                invalidateStepReport();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                invalidateStepReport();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                invalidateStepReport();
            }
        });
        constraintsModel.addTableModelListener(event -> invalidateStepReport());
        objectiveCoefficients.setToolTipText("Ingrese c1, ..., cn en el orden x1, ..., xn.");
        JPanel variableControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        variableControls.setOpaque(false);
        JButton addVariableButton = new JButton("+ Variable");
        addVariableButton.setBackground(PALE_BLUE);
        addVariableButton.setForeground(BLUE);
        addVariableButton.setFocusPainted(false);
        addVariableButton.addActionListener(event -> updateVariableCount(variableCount + 1));
        removeVariableButton.setForeground(new Color(153, 71, 53));
        removeVariableButton.setFocusPainted(false);
        removeVariableButton.setEnabled(false);
        removeVariableButton.addActionListener(event -> updateVariableCount(variableCount - 1));
        variableCountLabel.setForeground(MUTED);
        variableControls.add(addVariableButton);
        variableControls.add(removeVariableButton);
        variableControls.add(variableCountLabel);
        addFormRow(form, c, 2, "Variables", variableControls);

        constraintsCountLabel.setForeground(NAVY);
        constraintsCountLabel.setFont(constraintsCountLabel.getFont().deriveFont(Font.BOLD, 13f));
        c.gridx = 0;
        c.gridy = 3;
        c.gridwidth = 2;
        c.insets = new Insets(14, 0, 4, 0);
        form.add(constraintsCountLabel, c);

        constraintsTable.setRowHeight(30);
        constraintsTable.setFillsViewportHeight(true);
        constraintsTable.setShowVerticalLines(false);
        constraintsTable.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        constraintsTable.setSelectionBackground(PALE_BLUE);
        constraintsTable.setSelectionForeground(NAVY);
        constraintsTable.getTableHeader().setReorderingAllowed(false);
        constraintsTable.getTableHeader().setBackground(PALE_BLUE);
        constraintsTable.getTableHeader().setForeground(NAVY);
        configureConstraintColumns();
        constraintsScroll = new JScrollPane(constraintsTable);
        constraintsScroll.setBorder(BorderFactory.createLineBorder(BORDER));
        constraintsScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        constraintsScroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        updateConstraintsViewport();
        c.gridy = 4;
        c.insets = new Insets(0, 0, 2, 0);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weighty = 0;
        form.add(constraintsScroll, c);

        JButton addConstraint = new JButton("+ Agregar restricción");
        addConstraint.setBackground(PALE_BLUE);
        addConstraint.setForeground(BLUE);
        addConstraint.setFocusPainted(false);
        addConstraint.addActionListener(event -> addConstraint());
        JButton removeConstraint = new JButton("Quitar seleccionada");
        removeConstraint.setForeground(new Color(153, 71, 53));
        removeConstraint.setFocusPainted(false);
        removeConstraint.addActionListener(event -> {
            int row = constraintsTable.getSelectedRow();
            if (row >= 0) {
                constraintsModel.removeRow(row);
                updateConstraintCountLabel();
                updateConstraintsViewport();
            }
        });
        JPanel rowActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        rowActions.setOpaque(false);
        rowActions.add(addConstraint);
        rowActions.add(removeConstraint);
        c.gridy = 5;
        c.insets = new Insets(4, 0, 8, 0);
        form.add(rowActions, c);

        solveMode.setToolTipText("Directa: solo el resultado. Paso a paso: forma estándar y cada iteración del simplex.");
        addFormRow(form, c, 6, "Modo de solución", solveMode);

        JButton solveButton = new JButton("Resolver modelo");
        solveButton.setBackground(BLUE);
        solveButton.setFocusPainted(false);
        solveButton.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        solveButton.addActionListener(event -> solveProblem());
        c.gridx = 0;
        c.gridy = 7;
        c.gridwidth = 2;
        c.insets = new Insets(14, 0, 0, 0);
        form.add(solveButton, c);

        panel.add(form, BorderLayout.CENTER);
        return panel;
    }

    /** Crea el panel derecho con la solución, la gráfica y la sensibilidad. */
    private JPanel buildResultsPanel() {
        JPanel panel = cardPanel();
        panel.setLayout(new BorderLayout(0, 12));
        panel.add(sectionHeading("Resultados", "Resumen y proceso en una sola vista."), BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        resultTabs = tabs;
        tabs.addTab("Solución", buildSolutionTab());
        graphTab.add(buildPlaceholderTab("La región factible y los vértices aparecerán al resolver."), BorderLayout.CENTER);
        sensitivityTab.add(buildPlaceholderTab("Los precios sombra y rangos aparecerán al resolver."), BorderLayout.CENTER);
        tabs.addTab("Gráfica", graphTab);
        tabs.addTab("Sensibilidad", sensitivityTab);
        panel.add(tabs, BorderLayout.CENTER);
        return panel;
    }

    /** Combina el resumen compacto con el navegador del proceso simplex. */
    private JPanel buildSolutionTab() {
        solutionTab = new JPanel(new BorderLayout(0, 8));
        solutionTab.setBackground(Color.WHITE);
        solutionTab.setBorder(BorderFactory.createEmptyBorder(8, 8, 4, 8));

        solutionSummary = new JPanel(new BorderLayout(0, 6));
        solutionSummary.setBackground(Color.WHITE);
        solutionSummary.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));

        JPanel metrics = new JPanel(new GridBagLayout());
        metrics.setOpaque(false);
        addMetric(metrics, 0, "Estado", stateValue);
        addMetric(metrics, 1, "Valor de Z", objectiveValue);
        addMetric(metrics, 2, "Variables", variablesValue);
        solutionSummary.add(metrics, BorderLayout.NORTH);

        solutionDetails.setForeground(MUTED);
        solutionDetails.setBorder(BorderFactory.createEmptyBorder(8, 8, 12, 8));
        JLabel slackHeading = new JLabel("Holguras y excesos por restricción");
        slackHeading.setForeground(NAVY);
        slackHeading.setFont(slackHeading.getFont().deriveFont(Font.BOLD, 18f));
        slackCardsPanel.setBackground(Color.WHITE);
        JScrollPane cardsScroll = new JScrollPane(slackCardsPanel);
        cardsScroll.setBorder(BorderFactory.createEmptyBorder());
        cardsScroll.getVerticalScrollBar().setUnitIncrement(18);
        directDetailsPanel.setBackground(Color.WHITE);
        directDetailsPanel.setBorder(BorderFactory.createEmptyBorder(10, 4, 4, 4));
        directDetailsPanel.add(slackHeading, BorderLayout.NORTH);
        directDetailsPanel.add(cardsScroll, BorderLayout.CENTER);
        directDetailsPanel.add(solutionDetails, BorderLayout.SOUTH);
        updateSolutionLayout(false);
        return solutionTab;
    }

    /** Usa el resumen completo en modo directo y un resumen compacto junto a los pasos en el otro modo. */
    private void updateSolutionLayout(boolean showSteps) {
        solutionTab.removeAll();
        if (showSteps) {
            solutionSummary.setPreferredSize(new Dimension(0, 110));
            solutionTab.add(solutionSummary, BorderLayout.NORTH);
            solutionTab.add(stepPanel, BorderLayout.CENTER);
        } else {
            solutionSummary.setPreferredSize(null);
            solutionTab.add(solutionSummary, BorderLayout.NORTH);
            solutionTab.add(directDetailsPanel, BorderLayout.CENTER);
        }
        solutionTab.revalidate();
        solutionTab.repaint();
    }

    /** Crea un mensaje centrado para una pestaña que todavía no tiene resultados. */
    private JPanel buildPlaceholderTab(String description) {
        JPanel placeholder = new JPanel(new BorderLayout());
        placeholder.setBackground(Color.WHITE);
        placeholder.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        JLabel label = new JLabel("<html><div style='text-align:center'>" + description
                + "<br><br><span style='color:#667484'>Pulse «Resolver modelo» para generar esta sección.</span></div></html>",
                SwingConstants.CENTER);
        label.setForeground(NAVY);
        placeholder.add(label, BorderLayout.CENTER);
        return placeholder;
    }

    /** Construye la barra inferior con los nombres de los autores y el estado. */
    private JPanel buildStatusBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(new Color(246, 248, 251));
        bar.setBorder(BorderFactory.createEmptyBorder(0, 22, 12, 22));
        statusLabel.setForeground(MUTED);
        statusLabel.setFont(statusLabel.getFont().deriveFont(13f));
        bar.add(statusLabel, BorderLayout.WEST);
        return bar;
    }

    /** Ubica una etiqueta y su campo correspondiente dentro de una fila del formulario. */
    private void addFormRow(JPanel form, GridBagConstraints c, int row, String label, Component field) {
        JLabel caption = new JLabel(label);
        caption.setForeground(MUTED);
        c.gridwidth = 1;
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 0;
        c.insets = new Insets(6, 0, 6, 12);
        form.add(caption, c);
        c.gridx = 1;
        c.weightx = 1;
        c.insets = new Insets(6, 0, 6, 0);
        form.add(field, c);
    }

    /** Crea una tarjeta visual para presentar una métrica del resultado. */
    private void addMetric(JPanel panel, int row, String name, JLabel valueLabel) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = row;
        c.gridy = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, 4, 0, 4);

        JPanel metric = new JPanel(new BorderLayout(0, 8));
        metric.setBackground(PALE_BLUE);
        metric.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        JLabel title = new JLabel(name);
        title.setForeground(MUTED);
        valueLabel.setForeground(NAVY);
        valueLabel.setFont(valueLabel.getFont().deriveFont(Font.BOLD, 17f));
        metric.add(title, BorderLayout.NORTH);
        metric.add(valueLabel, BorderLayout.CENTER);
        panel.add(metric, c);
    }

    /** Genera el encabezado con título y subtítulo de una sección. */
    private JPanel sectionHeading(String title, String subtitle) {
        JPanel heading = new JPanel(new BorderLayout(0, 5));
        heading.setOpaque(false);
        JLabel titleLabel = new JLabel(title);
        titleLabel.setForeground(NAVY);
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 19f));
        JLabel subtitleLabel = new JLabel(subtitle);
        subtitleLabel.setForeground(MUTED);
        subtitleLabel.setFont(subtitleLabel.getFont().deriveFont(14f));
        heading.add(titleLabel, BorderLayout.NORTH);
        heading.add(subtitleLabel, BorderLayout.SOUTH);
        return heading;
    }

    /** Crea el contenedor visual reutilizable para las tarjetas de la interfaz. */
    private JPanel cardPanel() {
        JPanel panel = new JPanel();
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER),
                BorderFactory.createEmptyBorder(18, 18, 18, 18)));
        return panel;
    }

    /** Crea un campo de texto con el tamaño uniforme utilizado en el formulario. */
    private javax.swing.JTextField textField(String value) {
        javax.swing.JTextField field = new javax.swing.JTextField(value);
        field.setPreferredSize(new Dimension(230, 36));
        return field;
    }

    /** Agrega o quita la última variable conservando los coeficientes existentes. */
    void updateVariableCount(int newCount) {
        if (newCount < 1) {
            return;
        }
        if (constraintsTable.isEditing() && !constraintsTable.getCellEditor().stopCellEditing()) {
            JOptionPane.showMessageDialog(null, "Termine de editar la restricción antes de cambiar variables.",
                    "No se pudo actualizar", JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (newCount == variableCount) {
            return;
        }

        Object[][] rows = new Object[constraintsModel.getRowCount()][newCount + 2];
        for (int row = 0; row < constraintsModel.getRowCount(); row++) {
            for (int variable = 0; variable < newCount; variable++) {
                rows[row][variable] = variable < variableCount
                        ? constraintsModel.getValueAt(row, variable) : "0";
            }
            rows[row][newCount] = constraintsModel.getValueAt(row, variableCount);
            rows[row][newCount + 1] = constraintsModel.getValueAt(row, variableCount + 1);
        }

        String[] columnNames = new String[newCount + 2];
        for (int variable = 0; variable < newCount; variable++) {
            columnNames[variable] = "x" + (variable + 1);
        }
        columnNames[newCount] = "Relación";
        columnNames[newCount + 1] = "Lado derecho";
        constraintsModel.setDataVector(rows, columnNames);
        objectiveCoefficients.setText(resizeObjectiveCoefficients(objectiveCoefficients.getText(), newCount));
        variableCount = newCount;
        variableCountLabel.setText("n = " + variableCount + " (x ≥ 0)");
        removeVariableButton.setEnabled(variableCount > 1);
        configureConstraintColumns();
        constraintsTable.revalidate();
        updateConstraintsViewport();
    }

    /** Ajusta la lista del objetivo al nuevo número de variables. */
    private String resizeObjectiveCoefficients(String text, int newCount) {
        String[] existing = text == null || text.trim().isEmpty()
                ? new String[0] : text.trim().split("\\s*,\\s*", -1);
        StringBuilder resized = new StringBuilder();
        for (int variable = 0; variable < newCount; variable++) {
            if (variable > 0) {
                resized.append(", ");
            }
            resized.append(variable < existing.length ? existing[variable] : "0");
        }
        return resized.toString();
    }

    /** Crea una fila de restricción con coeficientes iniciales cero. */
    private Object[] newConstraintRow() {
        Object[] row = new Object[variableCount + 2];
        for (int variable = 0; variable < variableCount; variable++) {
            row[variable] = "0";
        }
        row[variableCount] = "<=";
        row[variableCount + 1] = "";
        return row;
    }

    /** Coloca el editor de relaciones y anchos de columna en sus posiciones actuales. */
    private void configureConstraintColumns() {
        constraintsTable.getColumnModel().getColumn(variableCount).setCellEditor(
                new javax.swing.DefaultCellEditor(new JComboBox<>(new String[] {"<=", ">=", "="})));
        for (int variable = 0; variable < variableCount; variable++) {
            constraintsTable.getColumnModel().getColumn(variable).setPreferredWidth(68);
        }
        constraintsTable.getColumnModel().getColumn(variableCount).setPreferredWidth(82);
        constraintsTable.getColumnModel().getColumn(variableCount + 1).setPreferredWidth(100);
    }

    /** Expande el área visible según las filas y deja desplazamiento para modelos grandes. */
    private void updateConstraintsViewport() {
        if (constraintsScroll == null) {
            return;
        }
        int headerHeight = constraintsTable.getTableHeader().getPreferredSize().height;
        int tableHeight = constraintsViewportHeight(constraintsTable.getRowHeight(), headerHeight);
        constraintsScroll.setPreferredSize(new Dimension(405, tableHeight));
        constraintsScroll.setMinimumSize(new Dimension(405, tableHeight));
        constraintsScroll.revalidate();
        constraintsScroll.repaint();
    }

    private void updateConstraintCountLabel() {
        constraintsCountLabel.setText("Restricciones (" + constraintsModel.getRowCount() + ")");
    }

    /** Reserva ocho filas visibles; las adicionales se consultan con desplazamiento. */
    static int constraintsViewportHeight(int rowHeight, int headerHeight) {
        return headerHeight + 8 * rowHeight + 8;
    }

    /** Agrega una restricción y desplaza la tabla hasta la nueva fila. */
    void addConstraint() {
        if (constraintsTable.isEditing() && !constraintsTable.getCellEditor().stopCellEditing()) {
            JOptionPane.showMessageDialog(null, "Termine de editar la restricción antes de agregar otra.",
                    "No se pudo agregar", JOptionPane.ERROR_MESSAGE);
            return;
        }
        int row = constraintsModel.getRowCount();
        constraintsModel.addRow(newConstraintRow());
        updateConstraintCountLabel();
        constraintsTable.setRowSelectionInterval(row, row);
        updateConstraintsViewport();
        SwingUtilities.invokeLater(() ->
                constraintsTable.scrollRectToVisible(constraintsTable.getCellRect(row, 0, true)));
        statusLabel.setText(" Nueva restricción agregada; complete sus coeficientes y lado derecho.");
    }

    /** Lee el modelo ingresado, ejecuta el simplex y actualiza los resultados o muestra errores. */
    private void solveProblem() {
        invalidateStepReport();
        try {
            ProblemInput input = readProblemFromForm();
            SimplexRevisadoSolver.Result result =
                    SimplexRevisadoSolver.solve(input.objective, input.maximize, input.constraints);
            lastObjective = input.objective.clone();
            lastConstraints = new ArrayList<>(input.constraints);
            StepByStepSolver.Report report = solveMode.getSelectedIndex() == 1
                    ? StepByStepSolver.solve(input.objective, input.maximize, input.constraints) : null;
            if (report != null) {
                lastStepReport = report;
                exportPdfButton.setEnabled(true);
            }
            displayResult(result, report);
            if (solveMode.getSelectedIndex() == 1) {
                stepPanel.showReport(report);
                updateSolutionLayout(true);
                resultTabs.setSelectedIndex(0);
            } else {
                stepPanel.showMessage("Está en modo <b>Solución directa</b>. Cambie a <b>Paso a paso</b> y "
                        + "vuelva a resolver para ver la forma estándar y cada iteración.");
                updateSolutionLayout(false);
                resultTabs.setSelectedIndex(0);
            }
        } catch (IllegalArgumentException | IllegalStateException exception) {
            JOptionPane.showMessageDialog(null, exception.getMessage(), "No se pudo resolver",
                    JOptionPane.ERROR_MESSAGE);
            statusLabel.setText(" Revise los datos del modelo.");
        }
    }

    private ProblemInput readProblemFromForm() {
        if (constraintsTable.isEditing() && !constraintsTable.getCellEditor().stopCellEditing()) {
            throw new IllegalArgumentException("Termine de editar la restricción antes de continuar.");
        }
        if (constraintsModel.getRowCount() == 0) {
            throw new IllegalArgumentException("Agregue al menos una restricción antes de continuar.");
        }
        double[] objective = parseCoefficients(
                objectiveCoefficients.getText(), variableCount, "coeficientes de Z");
        List<SimplexRevisadoSolver.Constraint> constraints = new ArrayList<>();
        for (int row = 0; row < constraintsModel.getRowCount(); row++) {
            double[] coefficients = new double[variableCount];
            for (int column = 0; column < coefficients.length; column++) {
                coefficients[column] = parseNumber(constraintsModel.getValueAt(row, column),
                        "coeficiente de la restricción " + (row + 1));
            }
            Object relationCell = constraintsModel.getValueAt(row, variableCount);
            if (relationCell == null) {
                throw new IllegalArgumentException("Seleccione una relación para la restricción " + (row + 1) + ".");
            }
            SimplexRevisadoSolver.Relation relation;
            String relationText = relationCell.toString().trim();
            if ("<=".equals(relationText)) {
                relation = SimplexRevisadoSolver.Relation.LESS_OR_EQUAL;
            } else if (">=".equals(relationText)) {
                relation = SimplexRevisadoSolver.Relation.GREATER_OR_EQUAL;
            } else if ("=".equals(relationText)) {
                relation = SimplexRevisadoSolver.Relation.EQUAL;
            } else {
                throw new IllegalArgumentException("Relación inválida en la restricción " + (row + 1) + ".");
            }
            double rhs = parseNumber(constraintsModel.getValueAt(row, variableCount + 1),
                    "lado derecho de la restricción " + (row + 1));
            constraints.add(new SimplexRevisadoSolver.Constraint(coefficients, relation, rhs));
        }
        return new ProblemInput(objectiveType.getSelectedIndex() == 0, objective, constraints);
    }

    private void saveProblem() {
        ProblemInput input;
        try {
            input = readProblemFromForm();
        } catch (IllegalArgumentException exception) {
            JOptionPane.showMessageDialog(mainFrame, exception.getMessage(),
                    "No se pudo guardar el problema", JOptionPane.ERROR_MESSAGE);
            return;
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Guardar problema");
        chooser.setFileFilter(new FileNameExtensionFilter("Problemas JSON (*.json)", "json"));
        chooser.setSelectedFile(new java.io.File("problema.json"));
        if (chooser.showSaveDialog(mainFrame) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path path = withJsonExtension(chooser.getSelectedFile().toPath());
        try {
            ProblemJsonService.save(path, input.maximize, input.objective, input.constraints);
            statusLabel.setText(" Problema guardado en " + path.getFileName() + ".");
        } catch (IOException | IllegalArgumentException exception) {
            JOptionPane.showMessageDialog(mainFrame, exception.getMessage(),
                    "No se pudo guardar el problema", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void loadProblem() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Cargar problema");
        chooser.setFileFilter(new FileNameExtensionFilter("Problemas JSON (*.json)", "json"));
        if (chooser.showOpenDialog(mainFrame) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        try {
            ProblemJsonService.ProblemData problem =
                    ProblemJsonService.load(chooser.getSelectedFile().toPath());
            applyProblem(problem);
            statusLabel.setText(" Problema cargado desde " + chooser.getSelectedFile().getName() + ".");
        } catch (IOException | IllegalArgumentException exception) {
            JOptionPane.showMessageDialog(mainFrame, exception.getMessage(),
                    "No se pudo cargar el problema", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void applyProblem(ProblemJsonService.ProblemData problem) {
        if (constraintsTable.isEditing() && !constraintsTable.getCellEditor().stopCellEditing()) {
            throw new IllegalArgumentException("Termine de editar la restricción antes de cargar el problema.");
        }
        double[] objective = problem.getObjective();
        updateVariableCount(objective.length);
        objectiveType.setSelectedIndex(problem.isMaximize() ? 0 : 1);
        objectiveCoefficients.setText(joinNumbers(objective));

        List<SimplexRevisadoSolver.Constraint> constraints = problem.getConstraints();
        Object[][] rows = new Object[constraints.size()][objective.length + 2];
        for (int row = 0; row < constraints.size(); row++) {
            SimplexRevisadoSolver.Constraint constraint = constraints.get(row);
            double[] coefficients = constraint.getCoefficients();
            for (int variable = 0; variable < objective.length; variable++) {
                rows[row][variable] = Double.toString(coefficients[variable]);
            }
            rows[row][objective.length] = relationText(constraint.getRelation());
            rows[row][objective.length + 1] = Double.toString(constraint.getRhs());
        }
        String[] columnNames = new String[objective.length + 2];
        for (int variable = 0; variable < objective.length; variable++) {
            columnNames[variable] = "x" + (variable + 1);
        }
        columnNames[objective.length] = "Relación";
        columnNames[objective.length + 1] = "Lado derecho";
        constraintsModel.setDataVector(rows, columnNames);
        configureConstraintColumns();
        updateConstraintCountLabel();
        updateConstraintsViewport();
        constraintsTable.clearSelection();
        clearResults();
    }

    private void clearResults() {
        lastStepReport = null;
        exportPdfButton.setEnabled(false);
        lastObjective = null;
        lastConstraints = null;
        setSummary("Sin resolver", "—", "—",
                "<html><div style='text-align:center'>Resuelva el modelo para ver los resultados.</div></html>");
        updateSlackCards(new double[0]);
        stepPanel.showMessage("Seleccione un modo y pulse «Resolver modelo» para ver los resultados.");
        updateSolutionLayout(solveMode.getSelectedIndex() == 1);
        graphTab.removeAll();
        graphTab.add(buildPlaceholderTab("La región factible y los vértices aparecerán al resolver."),
                BorderLayout.CENTER);
        sensitivityTab.removeAll();
        sensitivityTab.add(buildPlaceholderTab("Los precios sombra y rangos aparecerán al resolver."),
                BorderLayout.CENTER);
        graphTab.revalidate();
        sensitivityTab.revalidate();
        resultTabs.setSelectedIndex(0);
    }

    private void exportPdf() {
        if (lastStepReport == null) {
            JOptionPane.showMessageDialog(mainFrame,
                    "Resuelva el problema en modo paso a paso antes de exportar.",
                    "No hay solución paso a paso", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        try {
            if (PdfExportService.export(lastStepReport.getPages())) {
                statusLabel.setText(" Reporte enviado a la impresora PDF del sistema.");
            }
        } catch (PrinterException | IllegalArgumentException exception) {
            JOptionPane.showMessageDialog(mainFrame, exception.getMessage(),
                    "No se pudo exportar el PDF", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void invalidateStepReport() {
        lastStepReport = null;
        if (exportPdfButton != null) {
            exportPdfButton.setEnabled(false);
        }
    }

    private static Path withJsonExtension(Path path) {
        String fileName = path.getFileName().toString();
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".json")) {
            return path.resolveSibling(fileName + ".json");
        }
        return path;
    }

    private static String joinNumbers(double[] values) {
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < values.length; index++) {
            text.append(index == 0 ? "" : ", ").append(Double.toString(values[index]));
        }
        return text.toString();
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

    private static final class ProblemInput {
        private final boolean maximize;
        private final double[] objective;
        private final List<SimplexRevisadoSolver.Constraint> constraints;

        private ProblemInput(boolean maximize, double[] objective,
                List<SimplexRevisadoSolver.Constraint> constraints) {
            this.maximize = maximize;
            this.objective = objective;
            this.constraints = constraints;
        }
    }

    /** Presenta el estado óptimo, las variables, el objetivo y las holguras obtenidos. */
    private void displayResult(SimplexRevisadoSolver.Result result, StepByStepSolver.Report report) {
        updateAnalysisTabs(result);
        if (result.getStatus() == SimplexRevisadoSolver.Status.INFEASIBLE) {
            updateSlackCards(new double[0]);
            setSummary("Infactible", "—", "—", "El modelo no tiene solución factible.");
            statusLabel.setText(" El modelo no tiene solución factible.");
            return;
        }
        if (result.getStatus() == SimplexRevisadoSolver.Status.UNBOUNDED) {
            updateSlackCards(new double[0]);
            setSummary("No acotado", "—", "—", "La función objetivo puede mejorar sin límite.");
            statusLabel.setText(" La solución no está acotada.");
            return;
        }

        double[] variables = result.getVariableValues();
        String state = result.hasMultipleOptima() ? "Óptimo múltiple" : "Óptimo";
        if (result.isDegenerate()) {
            state += " (degenerado)";
        }
        StringBuilder variableText = new StringBuilder("<html><div style='text-align:center'>");
        for (int variable = 0; variable < variables.length; variable++) {
            if (variable > 0) {
                variableText.append(variable % 4 == 0 ? "<br>" : "     ");
            }
            variableText.append("x").append(variable + 1).append(": ")
                    .append(format(variables[variable]));
        }
        variableText.append("</div></html>");
        StringBuilder details = new StringBuilder("<html><div style='text-align:center'>");
        double[] slacks = result.getConstraintSlacks();
        updateSlackCards(slacks);
        if (report != null && report.getAlternativeVertex() != null) {
            details.append("<br><b>Hay óptimos múltiples.</b> Otro vértice óptimo: (");
            Fraction[] alternative = report.getAlternativeVertex();
            for (int index = 0; index < alternative.length; index++) {
                details.append(index == 0 ? "" : ", ").append(alternative[index]);
            }
            details.append(") con el mismo Z; todo el segmento entre ambos es óptimo.<br>");
        } else if (report != null && report.hasUnboundedOptimalSet()) {
            details.append("<br><b>Hay óptimos múltiples:</b> existe un rayo de soluciones óptimas.<br>");
        } else if (result.hasMultipleOptima()) {
            details.append("El modelo tiene más de una solución óptima.<br>");
        } else {
            details.append("Las tarjetas muestran el valor de holgura o exceso de cada restricción.<br>");
        }
        details.append("</div></html>");
        setSummary(state, format(result.getObjectiveValue()), variableText.toString(), details.toString());
        statusLabel.setText(" Solución calculada con simplex revisado.");
    }

    /** Muestra cada holgura o exceso en una tarjeta que se expande al espacio disponible. */
    private void updateSlackCards(double[] slacks) {
        slackCardsPanel.removeAll();
        int columns = Math.min(2, slacks.length);
        for (int row = 0; row < slacks.length; row++) {
            String relation = constraintsModel.getValueAt(row, variableCount).toString();
            String kind = "<=".equals(relation) ? "Holgura"
                    : ">=".equals(relation) ? "Exceso" : "Igualdad";
            boolean inequality = "<=".equals(relation) || ">=".equals(relation);
            boolean active = inequality && Math.abs(slacks[row]) <= 1e-8;

            JPanel card = new JPanel(new BorderLayout(0, 7));
            card.setBackground(active ? PALE_BLUE : new Color(250, 252, 255));
            card.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(active ? BLUE : BORDER),
                    BorderFactory.createEmptyBorder(14, 16, 14, 16)));
            JLabel title = new JLabel("Restricción " + (row + 1) + " · " + kind,
                    SwingConstants.CENTER);
            title.setForeground(MUTED);
            title.setFont(title.getFont().deriveFont(Font.BOLD, 15f));
            JLabel value = new JLabel(format(slacks[row]), SwingConstants.CENTER);
            value.setForeground(NAVY);
            value.setFont(value.getFont().deriveFont(Font.BOLD, 27f));
            String statusText;
            if (!inequality) {
                statusText = "Ecuación satisfecha";
            } else if (active) {
                statusText = "Restricción activa";
            } else {
                statusText = "<=".equals(relation) ? "Holgura disponible" : "Exceso disponible";
            }
            JLabel status = new JLabel(statusText, SwingConstants.CENTER);
            status.setForeground(active ? BLUE : MUTED);
            card.add(title, BorderLayout.NORTH);
            card.add(value, BorderLayout.CENTER);
            card.add(status, BorderLayout.SOUTH);
            card.setPreferredSize(new Dimension(180, 130));

            GridBagConstraints c = new GridBagConstraints();
            c.gridx = row % columns;
            c.gridy = row / columns;
            c.gridwidth = row == slacks.length - 1 && slacks.length % columns == 1
                    ? columns : 1;
            c.weightx = 1;
            c.weighty = 1;
            c.fill = GridBagConstraints.BOTH;
            c.insets = new Insets(8, 8, 8, 8);
            slackCardsPanel.add(card, c);
        }
        slackCardsPanel.revalidate();
        slackCardsPanel.repaint();
    }

    /** Actualiza las pestañas de región factible y análisis de sensibilidad. */
    private void updateAnalysisTabs(SimplexRevisadoSolver.Result result) {
        graphTab.removeAll();
        if (lastObjective.length == 2) {
            graphTab.add(new FeasibleRegionChart(lastObjective, lastConstraints, result), BorderLayout.CENTER);
        } else {
            graphTab.add(buildPlaceholderTab(
                    "El método gráfico no aplica para " + lastObjective.length + " variables."),
                    BorderLayout.CENTER);
        }
        graphTab.revalidate();
        graphTab.repaint();

        sensitivityTab.removeAll();
        SimplexRevisadoSolver.Sensitivity sensitivity = result.getSensitivity();
        if (sensitivity == null) {
            sensitivityTab.add(buildPlaceholderTab("El análisis de sensibilidad requiere una solución óptima."),
                    BorderLayout.CENTER);
        } else {
            sensitivityTab.add(buildSensitivityContent(sensitivity), BorderLayout.CENTER);
        }
        sensitivityTab.revalidate();
        sensitivityTab.repaint();
    }

    /** Construye las tablas y notas que muestran toda la información de sensibilidad. */
    Component buildSensitivityContent(SimplexRevisadoSolver.Sensitivity sensitivity) {
        JPanel content = new JPanel();
        content.setBackground(Color.WHITE);
        content.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        content.setLayout(new GridBagLayout());

        JLabel explanation = new JLabel("<html><body style='width:560px'>" + sensitivity.getMessage() + "</body></html>");
        explanation.setForeground(MUTED);
        GridBagConstraints explanationConstraints = new GridBagConstraints();
        explanationConstraints.gridx = 0;
        explanationConstraints.gridy = 0;
        explanationConstraints.gridwidth = 2;
        explanationConstraints.weightx = 1;
        explanationConstraints.fill = GridBagConstraints.HORIZONTAL;
        explanationConstraints.insets = new Insets(0, 4, 8, 4);
        content.add(explanation, explanationConstraints);

        if (!sensitivity.isAvailable()) {
            return content;
        }

        double[] shadowPrices = sensitivity.getShadowPrices();
        Object[][] shadowRows = new Object[shadowPrices.length][2];
        for (int row = 0; row < shadowPrices.length; row++) {
            shadowRows[row][0] = "Restricción " + (row + 1);
            shadowRows[row][1] = format(shadowPrices[row]);
        }
        addSensitivitySection(content, 0, 1, "Precios sombra",
                new String[] {"Restricción", "Precio sombra"}, shadowRows);

        double[] reducedCosts = sensitivity.getReducedCosts();
        Object[][] reducedRows = new Object[reducedCosts.length][2];
        for (int variable = 0; variable < reducedCosts.length; variable++) {
            reducedRows[variable][0] = "x" + (variable + 1);
            reducedRows[variable][1] = format(reducedCosts[variable]);
        }
        addSensitivitySection(content, 1, 1, "Costos reducidos (c - y·A)",
                new String[] {"Variable", "Costo reducido"}, reducedRows);

        double[][] objectiveRanges = sensitivity.getObjectiveCoefficientRanges();
        Object[][] objectiveRows = new Object[objectiveRanges.length][3];
        for (int variable = 0; variable < objectiveRanges.length; variable++) {
            objectiveRows[variable][0] = "x" + (variable + 1);
            objectiveRows[variable][1] = formatBound(objectiveRanges[variable][0]);
            objectiveRows[variable][2] = formatBound(objectiveRanges[variable][1]);
        }
        addSensitivitySection(content, 0, 2, "Rango de coeficientes del objetivo",
                new String[] {"Coeficiente", "Mínimo", "Máximo"}, objectiveRows);

        double[][] rhsRanges = sensitivity.getRhsRanges();
        Object[][] rhsRows = new Object[rhsRanges.length][3];
        for (int row = 0; row < rhsRanges.length; row++) {
            rhsRows[row][0] = "Restricción " + (row + 1);
            rhsRows[row][1] = formatBound(rhsRanges[row][0]);
            rhsRows[row][2] = formatBound(rhsRanges[row][1]);
        }
        addSensitivitySection(content, 1, 2, "Rango de lados derechos",
                new String[] {"Lado derecho", "Mínimo", "Máximo"}, rhsRows);
        addSensitivityNote(content,
                "Los rangos se calculan variando un valor a la vez; dentro del rango del lado derecho, "
                        + "el precio sombra correspondiente permanece válido.");
        addSensitivityInterpretation(content, sensitivity);
        return new JScrollPane(content);
    }

    /** Redacta en palabras qué significa cada precio sombra, costo reducido y rango. */
    private void addSensitivityInterpretation(JPanel content, SimplexRevisadoSolver.Sensitivity sensitivity) {
        StringBuilder text = new StringBuilder("<b>Interpretación</b><ul>");
        double[] shadow = sensitivity.getShadowPrices();
        double[][] rhsRanges = sensitivity.getRhsRanges();
        for (int row = 0; row < shadow.length; row++) {
            String range = "[" + formatBound(rhsRanges[row][0]) + ", " + formatBound(rhsRanges[row][1]) + "]";
            if (shadow[row] == 0) {
                text.append("<li>Restricción ").append(row + 1).append(": precio sombra 0. No limita la solución; "
                        + "su lado derecho puede moverse dentro de ").append(range).append(" sin cambiar Z.</li>");
            } else {
                text.append("<li>Restricción ").append(row + 1).append(": precio sombra ").append(format(shadow[row]))
                        .append(". Por cada unidad que aumente su lado derecho (dentro de ").append(range)
                        .append("), Z ").append(shadow[row] > 0 ? "aumenta " : "disminuye ")
                        .append(format(Math.abs(shadow[row]))).append(".</li>");
            }
        }
        double[] reduced = sensitivity.getReducedCosts();
        double[][] objectiveRanges = sensitivity.getObjectiveCoefficientRanges();
        for (int variable = 0; variable < reduced.length; variable++) {
            text.append("<li>x").append(variable + 1).append(": ");
            if (reduced[variable] == 0) {
                text.append("costo reducido 0 (variable básica, o hay una solución óptima alterna).");
            } else {
                text.append("costo reducido ").append(format(reduced[variable]))
                        .append(". No conviene producirla: forzar una unidad de x").append(variable + 1)
                        .append(" empeora Z en ").append(format(Math.abs(reduced[variable]))).append(".");
            }
            text.append(" La solución óptima no cambia mientras su coeficiente en Z esté entre ")
                    .append(formatBound(objectiveRanges[variable][0])).append(" y ")
                    .append(formatBound(objectiveRanges[variable][1])).append(".</li>");
        }
        text.append("</ul>");
        JLabel label = new JLabel("<html><body style='width:560px'>" + text + "</body></html>");
        label.setForeground(NAVY);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 4;
        c.gridwidth = 2;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(8, 6, 8, 6);
        content.add(label, c);
    }

    /** Agrega una breve explicación debajo de una sección de sensibilidad. */
    private void addSensitivityNote(JPanel content, String text) {
        JLabel note = new JLabel("<html><body style='width:560px'>" + text + "</body></html>");
        note.setForeground(MUTED);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 3;
        c.gridwidth = 2;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(8, 6, 2, 6);
        content.add(note, c);
    }

    /** Agrega una tabla con encabezado a una sección del panel de sensibilidad. */
    private void addSensitivitySection(JPanel content, int gridX, int gridY, String title,
            String[] columns, Object[][] rows) {
        JPanel section = new JPanel(new BorderLayout(0, 8));
        section.setBackground(new Color(250, 252, 255));
        section.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER),
                BorderFactory.createEmptyBorder(10, 12, 12, 12)));
        JLabel heading = new JLabel(title);
        heading.setForeground(NAVY);
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 16f));
        section.add(heading, BorderLayout.NORTH);
        JTable table = new JTable(new DefaultTableModel(rows, columns) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        });
        table.setRowHeight(30);
        table.setFillsViewportHeight(true);
        table.setGridColor(BORDER);
        table.getTableHeader().setReorderingAllowed(false);
        configureSensitivityTable(table);
        JScrollPane tableScroll = new JScrollPane(table);
        tableScroll.setPreferredSize(new Dimension(340, Math.min(190, 31 * (rows.length + 1))));
        tableScroll.getViewport().addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                table.setRowHeight(sensitivityRowHeight(
                        tableScroll.getViewport().getExtentSize().height, table.getRowCount()));
            }
        });
        section.add(tableScroll, BorderLayout.CENTER);

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = gridX;
        c.gridy = gridY;
        c.weightx = 1;
        c.weighty = 1;
        c.fill = GridBagConstraints.BOTH;
        c.insets = new Insets(5, 5, 5, 5);
        content.add(section, c);
    }

    /** Conserva el contraste de selección y centra el contenido de cada tabla de sensibilidad. */
    static void configureSensitivityTable(JTable table) {
        table.setSelectionBackground(PALE_BLUE);
        table.setSelectionForeground(NAVY);
        table.getTableHeader().setBackground(PALE_BLUE);
        table.getTableHeader().setForeground(NAVY);
        DefaultTableCellRenderer centeredRenderer = new DefaultTableCellRenderer();
        centeredRenderer.setHorizontalAlignment(SwingConstants.CENTER);
        table.setDefaultRenderer(Object.class, centeredRenderer);
        table.setDefaultRenderer(String.class, centeredRenderer);
        DefaultTableCellRenderer centeredHeaderRenderer = new DefaultTableCellRenderer();
        centeredHeaderRenderer.setHorizontalAlignment(SwingConstants.CENTER);
        centeredHeaderRenderer.setBackground(PALE_BLUE);
        centeredHeaderRenderer.setForeground(NAVY);
        table.getTableHeader().setDefaultRenderer(centeredHeaderRenderer);
    }

    /** Ajusta filas cortas al espacio disponible sin hacerlas excesivamente grandes. */
    static int sensitivityRowHeight(int availableHeight, int rowCount) {
        if (rowCount <= 0) {
            return 30;
        }
        return Math.max(30, Math.min(56, availableHeight / rowCount));
    }

    /** Convierte límites infinitos o desconocidos en símbolos legibles para la interfaz. */
    private String formatBound(double value) {
        if (value == Double.POSITIVE_INFINITY) {
            return "+∞";
        }
        if (value == Double.NEGATIVE_INFINITY) {
            return "−∞";
        }
        if (Double.isNaN(value)) {
            return "—";
        }
        return format(value);
    }

    /** Actualiza simultáneamente los textos visibles en el resumen del resultado. */
    private void setSummary(String state, String objective, String variables, String details) {
        stateValue.setText(state);
        objectiveValue.setText(objective);
        variablesValue.setText(variables);
        solutionDetails.setText(details);
    }

    /** Lee una lista separada por comas y valida la cantidad de coeficientes esperada. */
    private double[] parseCoefficients(String text, int expectedCount, String fieldName) {
        if (text == null || text.trim().isEmpty()) {
            throw new IllegalArgumentException("Ingrese los " + fieldName + ".");
        }
        String[] parts = text.trim().split("\\s*,\\s*");
        if (parts.length != expectedCount) {
            throw new IllegalArgumentException("Ingrese exactamente " + expectedCount
                    + " valores para los " + fieldName + ", separados por comas.");
        }
        double[] values = new double[parts.length];
        for (int index = 0; index < parts.length; index++) {
            values[index] = parseNumber(parts[index], fieldName);
        }
        return values;
    }

    /** Convierte un valor ingresado en tabla a número finito o genera un mensaje de error. */
    private double parseNumber(Object value, String fieldName) {
        if (value == null || value.toString().trim().isEmpty()) {
            throw new IllegalArgumentException("Ingrese el " + fieldName + ".");
        }
        try {
            double number = Double.parseDouble(value.toString().trim());
            if (Double.isNaN(number) || Double.isInfinite(number)) {
                throw new NumberFormatException();
            }
            return number;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("El " + fieldName + " debe ser un número válido.");
        }
    }

    /** Formatea un número con seis decimales como máximo y elimina ceros innecesarios. */
    static String format(double value) {
        return String.format(Locale.ROOT, "%.6f", value).replaceAll("\\.?0+$", "");
    }
}
