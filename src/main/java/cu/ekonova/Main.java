package cu.ekonova;

import cu.ekonova.cli.Cli;
import cu.ekonova.config.Config;
import cu.ekonova.fx.EkonovaFxApp;
import cu.ekonova.contabilidad.Periodo;
import cu.ekonova.web.WebServer;

import java.util.Arrays;

/**
 * Punto de entrada del sistema contable Ekonova.
 */
public final class Main {

    public static void main(String[] args) {
        Config config = Config.desde(args);
        boolean web = Arrays.asList(args).contains("--web");
        boolean cli = Arrays.asList(args).contains("--cli");
        String reporte = argumento(args, "--reporte=");

        if (web) {
            iniciarWeb(config);
            return;
        }
        if (cli) {
            try (Aplicacion app = new Aplicacion(config)) {
                if (config.demo()) {
                    Demo.cargar(app);
                }
                new Cli(app).ejecutar();
            }
            return;
        }
        if (reporte != null) {
            try (Aplicacion app = new Aplicacion(config)) {
                if (config.demo()) {
                    Demo.cargar(app);
                }
                System.out.println(imprimirReporte(app, reporte));
            }
            return;
        }
        EkonovaFxApp.lanzar(args);
    }

    private static void iniciarWeb(Config config) {
        try (Aplicacion app = new Aplicacion(config)) {
            System.out.println("Ekonova - Sistema contable-financiero (Resolucion 340/2004)");
            System.out.println("Empresa: " + app.entidad() + " | Datos: " + config.datos());
            Periodo periodo = app.periodos.vigente();
            System.out.println("Periodo vigente: " + periodo.descripcion());
            if (config.demo()) {
                Demo.cargar(app);
            }
            WebServer servidor = new WebServer(app);
            Runtime.getRuntime().addShutdownHook(new Thread(servidor::detener));
            servidor.iniciar();
            try {
                Thread.currentThread().join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public static String imprimirReporte(Aplicacion app, String solicitud) {
        String[] partes = solicitud.split(":");
        String tipo = partes[0].toLowerCase();
        Periodo p = app.periodos.vigente();
        return switch (tipo) {
            case "balance" ->
                app.reportes.balanceGeneral(p.ejercicio(), p.mes()).texto();
            case "resultados" ->
                app.reportes.estadoResultados(p.ejercicio(), p.mes()).texto();
            case "comprobacion" ->
                app.reportes.balanceComprobacion(p.ejercicio(), p.mes()).texto();
            case "comprobantes" ->
                app.reportes.edicionComprobantes(p.ejercicio(), p.mes()).texto();
            case "listado" ->
                app.reportes.listadoComprobantes(p.ejercicio(), p.mes()).texto();
            case "mayor" ->
                app.reportes.consultaMayor(partes.length > 1 ? partes[1] : "101",
                p.ejercicio(), p.mes()).texto();
            case "historico" ->
                app.reportes.ficheroHistorico("101", "999", p.ejercicio(), 1, p.mes()).texto();
            case "inventario" ->
                app.inventario.reporteProductos().texto();
            case "vacaciones" ->
                app.nomina.submayorVacaciones().texto();
            case "edades" ->
                app.cobros.reporteEdades("CXC", java.time.LocalDate.now()).texto();
            case "activos" ->
                app.activos.consecutivo().texto();
            case "auditoria" -> {
                StringBuilder sb = new StringBuilder();
                app.auditoria.listar(50).forEach(r -> sb.append(r.fecha()).append(" ").append(r.usuario())
                        .append(" ").append(r.proceso()).append(" ").append(r.detalle()).append('\n'));
                yield sb.toString();
            }
            default ->
                throw new IllegalArgumentException("Reporte desconocido: " + tipo);
        };
    }

    private static String argumento(String[] args, String prefijo) {
        for (String a : args) {
            if (a.startsWith(prefijo)) {
                return a.substring(prefijo.length());
            }
        }
        return null;
    }
}
