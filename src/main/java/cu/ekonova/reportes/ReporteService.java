package cu.ekonova.reportes;

import cu.ekonova.contabilidad.Comprobante;
import cu.ekonova.contabilidad.ComprobanteService;
import cu.ekonova.contabilidad.Cuenta;
import cu.ekonova.contabilidad.CuentaService;
import cu.ekonova.contabilidad.MayorService;
import cu.ekonova.contabilidad.MayorService.BalanceComprobacion;
import cu.ekonova.contabilidad.MayorService.FicheroCuenta;
import cu.ekonova.contabilidad.MayorService.MayorCuenta;
import cu.ekonova.contabilidad.MayorService.MesMayor;
import cu.ekonova.contabilidad.MayorService.MovimientoHistorico;
import cu.ekonova.contabilidad.Partida;
import cu.ekonova.core.Dinero;
import cu.ekonova.db.Db;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Construccion de los reportes basicos exigidos al modulo de Contabilidad.
 */
public final class ReporteService {

    private final Db db;
    private final MayorService mayor;
    private final CuentaService cuentas;
    private final ComprobanteService comprobantes;

    public ReporteService(Db db, MayorService mayor, CuentaService cuentas, ComprobanteService comprobantes) {
        this.db = db;
        this.mayor = mayor;
        this.cuentas = cuentas;
        this.comprobantes = comprobantes;
    }

    public String entidad() {
        return db.uno("SELECT nombre FROM empresa WHERE id = 1", rs -> rs.getString(1)).orElse("Entidad");
    }

    public String periodoTexto(int ejercicio, int mes) {
        return String.format("Enero a %s de %d", mesNombre(mes), ejercicio);
    }

    public static String mesNombre(int mes) {
        return switch (mes) {
            case 1 ->
                "Enero";
            case 2 ->
                "Febrero";
            case 3 ->
                "Marzo";
            case 4 ->
                "Abril";
            case 5 ->
                "Mayo";
            case 6 ->
                "Junio";
            case 7 ->
                "Julio";
            case 8 ->
                "Agosto";
            case 9 ->
                "Septiembre";
            case 10 ->
                "Octubre";
            case 11 ->
                "Noviembre";
            case 12 ->
                "Diciembre";
            default ->
                "Mes " + mes;
        };
    }

    public Reporte edicionComprobantes(int ejercicio, int mes) {
        Reporte r = new Reporte(entidad(), "Edicion de comprobantes", periodoTexto(ejercicio, mes),
                new String[]{"COMP.", "FECHA", "CUENTA", "DESCRIPCION", "DEBE", "HABER"},
                new int[]{7, 10, 8, 36, 13, 13},
                new boolean[]{false, false, false, false, true, true});
        List<Comprobante> lista = comprobantes.listar(ejercicio, mes, null);
        BigDecimal totalDebe = BigDecimal.ZERO;
        BigDecimal totalHaber = BigDecimal.ZERO;
        for (Comprobante c : lista) {
            r.fila(c.numeroTexto(), c.fecha(), "", "*** " + c.tipo() + " doc. " + c.documento()
                    + " " + c.estado() + " ***", null, null);
            for (Partida p : c.partidas()) {
                r.fila("", "", p.cuenta(), p.descripcion(), p.debeCup(), p.haberCup());
                totalDebe = totalDebe.add(p.debeCup());
                totalHaber = totalHaber.add(p.haberCup());
            }
        }
        r.fila("", "", "", "TOTALES DEL PERIODO", totalDebe, totalHaber);
        r.nota("Comprobantes emitidos: " + lista.size());
        return r;
    }

    public Reporte consultaMayor(String cuenta, int ejercicio, int mes) {
        MayorCuenta mayorCuenta = mayor.mayor(cuenta, ejercicio, mes);
        Reporte r = new Reporte(entidad(), "Consulta al Mayor",
                "Cuenta " + cuenta + " - " + mayorCuenta.nombre() + " | " + periodoTexto(ejercicio, mes),
                new String[]{"MES", "DEBE", "HABER", "SALDO"},
                new int[]{16, 18, 18, 18},
                new boolean[]{false, true, true, true});
        r.fila("Saldo inicial", null, null, mayorCuenta.saldoInicial());
        for (MesMayor m : mayorCuenta.meses()) {
            r.fila(mesNombre(m.mes()), m.debe(), m.haber(), m.saldo());
        }
        r.fila("Saldo hasta la fecha", null, null, mayorCuenta.saldoHastaFecha());
        r.nota("El saldo se presenta como debito menos credito (positivo = deudor).");
        return r;
    }

    public Reporte balanceComprobacion(int ejercicio, int mes) {
        BalanceComprobacion b = mayor.balanceComprobacion(ejercicio, mes);
        Reporte r = new Reporte(entidad(), "Balance de comprobacion", periodoTexto(ejercicio, mes),
                new String[]{"CUENTA", "NOMBRE", "SALDO INICIAL", "DEBE", "HABER", "SALDO FINAL"},
                new int[]{8, 32, 15, 15, 15, 15},
                new boolean[]{false, false, true, true, true, true});
        for (var f : b.filas()) {
            r.fila(f.cuenta(), f.nombre(), f.saldoInicial(), f.debe(), f.haber(), f.saldoFinal());
        }
        r.fila("", "TOTALES", b.totalSaldoInicial(), b.totalDebe(), b.totalHaber(), b.totalSaldoFinal());
        r.nota(b.cuadrado() ? "El balance de comprobacion esta cuadrado."
                : "ATENCION: el balance de comprobacion NO esta cuadrado.");
        return r;
    }

    public Reporte ficheroHistorico(String desde, String hasta, int ejercicio, int mesDesde, int mesHasta) {
        Reporte r = new Reporte(entidad(), "Fichero historico de operaciones",
                "Cuentas " + desde + " a " + hasta + " | " + mesNombre(mesDesde) + " a "
                + mesNombre(mesHasta) + " de " + ejercicio,
                new String[]{"CUENTA", "COMP.", "FECHA", "ORIGEN", "DETALLE", "DEBE", "HABER", "SALDO"},
                new int[]{8, 7, 10, 10, 28, 12, 12, 12},
                new boolean[]{false, false, false, false, false, true, true, true});
        List<FicheroCuenta> cuentasConMovimiento = mayor.ficheroHistorico(desde, hasta, ejercicio, mesDesde, mesHasta);
        BigDecimal totalDebe = BigDecimal.ZERO;
        BigDecimal totalHaber = BigDecimal.ZERO;
        for (FicheroCuenta fc : cuentasConMovimiento) {
            r.fila(fc.cuenta(), "", "", "", fc.nombre() + " - saldo inicial", null, null, fc.saldoInicial());
            for (MovimientoHistorico m : fc.movimientos()) {
                r.fila(fc.cuenta(), m.numero(), m.fecha(), m.origen(), m.detalle(), m.debe(), m.haber(), m.saldo());
            }
            r.fila("", "", "", "", "Totales de la cuenta", fc.totalDebe(), fc.totalHaber(), fc.saldoFinal());
            totalDebe = totalDebe.add(fc.totalDebe());
            totalHaber = totalHaber.add(fc.totalHaber());
        }
        r.fila("", "", "", "", "TOTALES GENERALES", totalDebe, totalHaber, null);
        return r;
    }

    public Reporte listadoComprobantes(int ejercicio, int mes) {
        Reporte r = new Reporte(entidad(), "Listado del fichero historico de comprobantes",
                periodoTexto(ejercicio, mes),
                new String[]{"NUMERO", "FECHA", "TIPO", "DOCUMENTO", "DESCRIPCION", "DEBE", "HABER", "ESTADO"},
                new int[]{8, 10, 12, 12, 28, 12, 12, 11},
                new boolean[]{false, false, false, false, false, true, true, false});
        for (Comprobante c : comprobantes.listar(ejercicio, mes, null)) {
            r.fila(c.numeroTexto(), c.fecha(), c.tipo(), c.documento(), c.descripcion(),
                    c.totalDebe(), c.totalHaber(), c.estado());
        }
        return r;
    }

    public Reporte balanceGeneral(int ejercicio, int mes) {
        Map<String, BigDecimal> saldos = mayor.saldos(ejercicio, mes);
        List<Cuenta> plan = cuentas.afectables();
        Reporte r = new Reporte(entidad(), "Balance general", "Al " + mesNombre(mes) + " de " + ejercicio,
                new String[]{"CUENTA", "NOMBRE", "IMPORTE"},
                new int[]{10, 46, 18},
                new boolean[]{false, false, true});
        BigDecimal activo = BigDecimal.ZERO;
        BigDecimal pasivo = BigDecimal.ZERO;
        BigDecimal patrimonio = BigDecimal.ZERO;
        BigDecimal ingresos = BigDecimal.ZERO;
        BigDecimal gastos = BigDecimal.ZERO;
        for (Cuenta c : plan) {
            BigDecimal saldo = saldos.getOrDefault(c.codigo(), BigDecimal.ZERO);
            if ("ACTIVO".equals(c.tipo())) {
                activo = activo.add(saldo);
            } else if ("PASIVO".equals(c.tipo())) {
                pasivo = pasivo.add(saldo.negate());
            } else if ("PATRIMONIO".equals(c.tipo())) {
                patrimonio = patrimonio.add(saldo.negate());
            } else if ("INGRESO".equals(c.tipo())) {
                ingresos = ingresos.add(saldo.negate());
            } else if ("GASTO".equals(c.tipo()) || "COSTO".equals(c.tipo())) {
                gastos = gastos.add(saldo);
            }
        }
        BigDecimal resultado = ingresos.subtract(gastos);
        r.fila("", "ACTIVO", null);
        for (Cuenta c : plan) {
            BigDecimal saldo = saldos.getOrDefault(c.codigo(), BigDecimal.ZERO);
            if ("ACTIVO".equals(c.tipo()) && saldo.signum() != 0) {
                r.fila(c.codigo(), "  " + c.nombre(), saldo);
            }
        }
        r.fila("", "TOTAL ACTIVO", activo);
        r.fila("", "", null);
        r.fila("", "PASIVO", null);
        for (Cuenta c : plan) {
            BigDecimal saldo = saldos.getOrDefault(c.codigo(), BigDecimal.ZERO);
            if ("PASIVO".equals(c.tipo()) && saldo.signum() != 0) {
                r.fila(c.codigo(), "  " + c.nombre(), saldo.negate());
            }
        }
        r.fila("", "TOTAL PASIVO", pasivo);
        r.fila("", "", null);
        r.fila("", "PATRIMONIO", null);
        for (Cuenta c : plan) {
            BigDecimal saldo = saldos.getOrDefault(c.codigo(), BigDecimal.ZERO);
            if ("PATRIMONIO".equals(c.tipo()) && saldo.signum() != 0) {
                r.fila(c.codigo(), "  " + c.nombre(), saldo.negate());
            }
        }
        if (resultado.signum() != 0) {
            r.fila("320", "  Resultado del ejercicio", resultado);
        }
        BigDecimal totalPatrimonio = patrimonio.add(resultado);
        r.fila("", "TOTAL PATRIMONIO", totalPatrimonio);
        r.fila("", "TOTAL PASIVO Y PATRIMONIO", pasivo.add(totalPatrimonio));
        r.nota("Comprobacion: activo " + Dinero.formato(activo) + " = pasivo y patrimonio "
                + Dinero.formato(pasivo.add(totalPatrimonio)) + (Dinero.iguales(activo, pasivo.add(totalPatrimonio))
                ? " (CUADRA)" : " (NO CUADRA)"));
        return r;
    }

    public Reporte estadoResultados(int ejercicio, int mes) {
        Map<String, BigDecimal> saldos = mayor.saldos(ejercicio, mes);
        List<Cuenta> plan = cuentas.afectables();
        Reporte r = new Reporte(entidad(), "Estado de resultados", periodoTexto(ejercicio, mes),
                new String[]{"CUENTA", "NOMBRE", "IMPORTE"},
                new int[]{10, 46, 18},
                new boolean[]{false, false, true});
        BigDecimal totalIngresos = BigDecimal.ZERO;
        BigDecimal totalGastos = BigDecimal.ZERO;
        r.fila("", "INGRESOS", null);
        for (Cuenta c : plan) {
            if ("INGRESO".equals(c.tipo())) {
                BigDecimal saldo = saldos.getOrDefault(c.codigo(), BigDecimal.ZERO).negate();
                if (saldo.signum() != 0) {
                    r.fila(c.codigo(), "  " + c.nombre(), saldo);
                    totalIngresos = totalIngresos.add(saldo);
                }
            }
        }
        r.fila("", "TOTAL INGRESOS", totalIngresos);
        r.fila("", "", null);
        r.fila("", "GASTOS", null);
        for (Cuenta c : plan) {
            if ("GASTO".equals(c.tipo()) || "COSTO".equals(c.tipo())) {
                BigDecimal saldo = saldos.getOrDefault(c.codigo(), BigDecimal.ZERO);
                if (saldo.signum() != 0) {
                    r.fila(c.codigo(), "  " + c.nombre(), saldo);
                    totalGastos = totalGastos.add(saldo);
                }
            }
        }
        r.fila("", "TOTAL GASTOS", totalGastos);
        BigDecimal resultado = totalIngresos.subtract(totalGastos);
        r.fila("", resultado.signum() >= 0 ? "UTILIDAD DEL EJERCICIO" : "PERDIDA DEL EJERCICIO", resultado);
        return r;
    }

    public List<Reporte> estadosFinancieros(int ejercicio, int mes) {
        List<Reporte> lista = new ArrayList<>();
        lista.add(balanceGeneral(ejercicio, mes));
        lista.add(estadoResultados(ejercicio, mes));
        return lista;
    }
}
