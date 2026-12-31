package cu.ekonova;

import cu.ekonova.activos.ActivosService;
import cu.ekonova.caja.CajaService;
import cu.ekonova.cobros.CobrosService;
import cu.ekonova.config.Config;
import cu.ekonova.contabilidad.Periodo;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import cu.ekonova.facturacion.FacturacionService;
import cu.ekonova.inventario.InventarioService;
import cu.ekonova.nomina.NominaService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModulosTest {

    @TempDir
    Path temp;

    private Aplicacion app;
    private Usuario usuario;

    @BeforeEach
    void abrir() {
        app = new Aplicacion(new Config(temp, "Empresa de prueba", 0, false));
        usuario = app.sistema();
    }

    @AfterEach
    void cerrar() {
        app.close();
    }

    @Test
    void inventarioCalculaCostoPromedioYFacturaDescuentaExistencias() {
        app.inventario.crearAlmacen(usuario, "T1", "Almacen de prueba");
        app.inventario.crearProducto(usuario, "X1", "Producto X", "UND", "T1", "111");
        app.inventario.abrirProducto(usuario, "X1", new BigDecimal("10"), new BigDecimal("1000"));
        app.inventario.cerrarAperturaAlmacen(usuario, "T1");

        long lote = app.inventario.capturarLote(usuario, "ENTRADA", LocalDate.now(),
                List.of(new InventarioService.EntradaMovimiento("T1", "X1", "E-1", 1,
                        new BigDecimal("10"), new BigDecimal("200"), null, null, "202")));
        app.inventario.postearLote(usuario, lote);
        InventarioService.Producto producto = app.inventario.producto("X1");
        assertEquals(0, producto.existencia().compareTo(new BigDecimal("20")));
        assertEquals(0, producto.importe().compareTo(new BigDecimal("1200.00")));
        assertEquals(0, producto.precioUnitario().compareTo(new BigDecimal("60.00")));

        long salida = app.inventario.capturarLote(usuario, "SALIDA", LocalDate.now(),
                List.of(new InventarioService.EntradaMovimiento("T1", "X1", "S-1", 1,
                        new BigDecimal("5"), null, null, null, "501")));
        app.inventario.postearLote(usuario, salida);
        producto = app.inventario.producto("X1");
        assertEquals(0, producto.existencia().compareTo(new BigDecimal("15")));
        assertEquals(0, producto.importe().compareTo(new BigDecimal("900.00")));

        FacturacionService.Factura factura = app.facturacion.emitir(usuario, "CLI001", LocalDate.now(),
                LocalDate.now().plusDays(30), List.of(new FacturacionService.Linea("X1", "Producto X",
                        new BigDecimal("2"), new BigDecimal("100"), BigDecimal.ZERO)), BigDecimal.ZERO);
        assertEquals(0, factura.total().compareTo(new BigDecimal("200.00")));
        assertEquals(0, app.inventario.producto("X1").existencia().compareTo(new BigDecimal("13")));

        List<CobrosService.Documento> pendientes = app.cobros.documentos("CXC", "CLI001", true);
        assertFalse(pendientes.isEmpty());
        assertEquals(0, pendientes.get(0).pendiente().compareTo(new BigDecimal("200.00")));

        app.cobros.cobrar(usuario, "CLI001", "C-1", LocalDate.now(), new BigDecimal("200"), "102", null);
        assertTrue(app.cobros.documentos("CXC", "CLI001", true).stream()
                .allMatch(d -> d.pendiente().signum() == 0));
    }

    @Test
    void activosDepreciacionLinealYNominaConRetenciones() {
        long activoId = app.activos.cargar(usuario, "AF-1", "Maquina", "Produccion", "121",
                new BigDecimal("12000"), BigDecimal.ZERO, 12, LocalDate.now(), "MAQUINA", "122");
        Periodo periodo = app.periodos.vigente();
        app.activos.depreciar(usuario, periodo.ejercicio(), periodo.mes());
        ActivosService.Activo activo = app.activos.activo(activoId);
        assertEquals(0, activo.depreciacionAcum().compareTo(new BigDecimal("1000.00")));
        assertEquals(0, activo.valorNeto().compareTo(new BigDecimal("11000.00")));

        app.nomina.crearTrabajador(usuario, "T001", "Ana Perez", new BigDecimal("3000"), "TECNICO");
        app.nomina.crearRetencion(usuario, "T001", "AVERIA", new BigDecimal("100"));
        NominaService.Nomina nomina = app.nomina.calcular(usuario, "SUELDO", LocalDate.now(),
                List.of(new NominaService.Entrada("T001", new BigDecimal("30"), null)));
        assertEquals(0, nomina.total().compareTo(new BigDecimal("3000.00")));
        NominaService.Detalle detalle = app.nomina.detalles(nomina.id()).get(0);
        assertEquals(0, detalle.seguridadSocial().compareTo(new BigDecimal("150.00")));
        assertEquals(0, detalle.otros().compareTo(new BigDecimal("100.00")));
        assertEquals(0, detalle.neto().compareTo(new BigDecimal("2750.00")));
        assertEquals(0, app.nomina.trabajador("T001").diasVacaciones().compareTo(new BigDecimal("2.50")));
        assertEquals(0, app.nomina.trabajador("T001").importeVacaciones()
                .compareTo(new BigDecimal("272.70")));

        assertThrows(ReglaNegocioException.class, () -> app.nomina.calcular(usuario, "SUELDO",
                LocalDate.now(), List.of(new NominaService.Entrada("T001", new BigDecimal("0"), null))));
    }

    @Test
    void conciliacionBancariaDetectaDiferencias() {
        app.caja.crearCuenta(usuario, "Banco de prueba", "123", "CUP", "102", new BigDecimal("1000"));
        long cuenta = app.caja.cuentas().get(0).id();
        app.caja.registrarMovimiento(usuario, cuenta, LocalDate.now(), "M-1", "Ingreso", "INGRESO",
                new BigDecimal("500"), "401");
        CajaService.Conciliacion conciliacion = app.caja.conciliar(usuario, cuenta, LocalDate.now(),
                new BigDecimal("1500"), app.caja.movimientos(cuenta, LocalDate.now().withDayOfMonth(1),
                        LocalDate.now()).stream().map(CajaService.MovimientoBanco::id).toList());
        assertEquals("CUADRADA", conciliacion.estado());
    }
}
