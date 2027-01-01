package cu.ekonova.reportes;

import cu.ekonova.core.Dinero;
import cu.ekonova.core.ReglaNegocioException;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.print.PageFormat;
import java.awt.print.Printable;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Reporte tabular con encabezado normalizado (entidad, titulo, periodo, fecha
 * de impresion), numeracion de paginas, reimpresion por rango y salida por
 * pantalla, archivo o impresora.
 */
public final class Reporte {

    public static final int FILAS_POR_PAGINA = 40;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final String entidad;
    private final String titulo;
    private final String periodo;
    private final String[] columnas;
    private final int[] anchos;
    private final boolean[] derecha;
    private final List<String[]> filas = new ArrayList<>();
    private final List<String> notas = new ArrayList<>();
    private final LocalDateTime fechaImpresion = LocalDateTime.now();
    private final int anchoTotal;

    public Reporte(String entidad, String titulo, String periodo, String[] columnas, int[] anchos,
            boolean[] derecha) {
        if (columnas.length != anchos.length || columnas.length != derecha.length) {
            throw new IllegalArgumentException("Columnas, anchos y alineacion deben coincidir");
        }
        this.entidad = entidad;
        this.titulo = titulo;
        this.periodo = periodo;
        this.columnas = columnas;
        this.anchos = anchos;
        this.derecha = derecha;
        int ancho = columnas.length - 1;
        for (int a : anchos) {
            ancho += a;
        }
        this.anchoTotal = ancho;
    }

    public Reporte fila(Object... valores) {
        if (valores.length != columnas.length) {
            throw new IllegalArgumentException("La fila debe tener " + columnas.length + " valores");
        }
        String[] texto = new String[valores.length];
        for (int i = 0; i < valores.length; i++) {
            Object v = valores[i];
            if (v == null) {
                texto[i] = "";
            } else if (v instanceof BigDecimal numero) {
                texto[i] = Dinero.formato(numero);
            } else {
                texto[i] = String.valueOf(v);
            }
        }
        filas.add(texto);
        return this;
    }

    public Reporte nota(String texto) {
        notas.add(texto);
        return this;
    }

    public List<String[]> filas() {
        return List.copyOf(filas);
    }

    public int totalPaginas() {
        int paginasDatos = Math.max(1, (filas.size() + FILAS_POR_PAGINA - 1) / FILAS_POR_PAGINA);
        return paginasDatos;
    }

    public String texto() {
        return texto(1, totalPaginas());
    }

    public String texto(int desdePagina, int hastaPagina) {
        int total = totalPaginas();
        int desde = Math.max(1, desdePagina);
        int hasta = Math.min(total, hastaPagina);
        if (desde > hasta) {
            throw new ReglaNegocioException("El rango de paginas solicitado no es valido (total: "
                    + total + " paginas)");
        }
        StringBuilder sb = new StringBuilder();
        for (int pagina = desde; pagina <= hasta; pagina++) {
            if (pagina > desde) {
                sb.append('\n');
            }
            encabezado(sb, pagina, total, desde > 1 || hasta < total);
            int inicio = (pagina - 1) * FILAS_POR_PAGINA;
            int fin = Math.min(filas.size(), inicio + FILAS_POR_PAGINA);
            for (int i = inicio; i < fin; i++) {
                sb.append(formatear(filas.get(i))).append('\n');
            }
            if (pagina == total && !notas.isEmpty()) {
                sb.append("-".repeat(anchoTotal)).append('\n');
                for (String nota : notas) {
                    sb.append(nota).append('\n');
                }
            }
            if (pagina == total) {
                sb.append("-".repeat(anchoTotal)).append('\n');
            }
            sb.append(String.format("Pagina %d de %d%n", pagina, total));
        }
        return sb.toString();
    }

    private void encabezado(StringBuilder sb, int pagina, int total, boolean reimpresion) {
        sb.append(entidad.toUpperCase()).append("  ").append("Fecha de impresion: ")
                .append(fechaImpresion.format(FECHA)).append('\n');
        sb.append(titulo.toUpperCase()).append(reimpresion ? "   *** REIMPRESION ***" : "").append('\n');
        sb.append("Periodo: ").append(periodo == null ? "-" : periodo).append('\n');
        sb.append("=".repeat(anchoTotal)).append('\n');
        sb.append(formatear(columnas)).append('\n');
        sb.append("-".repeat(anchoTotal)).append('\n');
    }

    private String formatear(String[] valores) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < valores.length; i++) {
            String valor = valores[i] == null ? "" : valores[i];
            if (valor.length() > anchos[i]) {
                valor = valor.substring(0, Math.max(0, anchos[i] - 1)) + ".";
            }
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(derecha[i]
                    ? String.format("%" + anchos[i] + "s", valor)
                    : String.format("%-" + anchos[i] + "s", valor));
        }
        return sb.toString();
    }

    public Path guardar(Path directorio) {
        try {
            Files.createDirectories(directorio);
            String nombre = titulo.toLowerCase().replaceAll("[^a-z0-9]+", "-")
                    + "-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".txt";
            Path destino = directorio.resolve(nombre);
            Files.writeString(destino, texto(), StandardCharsets.UTF_8);
            return destino;
        } catch (IOException e) {
            throw new ReglaNegocioException("No se pudo guardar el reporte: " + e.getMessage(), e);
        }
    }

    /**
     * Impresion fisica del reporte; falla con un mensaje claro si no hay
     * impresora.
     */
    public void imprimir() {
        PrinterJob trabajo = PrinterJob.getPrinterJob();
        trabajo.setPrintable(new Printable() {
            @Override
            public int print(Graphics graphics, PageFormat formato, int indicePagina) {
                if (indicePagina >= totalPaginas()) {
                    return Printable.NO_SUCH_PAGE;
                }
                Graphics2D g = (Graphics2D) graphics;
                g.translate(formato.getImageableX(), formato.getImageableY());
                g.setFont(new java.awt.Font("Monospaced", java.awt.Font.PLAIN, 9));
                String pagina = texto(indicePagina + 1, indicePagina + 1);
                int y = 12;
                for (String linea : pagina.split("\n")) {
                    g.drawString(linea, 0, y);
                    y += 11;
                }
                return Printable.PAGE_EXISTS;
            }
        });
        if (java.awt.GraphicsEnvironment.isHeadless()) {
            throw new ReglaNegocioException("No hay entorno grafico para imprimir. Guarde el reporte como archivo "
                    + "o consultelo por pantalla.");
        }
        if (!trabajo.printDialog()) {
            throw new ReglaNegocioException("Impresion cancelada por el usuario");
        }
        try {
            trabajo.print();
        } catch (PrinterException e) {
            throw new ReglaNegocioException("No se pudo imprimir: " + e.getMessage(), e);
        }
    }
}
