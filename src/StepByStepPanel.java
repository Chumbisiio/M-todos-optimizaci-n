import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

/** Pestaña "Paso a paso": navegador de páginas (anterior / siguiente / saltar a una iteración). */
public class StepByStepPanel extends JPanel {
    private static final Color NAVY = new Color(28, 48, 74);
    private static final Color BLUE = new Color(35, 111, 190);
    private static final Color PALE_BLUE = new Color(232, 242, 253);
    private static final Color MUTED = new Color(78, 96, 116);

    private final JEditorPane viewer = new JEditorPane();
    private final JComboBox<String> pageSelector = new JComboBox<>();
    private final JButton previous = new JButton("◀ Anterior");
    private final JButton next = new JButton("Siguiente ▶");
    private final JLabel counter = new JLabel(" ");
    private final JPanel navigation = new JPanel(new BorderLayout(8, 0));
    private List<StepByStepSolver.Page> pages = List.of();
    private boolean updating;

    /** Crea el panel vacío con un mensaje inicial. */
    public StepByStepPanel() {
        super(new BorderLayout(0, 8));
        setBackground(Color.WHITE);
        setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

        viewer.setContentType("text/html");
        viewer.setEditable(false);
        viewer.setBackground(Color.WHITE);

        previous.setFocusPainted(false);
        next.setFocusPainted(false);
        previous.setBackground(PALE_BLUE);
        previous.setForeground(BLUE);
        next.setBackground(BLUE);
        counter.setForeground(MUTED);
        pageSelector.setMaximumRowCount(16);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        buttons.setOpaque(false);
        buttons.add(previous);
        buttons.add(next);
        buttons.add(counter);
        navigation.setOpaque(false);
        navigation.add(buttons, BorderLayout.WEST);
        navigation.add(pageSelector, BorderLayout.CENTER);

        previous.addActionListener(event -> goTo(pageSelector.getSelectedIndex() - 1));
        next.addActionListener(event -> goTo(pageSelector.getSelectedIndex() + 1));
        pageSelector.addActionListener(event -> {
            if (!updating) {
                render(pageSelector.getSelectedIndex());
            }
        });

        add(navigation, BorderLayout.NORTH);
        add(new JScrollPane(viewer), BorderLayout.CENTER);
        showMessage("Elija el modo <b>Paso a paso</b> y pulse «Resolver modelo» para ver la forma estándar y "
                + "cada iteración del simplex con su justificación.");
    }

    /** Muestra un mensaje centrado y oculta la navegación. */
    public void showMessage(String htmlMessage) {
        pages = List.of();
        navigation.setVisible(false);
        viewer.setText(wrap("<div style='text-align:center;color:#4E6074;margin-top:40px'>" + htmlMessage
                + "</div>"));
        viewer.setCaretPosition(0);
    }

    /** Carga las páginas del reporte y abre la primera (forma estándar). */
    public void showReport(StepByStepSolver.Report report) {
        pages = report.getPages();
        updating = true;
        pageSelector.removeAllItems();
        for (StepByStepSolver.Page page : pages) {
            pageSelector.addItem(page.getTitle());
        }
        updating = false;
        navigation.setVisible(true);
        goTo(0);
    }

    /** Número de páginas cargadas (útil para pruebas). */
    int pageCount() {
        return pages.size();
    }

    /** Texto plano del contenido que se está mostrando (útil para pruebas). */
    String currentHtml() {
        return viewer.getText();
    }

    private void goTo(int index) {
        if (index < 0 || index >= pages.size()) {
            return;
        }
        updating = true;
        pageSelector.setSelectedIndex(index);
        updating = false;
        render(index);
    }

    private void render(int index) {
        if (index < 0 || index >= pages.size()) {
            return;
        }
        viewer.setText(wrap(pages.get(index).getHtml()));
        counter.setText("Paso " + (index + 1) + " de " + pages.size());
        previous.setEnabled(index > 0);
        next.setEnabled(index < pages.size() - 1);
        SwingUtilities.invokeLater(() -> viewer.setCaretPosition(0));
    }

    private static String wrap(String body) {
        return "<html><body style='font-family:SansSerif;font-size:13pt;color:#1C304A;margin:8px'>" + body
                + "</body></html>";
    }

}
