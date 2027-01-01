package cu.ekonova.caja;

import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.contabilidad.Comprobante;
import cu.ekonova.contabilidad.ComprobanteService;
import cu.ekonova.contabilidad.Cuenta;
import cu.ekonova.contabilidad.CuentaService;
import cu.ekonova.contabilidad.Partida;
import cu.ekonova.contabilidad.PeriodoService;
import cu.ekonova.core.Dinero;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import cu.ekonova.db.Db;
import cu.ekonova.reportes.Reporte;
import cu.ekonova.reportes.ReporteService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Modulo de efectivo, caja y banco: cuentas bancarias, conciliacion y flujo de caja. */
public final class CajaService {

    public record CuentaBanco(long id, String banco, String numero, String moneda,
                              String cuentaContable, BigDecimal saldoInicial) {
    }

    public record MovimientoBanco(long id, long cuentaBancoId, LocalDate fecha, String referencia,
                                  String descripcion, String tipo, BigDecimal importe, boolean conciliado,
                                  Long conciliacionId, Long comprobanteId) {
    }

    public record Conciliacion(long id, long cuentaBancoId, LocalDate fecha, BigDecimal saldoBanco,
                               BigDecimal saldoLibros, String estado) {
    }

    private final Db db;
    private final Auditoria auditoria;
    private final ComprobanteService comprobantes;
    private final PeriodoService periodos;
    private final CuentaService cuentas;
    private final ReporteService reportes;

    public CajaService(Db db, Auditoria auditoria, ComprobanteService comprobantes, PeriodoService periodos,
                       CuentaService cuentas, ReporteService reportes) {
        this.db = db;
        this.auditoria = auditoria;
        this.comprobantes = comprobantes;
        this.periodos = periodos;
        this.cuentas = cuentas;
        this.reportes = reportes;
    }

    public long crearCuenta(Usuario usuario, String banco, String numero, String moneda,
                            String cuentaContable, BigDecimal saldoInicial) {
        if (banco == null || banco.isBlank() || numero == null || numero.isBlank()) {
            throw new ReglaNegocioException("Debe indicar el banco y el numero de cuenta");
        }
        Cuenta cuenta = cuentas.obtener(cuentaContable);
        if (!cuentas.esAfectable(cuentaContable)) {
            throw new ReglaNegocioException("La cuenta contable " + cuentaContable + " no admite movimientos");
        }
        long id = db.insertar("INSERT INTO cuenta_banco (banco, numero, moneda, cuenta_contable, saldo_inicial) "
                        + "VALUES (?,?,?,?,?)", banco, numero, moneda, cuentaContable,
                Dinero.de(saldoInicial));
        auditoria.registrar(usuario, "CAJA.CUENTA.CREAR", "cuenta_banco", id,
                "Cuenta bancaria " + banco + " " + numero + " asociada a " + cuenta.descripcionCompleta());
        return id;
    }

    public List<CuentaBanco> cuentas() {
        return db.lista("SELECT id, banco, numero, moneda, cuenta_contable, saldo_inicial FROM cuenta_banco "
                + "ORDER BY banco, numero", rs -> new CuentaBanco(rs.getLong(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getString(5), rs.getBigDecimal(6)));
    }

    /** Refleja en el submayor bancario un cobro o pago ya contabilizado, sin duplicar el asiento. */
    public void registrarMovimientoEspejo(Usuario usuario, String cuentaContable, LocalDate fecha,
                                          String referencia, String descripcion, String tipo,
                                          BigDecimal importe, Long comprobanteId) {
        db.uno("SELECT id FROM cuenta_banco WHERE cuenta_contable = ? ORDER BY id LIMIT 1",
                rs -> rs.getLong(1), cuentaContable).ifPresent(cuentaId ->
                db.ejecutar("INSERT INTO movimiento_banco (cuenta_banco_id, fecha, referencia, descripcion, "
                                + "tipo, importe, conciliado, comprobante_id) VALUES (?,?,?,?,?,?,FALSE,?)",
                        cuentaId, fecha, referencia, descripcion, tipo, Dinero.de(importe), comprobanteId));
    }

    public MovimientoBanco registrarMovimiento(Usuario usuario, long cuentaBancoId, LocalDate fecha,
                                               String referencia, String descripcion, String tipo,
                                               BigDecimal importe, String contrapartida) {
        CuentaBanco cuenta = cuentas().stream().filter(c -> c.id() == cuentaBancoId).findFirst()
                .orElseThrow(() -> new ReglaNegocioException("La cuenta bancaria no existe"));
        if (importe == null || importe.signum() <= 0) {
            throw new ReglaNegocioException("El importe del movimiento debe ser mayor que cero");
        }
        periodos.exigirAbierto(fecha, "registrar el movimiento de caja o banco");
        String tipoNormalizado = tipo == null ? "" : tipo.trim().toUpperCase();
        if (!tipoNormalizado.equals("INGRESO") && !tipoNormalizado.equals("EGRESO")) {
            throw new ReglaNegocioException("El tipo de movimiento debe ser INGRESO o EGRESO");
        }
        if (!cuentas.esAfectable(contrapartida)) {
            throw new ReglaNegocioException("La cuenta de contrapartida " + contrapartida
                    + " no existe o no admite movimientos");
        }
        List<Partida> partidas = new ArrayList<>();
        if (tipoNormalizado.equals("INGRESO")) {
            partidas.add(Partida.de(cuenta.cuentaContable(), descripcion, importe, BigDecimal.ZERO));
            partidas.add(Partida.de(contrapartida, descripcion, BigDecimal.ZERO, importe));
        } else {
            partidas.add(Partida.de(contrapartida, descripcion, importe, BigDecimal.ZERO));
            partidas.add(Partida.de(cuenta.cuentaContable(), descripcion, BigDecimal.ZERO, importe));
        }
        Comprobante c = comprobantes.crear(usuario, fecha, "OPERACION",
                referencia == null || referencia.isBlank() ? "CAJA-" + cuenta.id() : referencia,
                descripcion, cuenta.moneda(), partidas);
        c = comprobantes.postear(usuario, c.id());
        long id = db.insertar("INSERT INTO movimiento_banco (cuenta_banco_id, fecha, referencia, descripcion, "
                        + "tipo, importe, conciliado, comprobante_id) VALUES (?,?,?,?,?,?,FALSE,?)",
                cuentaBancoId, fecha, referencia, descripcion, tipoNormalizado, Dinero.de(importe), c.id());
        auditoria.registrar(usuario, "CAJA.MOVIMIENTO", "movimiento_banco", id,
                tipoNormalizado + " de " + Dinero.formato(importe) + " en " + cuenta.banco());
        return movimiento(id);
    }

    public MovimientoBanco movimiento(long id) {
        return db.uno("SELECT id, cuenta_banco_id, fecha, referencia, descripcion, tipo, importe, conciliado, "
                        + "conciliacion_id, comprobante_id FROM movimiento_banco WHERE id = ?",
                rs -> new MovimientoBanco(rs.getLong(1), rs.getLong(2), rs.getDate(3).toLocalDate(),
                        rs.getString(4), rs.getString(5), rs.getString(6), rs.getBigDecimal(7),
                        rs.getBoolean(8), (Long) rs.getObject(9), (Long) rs.getObject(10)), id)
                .orElseThrow(() -> new ReglaNegocioException("El movimiento " + id + " no existe"));
    }

    public List<MovimientoBanco> movimientos(long cuentaBancoId, LocalDate desde, LocalDate hasta) {
        return db.lista("SELECT id, cuenta_banco_id, fecha, referencia, descripcion, tipo, importe, conciliado, "
                        + "conciliacion_id, comprobante_id FROM movimiento_banco WHERE cuenta_banco_id = ? "
                        + "AND fecha BETWEEN ? AND ? ORDER BY fecha, id",
                rs -> new MovimientoBanco(rs.getLong(1), rs.getLong(2), rs.getDate(3).toLocalDate(),
                        rs.getString(4), rs.getString(5), rs.getString(6), rs.getBigDecimal(7),
                        rs.getBoolean(8), (Long) rs.getObject(9), (Long) rs.getObject(10)),
                cuentaBancoId, desde, hasta);
    }

    public Conciliacion conciliar(Usuario usuario, long cuentaBancoId, LocalDate fecha, BigDecimal saldoBanco,
                                  List<Long> movimientosConciliados) {
        CuentaBanco cuenta = cuentas().stream().filter(c -> c.id() == cuentaBancoId).findFirst()
                .orElseThrow(() -> new ReglaNegocioException("La cuenta bancaria no existe"));
        if (saldoBanco == null) {
            throw new ReglaNegocioException("Debe indicar el saldo segun el estado de cuenta del banco");
        }
        BigDecimal libros = cuenta.saldoInicial();
        for (Long id : movimientosConciliados == null ? List.<Long>of() : movimientosConciliados) {
            MovimientoBanco m = movimiento(id);
            if (m.cuentaBancoId() != cuentaBancoId) {
                throw new ReglaNegocioException("El movimiento " + id + " no pertenece a la cuenta bancaria");
            }
            if (m.conciliado()) {
                throw new ReglaNegocioException("El movimiento " + id + " ya esta conciliado");
            }
            libros = m.tipo().equals("INGRESO") ? libros.add(m.importe()) : libros.subtract(m.importe());
        }
        libros = Dinero.de(libros);
        String estado = Dinero.iguales(libros, saldoBanco) ? "CUADRADA" : "DESCUADRADA";
        long id = db.insertar("INSERT INTO conciliacion (cuenta_banco_id, fecha, saldo_banco, saldo_libros, estado) "
                + "VALUES (?,?,?,?,?)", cuentaBancoId, fecha, Dinero.de(saldoBanco), libros, estado);
        for (Long movimientoId : movimientosConciliados == null ? List.<Long>of() : movimientosConciliados) {
            db.ejecutar("UPDATE movimiento_banco SET conciliado = TRUE, conciliacion_id = ? WHERE id = ?",
                    id, movimientoId);
        }
        auditoria.registrar(usuario, "CAJA.CONCILIAR", "conciliacion", id,
                "Conciliacion " + estado + " de la cuenta " + cuenta.banco() + ": banco "
                        + Dinero.formato(saldoBanco) + " libros " + Dinero.formato(libros));
        return new Conciliacion(id, cuentaBancoId, fecha, Dinero.de(saldoBanco), libros, estado);
    }

    public Reporte reporteConciliacion(long conciliacionId) {
        Conciliacion c = db.uno("SELECT id, cuenta_banco_id, fecha, saldo_banco, saldo_libros, estado "
                        + "FROM conciliacion WHERE id = ?", rs -> new Conciliacion(rs.getLong(1), rs.getLong(2),
                        rs.getDate(3).toLocalDate(), rs.getBigDecimal(4), rs.getBigDecimal(5), rs.getString(6)),
                conciliacionId)
                .orElseThrow(() -> new ReglaNegocioException("La conciliacion no existe"));
        Reporte r = new Reporte(reportes.entidad(), "Conciliacion bancaria",
                "Conciliacion No. " + conciliacionId + " al " + c.fecha(),
                new String[]{"REFERENCIA", "DESCRIPCION", "TIPO", "IMPORTE"},
                new int[]{16, 40, 10, 16},
                new boolean[]{false, false, false, true});
        for (MovimientoBanco m : db.lista("SELECT id, cuenta_banco_id, fecha, referencia, descripcion, tipo, "
                        + "importe, conciliado, conciliacion_id, comprobante_id FROM movimiento_banco "
                        + "WHERE conciliacion_id = ? ORDER BY fecha, id",
                rs -> new MovimientoBanco(rs.getLong(1), rs.getLong(2), rs.getDate(3).toLocalDate(),
                        rs.getString(4), rs.getString(5), rs.getString(6), rs.getBigDecimal(7),
                        rs.getBoolean(8), (Long) rs.getObject(9), (Long) rs.getObject(10)), conciliacionId)) {
            r.fila(m.referencia(), m.descripcion(), m.tipo(), m.importe());
        }
        r.fila("", "SALDO SEGUN BANCO", "", c.saldoBanco());
        r.fila("", "SALDO SEGUN LIBROS", "", c.saldoLibros());
        r.fila("", "DIFERENCIA", "", c.saldoBanco().subtract(c.saldoLibros()));
        r.nota("Estado de la conciliacion: " + c.estado());
        return r;
    }

    public Reporte flujoCaja(LocalDate desde, LocalDate hasta) {
        Reporte r = new Reporte(reportes.entidad(), "Flujo de caja",
                "Del " + desde + " al " + hasta,
                new String[]{"MES", "INGRESOS", "EGRESOS", "FLUJO NETO"},
                new int[]{16, 18, 18, 18},
                new boolean[]{false, true, true, true});
        List<Object[]> filas = db.lista("SELECT YEAR(fecha) AS anio, MONTH(fecha) AS mes, "
                        + "SUM(CASE WHEN tipo = 'INGRESO' THEN importe ELSE 0 END) AS ingresos, "
                        + "SUM(CASE WHEN tipo = 'EGRESO' THEN importe ELSE 0 END) AS egresos "
                        + "FROM movimiento_banco WHERE fecha BETWEEN ? AND ? GROUP BY YEAR(fecha), MONTH(fecha) "
                        + "ORDER BY anio, mes", rs -> new Object[]{rs.getInt(1), rs.getInt(2),
                        rs.getBigDecimal(3), rs.getBigDecimal(4)}, desde, hasta);
        BigDecimal totalIngresos = BigDecimal.ZERO;
        BigDecimal totalEgresos = BigDecimal.ZERO;
        for (Object[] fila : filas) {
            BigDecimal ingresos = (BigDecimal) fila[2];
            BigDecimal egresos = (BigDecimal) fila[3];
            r.fila(ReporteService.mesNombre((Integer) fila[1]) + " " + fila[0], ingresos, egresos,
                    ingresos.subtract(egresos));
            totalIngresos = totalIngresos.add(ingresos);
            totalEgresos = totalEgresos.add(egresos);
        }
        r.fila("TOTALES", totalIngresos, totalEgresos, totalIngresos.subtract(totalEgresos));
        return r;
    }

    public void cerrarModulo(Usuario usuario, int ejercicio, int mes) {
        periodos.cerrarModulo(usuario, "CAJA", ejercicio, mes);
    }
}
