package cu.ekonova.cli;

import cu.ekonova.Aplicacion;
import cu.ekonova.contabilidad.Comprobante;
import cu.ekonova.contabilidad.Partida;
import cu.ekonova.contabilidad.Periodo;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import cu.ekonova.facturacion.FacturacionService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

/**
 * Consola de operaciones para uso monousuario o para administracion del
 * servidor.
 */
public final class Cli {

    private final Aplicacion app;
    private final Scanner scanner = new Scanner(System.in);
    private Usuario usuario;

    public Cli(Aplicacion app) {
        this.app = app;
    }

    public void ejecutar() {
        if (!iniciarSesion()) {
            return;
        }
        boolean salir = false;
        while (!salir) {
            System.out.println();
            System.out.println("=== EKONOVA - MENU PRINCIPAL ===");
            System.out.println("1. Estado del periodo        2. Plan de cuentas");
            System.out.println("3. Nuevo comprobante         4. Comprobantes y posteo");
            System.out.println("5. Consulta al Mayor         6. Balance de comprobacion");
            System.out.println("7. Cierre mensual            8. Reportes");
            System.out.println("9. Inventario               10. Facturacion");
            System.out.println("11. Cobros y pagos          12. Activos fijos");
            System.out.println("13. Nominas                 14. Salvas");
            System.out.println("15. Auditoria               16. Ayuda");
            System.out.println("0. Salir");
            String opcion = leer("Opcion: ");
            try {
                switch (opcion) {
                    case "1" ->
                        estado();
                    case "2" ->
                        cuentas();
                    case "3" ->
                        nuevoComprobante();
                    case "4" ->
                        comprobantes();
                    case "5" ->
                        mayor();
                    case "6" ->
                        System.out.println(app.reportes.balanceComprobacion(
                                app.periodos.vigente().ejercicio(), app.periodos.vigente().mes()).texto());
                    case "7" ->
                        cierre();
                    case "8" ->
                        reportes();
                    case "9" ->
                        inventario();
                    case "10" ->
                        facturacion();
                    case "11" ->
                        cobros();
                    case "12" ->
                        activos();
                    case "13" ->
                        nominas();
                    case "14" ->
                        salvas();
                    case "15" ->
                        app.auditoria.listar(30).forEach(r -> System.out.println(
                                r.fecha() + " " + r.usuario() + " " + r.proceso() + " " + r.detalle()));
                    case "16" ->
                        ayuda();
                    case "0" ->
                        salir = true;
                    default ->
                        System.out.println("Opcion no valida");
                }
            } catch (ReglaNegocioException e) {
                System.out.println("AVISO: " + e.getMessage());
            } catch (RuntimeException e) {
                System.out.println("ERROR: " + e.getMessage());
            }
        }
    }

    private boolean iniciarSesion() {
        System.out.println("=== EKONOVA ===");
        for (int intento = 1; intento <= 3; intento++) {
            String login = leer("Usuario: ");
            String clave = leer("Clave: ");
            try {
                usuario = app.autenticar(login, clave);
                System.out.println("Bienvenido " + usuario.nombre() + " (" + usuario.rol() + ")");
                return true;
            } catch (ReglaNegocioException e) {
                System.out.println(e.getMessage());
            }
        }
        return false;
    }

    private void estado() {
        Periodo p = app.periodos.vigente();
        System.out.println("Entidad: " + app.entidad());
        System.out.println("Periodo vigente: " + p.descripcion());
        System.out.println("Comprobantes sin postear: " + app.comprobantes.contarSinPostear(p.ejercicio(), p.mes()));
        System.out.println("Modulos pendientes de cierre: "
                + String.join(", ", app.periodos.modulosPendientesCierre(p.ejercicio(), p.mes())));
    }

    private void cuentas() {
        app.cuentas.afectables().forEach(c -> System.out.printf("%-6s %-60s %s%n",
                c.codigo(), c.nombre(), c.naturaleza()));
    }

    private void nuevoComprobante() {
        LocalDate fecha = LocalDate.parse(leer("Fecha (AAAA-MM-DD): "));
        String documento = leer("Numero de documento primario: ");
        String descripcion = leer("Descripcion: ");
        String moneda = leer("Moneda (CUP/USD/MLC): ");
        List<Partida> partidas = new ArrayList<>();
        System.out.println("Capture las partidas; deje la cuenta vacia para terminar.");
        while (true) {
            String cuenta = leer("Cuenta: ");
            if (cuenta.isBlank()) {
                break;
            }
            String detalle = leer("Detalle: ");
            BigDecimal debe = new BigDecimal(leer("Debito: ").replace(",", "."));
            BigDecimal haber = new BigDecimal(leer("Credito: ").replace(",", "."));
            partidas.add(Partida.de(cuenta, detalle, debe, haber));
        }
        Comprobante c = app.comprobantes.crear(usuario, fecha, "OPERACION", documento, descripcion, moneda, partidas);
        System.out.println("Comprobante creado: " + c.id() + " estado " + c.estado()
                + " diferencia " + c.diferencia());
    }

    private void comprobantes() {
        Periodo p = app.periodos.vigente();
        List<Comprobante> lista = app.comprobantes.listar(p.ejercicio(), p.mes(), null);
        lista.forEach(c -> System.out.printf("%-8s %-10s %-12s %-16s %12s %s%n", c.numeroTexto(), c.fecha(),
                c.tipo(), c.documento(), c.totalDebe(), c.estado()));
        String id = leer("Id a postear (vacio para salir): ");
        if (!id.isBlank()) {
            Comprobante c = app.comprobantes.postear(usuario, Long.parseLong(id));
            System.out.println("Posteado con numero " + c.numeroTexto());
        }
    }

    private void mayor() {
        String cuenta = leer("Cuenta: ");
        Periodo p = app.periodos.vigente();
        System.out.println(app.reportes.consultaMayor(cuenta, p.ejercicio(), p.mes()).texto());
    }

    private void cierre() {
        Periodo p = app.periodos.vigente();
        System.out.println(app.cierres.estado(p.ejercicio(), p.mes()));
        if ("s".equalsIgnoreCase(leer("Ejecutar cierre mensual? (s/n): "))) {
            app.cierres.cerrarMensual(usuario, true);
            System.out.println("Cierre mensual ejecutado");
        }
    }

    private void reportes() {
        System.out.println("1 Balance general  2 Estado de resultados  3 Edicion de comprobantes  "
                + "4 Listado de comprobantes  5 Historico");
        String opcion = leer("Reporte: ");
        Periodo p = app.periodos.vigente();
        String texto = switch (opcion) {
            case "1" ->
                app.reportes.balanceGeneral(p.ejercicio(), p.mes()).texto();
            case "2" ->
                app.reportes.estadoResultados(p.ejercicio(), p.mes()).texto();
            case "3" ->
                app.reportes.edicionComprobantes(p.ejercicio(), p.mes()).texto();
            case "4" ->
                app.reportes.listadoComprobantes(p.ejercicio(), p.mes()).texto();
            case "5" ->
                app.reportes.ficheroHistorico("101", "999", p.ejercicio(), 1, p.mes()).texto();
            default ->
                "Reporte no valido";
        };
        System.out.println(texto);
    }

    private void inventario() {
        app.inventario.productos().forEach(p -> System.out.printf("%-8s %-30s %-8s %10s %14s%n",
                p.codigo(), p.nombre(), p.unidad(), p.existencia(), p.importe()));
        System.out.println("1 Entrada  2 Salida  3 Postear lote");
        String opcion = leer("Opcion: ");
        if (opcion.equals("1") || opcion.equals("2")) {
            String producto = leer("Producto: ");
            BigDecimal cantidad = new BigDecimal(leer("Cantidad: "));
            String documento = leer("Documento: ");
            var p = app.inventario.producto(producto);
            long lote = app.inventario.capturarLote(usuario, opcion.equals("1") ? "ENTRADA" : "SALIDA",
                    LocalDate.now(), List.of(new cu.ekonova.inventario.InventarioService.EntradaMovimiento(
                    p.almacen(), producto, documento, 1, cantidad, null, null, null, "501")));
            System.out.println("Lote " + lote + " capturado");
        } else if (opcion.equals("3")) {
            long lote = Long.parseLong(leer("Lote: "));
            app.inventario.postearLote(usuario, lote);
            System.out.println("Lote posteado");
        }
    }

    private void facturacion() {
        String cliente = leer("Cliente: ");
        String producto = leer("Producto: ");
        BigDecimal cantidad = new BigDecimal(leer("Cantidad: "));
        BigDecimal precio = new BigDecimal(leer("Precio: "));
        FacturacionService.Linea linea = new FacturacionService.Linea(producto, producto, cantidad, precio,
                BigDecimal.ZERO);
        var f = app.facturacion.emitir(usuario, cliente, LocalDate.now(), LocalDate.now().plusDays(30),
                List.of(linea), BigDecimal.ZERO);
        System.out.println("Factura " + f.numero() + " por " + f.total());
    }

    private void cobros() {
        System.out.println(app.cobros.reporteEdades("CXC", LocalDate.now()).texto());
        if ("s".equalsIgnoreCase(leer("Registrar cobro? (s/n): "))) {
            String tercero = leer("Cliente: ");
            BigDecimal importe = new BigDecimal(leer("Importe: "));
            String documento = leer("Documento: ");
            app.cobros.cobrar(usuario, tercero, documento, LocalDate.now(), importe, "102", null);
            System.out.println("Cobro registrado");
        }
    }

    private void activos() {
        app.activos.activos().forEach(a -> System.out.printf("%-10s %-40s %12s %12s%n",
                a.inventario(), a.descripcion(), a.valorInicial(), a.depreciacionAcum()));
        if ("s".equalsIgnoreCase(leer("Ejecutar depreciacion del periodo? (s/n): "))) {
            Periodo p = app.periodos.vigente();
            app.activos.depreciar(usuario, p.ejercicio(), p.mes());
            System.out.println("Depreciacion ejecutada");
        }
    }

    private void nominas() {
        app.nomina.trabajadores().forEach(t -> System.out.printf("%-6s %-30s %12s %8s %8s%n",
                t.codigo(), t.nombre(), t.salarioBase(), t.diasVacaciones(), t.importeVacaciones()));
        if ("s".equalsIgnoreCase(leer("Calcular nomina de sueldos? (s/n): "))) {
            List<cu.ekonova.nomina.NominaService.Entrada> entradas = new ArrayList<>();
            for (var t : app.nomina.trabajadores()) {
                entradas.add(new cu.ekonova.nomina.NominaService.Entrada(t.codigo(), BigDecimal.valueOf(30), null));
            }
            var n = app.nomina.calcular(usuario, "SUELDO", LocalDate.now(), entradas);
            System.out.println("Nomina " + n.id() + " por " + n.total());
        }
    }

    private void salvas() {
        var ruta = app.respaldos.salvar(usuario, "MANUAL");
        System.out.println("Salva creada en " + ruta);
        app.respaldos.historial().forEach(s -> System.out.println(s.fecha() + " " + s.tipo() + " " + s.ruta()));
    }

    private void ayuda() {
        app.db.lista("SELECT proceso, titulo, contenido FROM ayuda ORDER BY proceso",
                rs -> rs.getString(1) + " - " + rs.getString(2) + "\n  " + rs.getString(3))
                .forEach(System.out::println);
    }

    private String leer(String mensaje) {
        System.out.print(mensaje);
        return scanner.hasNextLine() ? scanner.nextLine().trim() : "";
    }
}
