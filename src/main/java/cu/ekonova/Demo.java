package cu.ekonova;

import cu.ekonova.contabilidad.Comprobante;
import cu.ekonova.contabilidad.Partida;
import cu.ekonova.contabilidad.Periodo;
import cu.ekonova.core.Dinero;
import cu.ekonova.core.Usuario;
import cu.ekonova.facturacion.FacturacionService;
import cu.ekonova.inventario.InventarioService;
import cu.ekonova.nomina.NominaService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Datos de demostracion para probar todos los modulos. */
public final class Demo {

    private Demo() {
    }

    public static void cargar(Aplicacion app) {
        if (app.db.existe("SELECT COUNT(*) FROM comprobante")) {
            System.out.println("[demo] La base ya tiene comprobantes; no se cargan datos de ejemplo.");
            return;
        }
        Usuario u = app.sistema();
        try {
            Periodo p = app.periodos.vigente();
            LocalDate inicio = p.inicio();
            LocalDate hoy = LocalDate.now();

            app.inventario.crearAlmacen(u, "DEMO1", "Almacen de demostracion");
            app.inventario.crearProducto(u, "P001", "Caja de refrescos", "CAJA", "DEMO1", "111");
            app.inventario.crearProducto(u, "P002", "Bolsa de cafe", "BOLSA", "DEMO1", "111");
            app.inventario.abrirProducto(u, "P001", BigDecimal.valueOf(100), BigDecimal.valueOf(20000));
            app.inventario.abrirProducto(u, "P002", BigDecimal.valueOf(200), BigDecimal.valueOf(20000));
            app.inventario.cerrarAperturaAlmacen(u, "DEMO1");

            app.db.ejecutar("INSERT INTO trabajador (codigo, nombre, salario_base, categoria, activo) "
                    + "VALUES ('T001','Ana Perez',5000,'CONTADOR',TRUE)");
            app.db.ejecutar("INSERT INTO trabajador (codigo, nombre, salario_base, categoria, activo) "
                    + "VALUES ('T002','Luis Gomez',4000,'ALMACENERO',TRUE)");

            app.activos.cargar(u, "AF-001", "Camion de reparto", "Transporte", "121",
                    BigDecimal.valueOf(120000), BigDecimal.ZERO, 60, inicio.minusYears(1), "VEHICULO", "122");

            List<Partida> saldos = List.of(
                    Partida.de("101", "Saldo inicial de caja", BigDecimal.valueOf(50000), BigDecimal.ZERO),
                    Partida.de("102", "Saldo inicial de banco", BigDecimal.valueOf(150000), BigDecimal.ZERO),
                    Partida.de("111", "Saldo inicial de inventario", BigDecimal.valueOf(40000), BigDecimal.ZERO),
                    Partida.de("121", "Saldo inicial de activos fijos", BigDecimal.valueOf(120000), BigDecimal.ZERO),
                    Partida.de("301", "Capital inicial", BigDecimal.ZERO, BigDecimal.valueOf(360000)));
            Comprobante apertura = app.comprobantes.crearSistema(u, inicio, "APERTURA", "APERTURA-DEMO",
                    "Apertura de saldos de demostracion", "CUP", saldos);
            app.comprobantes.postearSistema(u, apertura.id());

            app.caja.crearCuenta(u, "Banco Metropolitano", "001-234-567", "CUP", "102",
                    BigDecimal.valueOf(150000));

            long facturaId = app.facturacion.emitir(u, "CLI001", hoy, hoy.plusDays(30),
                    List.of(new FacturacionService.Linea("P001", "Caja de refrescos", BigDecimal.valueOf(10),
                            BigDecimal.valueOf(300), BigDecimal.ZERO)), BigDecimal.ZERO).id();
            app.facturacion.emitir(u, "CLI002", hoy, hoy.plusDays(15),
                    List.of(new FacturacionService.Linea("P002", "Bolsa de cafe", BigDecimal.valueOf(20),
                            BigDecimal.valueOf(150), BigDecimal.ZERO)), BigDecimal.ZERO);

            long documento = app.db.largo("SELECT id FROM documento WHERE origen = 'FACTURA' AND referencia_id = ?",
                    facturaId);
            app.cobros.cobrar(u, "CLI001", "COBRO-001", hoy, BigDecimal.valueOf(3000),
                    "102", List.of(new cu.ekonova.cobros.CobrosService.Aplicacion(documento,
                            BigDecimal.valueOf(3000))));

            app.cobros.registrarCxP(u, "PRV001", "FAC-P-001", hoy, hoy.plusDays(30),
                    BigDecimal.valueOf(5000), "CUP", "503");

            app.nomina.calcular(u, "SUELDO", hoy, List.of(
                    new NominaService.Entrada("T001", BigDecimal.valueOf(30), null),
                    new NominaService.Entrada("T002", BigDecimal.valueOf(30), null)));

            app.activos.depreciar(u, p.ejercicio(), p.mes());

            app.caja.registrarMovimiento(u, app.caja.cuentas().get(0).id(), hoy, "TR-001",
                    "Pago de servicios generales", "EGRESO", BigDecimal.valueOf(1200), "503");

            long cuentaBanco = app.caja.cuentas().get(0).id();
            app.caja.conciliar(u, cuentaBanco, hoy, BigDecimal.valueOf(151800),
                    app.caja.movimientos(cuentaBanco, inicio, hoy).stream()
                            .map(cu.ekonova.caja.CajaService.MovimientoBanco::id).toList());

            app.auditoria.registrar(u, "DEMO.CARGAR", "sistema", null,
                    "Datos de demostracion cargados: facturas, cobros, nominas, depreciacion y conciliacion");
            System.out.println("[demo] Datos de demostracion cargados correctamente.");
        } catch (RuntimeException e) {
            System.out.println("[demo] No se pudieron cargar todos los datos de ejemplo: " + e.getMessage());
        }
    }

}
