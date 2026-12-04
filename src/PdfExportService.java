import java.awt.Dimension;
import java.awt.print.PageFormat;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import javax.print.PrintService;
import javax.swing.JEditorPane;

/** Envía el reporte completo a una impresora PDF instalada en el sistema. */
public final class PdfExportService {
    private PdfExportService() {
    }

    public static boolean export(List<StepByStepSolver.Page> pages) throws PrinterException {
        if (pages == null || pages.isEmpty()) {
            throw new IllegalArgumentException("Primero resuelva un problema en modo paso a paso.");
        }

        PrintService pdfPrinter = findPdfPrinter();
        if (pdfPrinter == null) {
            throw new PrinterException("No se encontró una impresora PDF. En Windows, habilite "
                    + "«Microsoft Print to PDF» e inténtelo de nuevo.");
        }

        PrinterJob job = PrinterJob.getPrinterJob();
        job.setPrintService(pdfPrinter);
        job.setJobName("Simplex Revisado - Solución paso a paso");

        JEditorPane document = new JEditorPane();
        document.setContentType("text/html");
        document.setEditable(false);
        document.setText(buildReportHtml(pages));
        document.setSize(new Dimension(1000, 1200));

        PageFormat pageFormat = job.defaultPage();
        pageFormat.setOrientation(PageFormat.LANDSCAPE);
        job.setPrintable(document.getPrintable(
                new MessageFormat("Simplex Revisado - Solución paso a paso"),
                new MessageFormat("Página {0}")), pageFormat);
        if (!job.printDialog()) {
            return false;
        }
        job.print();
        return true;
    }

    private static PrintService findPdfPrinter() {
        for (PrintService service : PrinterJob.lookupPrintServices()) {
            String name = service.getName().toLowerCase(Locale.ROOT);
            if (name.contains("pdf")) {
                return service;
            }
        }
        return null;
    }

    private static String buildReportHtml(List<StepByStepSolver.Page> pages) {
        StringBuilder html = new StringBuilder("<html><body style='font-family:SansSerif;"
                + "font-size:11pt;color:#1C304A;margin:16px'>");
        for (int index = 0; index < pages.size(); index++) {
            if (index > 0) {
                html.append("<hr>");
            }
            html.append(pages.get(index).getHtml());
        }
        return html.append("</body></html>").toString();
    }
}
