package cu.ekonova.activos;

import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.contabilidad.Comprobante;
import cu.ekonova.contabilidad.ComprobanteService;
import cu.ekonova.contabilidad.CuentaService;
import cu.ekonova.contabilidad.MayorService;
import cu.ekonova.contabilidad.Partida;
import cu.ekonova.contabilidad.PeriodoService;
import cu.ekonova.core.Dinero;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import cu.ekonova.db.Db;
import cu.ekonova.reportes.Reporte;
import cu.ekonova.reportes.ReporteService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/** Modulo de activos fijos tangibles: carga, depreciacion, movimientos y reportes. */
public final class ActivosService {

    public record Activo(long id, String inventario, String descripcion, String area, String cuenta,
                         BigDecimal valorInicial, BigDecimal valorResidual, int vidaMeses,
                         BigDecimal depreciacionAcum, LocalDate fechaAlta, String estado, String tipo,
                         String cuentaDepreciacion) {
        public BigDecimal valorNeto() {
            return valorInicial.subtract(depreciacionAcum);
        }
    }

    public record MovimientoActivo(long id, long activoId, String tipo, LocalDate fecha,
                                   BigDecimal importe, String detalle, Long comprobanteId) {
    }

    private final Db db;
    private final Auditoria auditoria;
    private final ComprobanteService comprobantes;
    private final PeriodoService periodos;
    private final CuentaService cuentas;
    private final MayorService mayor;
    private final ReporteService reportes;

    public ActivosService(Db db, Auditoria auditoria, ComprobanteService comprobantes, PeriodoService periodos,
                          CuentaService cuentas, MayorService mayor, ReporteService reportes) {
        this.db = db;
        this.auditoria = auditoria;
        this.comprobantes = comprobantes;
        this.periodos = periodos;
        this.cuentas = cuentas;
        this.mayor = mayor;
        this.reportes = reportes;
    }

    public long cargar(Usuario usuario, String inventario, String descripcion, String area, String cuenta,
                       BigDecimal valorInicial, BigDecimal valorResidual, int vidaMeses, LocalDate fechaAlta,
                       String tipo, String cuentaDepreciacion) {
        if (inventario == null || inventario.isBlank() || descripcion == null || descripcion.isBlank()) {
            throw new ReglaNegocioException("Debe indicar el numero de inventario y la descripcion del activo");
        }
        if (valorInicial == null || valorInicial.signum() <= 0) {
            throw new ReglaNegocioException("El valor inicial del activo debe ser mayor que cero");
        }
        if (vidaMeses <= 0) {
            throw new ReglaNegocioException("La vida util del activo debe ser mayor que cero meses");
        }
        if (!cuentas.esAfectable(cuenta) || !cuentas.esAfectable(cuentaDepreciacion)) {
            throw new ReglaNegocioException("Las cuentas del activo y de su depreciacion deben ser afectables");
        }
        if (db.existe("SELECT COUNT(*) FROM activo_fijo WHERE inventario = ?", inventario)) {
            throw new ReglaNegocioException("Ya existe un activo con el inventario " + inventario);
        }
        long id = db.insertar("INSERT INTO activo_fijo (inventario, descripcion, area, cuenta, valor_inicial, "
                        + "valor_residual, vida_util_meses, depreciacion_acum, fecha_alta, estado, tipo, "
                        + "cuenta_depreciacion) VALUES (?,?,?,?,?,?,?,0,?,?,?,?)",
                inventario, descripcion, area, cuenta, Dinero.de(valorInicial),
                Dinero.de(valorResidual), vidaMeses, fechaAlta, "ACTIVO", tipo, cuentaDepreciacion);
        db.ejecutar("INSERT INTO movimiento_activo (activo_id, tipo, fecha, importe, detalle) VALUES (?,?,?,?,?)",
                id, "ALTA", fechaAlta, Dinero.de(valorInicial), "Carga inicial del activo");
        auditoria.registrar(usuario, "ACTIVOS.CARGAR", "activo_fijo", id,
                "Activo " + inventario + " cargado por " + Dinero.formato(valorInicial) + " CUP");
        return id;
    }

    public List<Activo> activos() {
        return db.lista("SELECT id, inventario, descripcion, area, cuenta, valor_inicial, valor_residual, "
                + "vida_util_meses, depreciacion_acum, fecha_alta, estado, tipo, cuenta_depreciacion "
                + "FROM activo_fijo ORDER BY inventario", ActivosService::mapear);
    }

    public Activo activo(long id) {
        return db.uno("SELECT id, inventario, descripcion, area, cuenta, valor_inicial, valor_residual, "
                        + "vida_util_meses, depreciacion_acum, fecha_alta, estado, tipo, cuenta_depreciacion "
                        + "FROM activo_fijo WHERE id = ?", ActivosService::mapear, id)
                .orElseThrow(() -> new ReglaNegocioException("El activo fijo " + id + " no existe"));
    }

    public void cerrarCarga(Usuario usuario, int ejercicio, int mes) {
        BigDecimal valorActivos = db.decimal("SELECT COALESCE(SUM(valor_inicial),0) FROM activo_fijo "
                + "WHERE estado <> 'BAJA'");
        BigDecimal depreciacion = db.decimal("SELECT COALESCE(SUM(depreciacion_acum),0) FROM activo_fijo "
                + "WHERE estado <> 'BAJA'");
        BigDecimal mayorActivos = mayor.saldoCuenta("121", ejercicio, mes);
        BigDecimal mayorDepreciacion = mayor.saldoCuenta("122", ejercicio, mes).negate();
        if (!Dinero.iguales(valorActivos, mayorActivos) || !Dinero.iguales(depreciacion, mayorDepreciacion)) {
            throw new ReglaNegocioException("No se puede cerrar la carga inicial: los valores de los activos ("
                    + Dinero.formato(valorActivos) + ") y su depreciacion (" + Dinero.formato(depreciacion)
                    + ") no coinciden con el Mayor (activos " + Dinero.formato(mayorActivos)
                    + ", depreciacion " + Dinero.formato(mayorDepreciacion) + ")");
        }
        auditoria.registrar(usuario, "ACTIVOS.CARGA.CERRAR", "activo_fijo", null,
                "Carga inicial cerrada y conciliada con el Mayor");
    }

    public Comprobante depreciar(Usuario usuario, int ejercicio, int mes) {
        LocalDate fecha = LocalDate.of(ejercicio, mes, 1).withDayOfMonth(
                LocalDate.of(ejercicio, mes, 1).lengthOfMonth());
        periodos.exigirAbierto(fecha, "ejecutar la depreciacion");
        if (db.existe("SELECT COUNT(*) FROM depreciacion WHERE ejercicio = ? AND mes = ?", ejercicio, mes)) {
            throw new ReglaNegocioException("La depreciacion del periodo " + mes + "/" + ejercicio
                    + " ya fue ejecutada");
        }
        BigDecimal total = BigDecimal.ZERO;
        for (Activo a : activos()) {
            if (!"ACTIVO".equals(a.estado()) && !"ALQUILADO".equals(a.estado())) {
                continue;
            }
            BigDecimal base = a.valorInicial().subtract(a.valorResidual());
            BigDecimal mensual = base.divide(BigDecimal.valueOf(a.vidaMeses()), 2, RoundingMode.HALF_UP);
            BigDecimal pendiente = base.subtract(a.depreciacionAcum());
            BigDecimal importe = mensual.min(pendiente);
            if (importe.signum() <= 0) {
                continue;
            }
            db.ejecutar("INSERT INTO depreciacion (activo_id, ejercicio, mes, importe) VALUES (?,?,?,?)",
                    a.id(), ejercicio, mes, Dinero.de(importe));
            db.ejecutar("UPDATE activo_fijo SET depreciacion_acum = depreciacion_acum + ? WHERE id = ?",
                    Dinero.de(importe), a.id());
            total = total.add(importe);
        }
        if (total.signum() == 0) {
            throw new ReglaNegocioException("No existen activos pendientes de depreciar en el periodo");
        }
        Comprobante c = comprobantes.crear(usuario, fecha, "DEPRECIACION", "DEP-" + ejercicio + "-" + mes,
                "Depreciacion del periodo " + mes + "/" + ejercicio, "CUP",
                List.of(Partida.de("504", "Depreciacion del periodo", total, BigDecimal.ZERO),
                        Partida.de("122", "Depreciacion acumulada", BigDecimal.ZERO, total)));
        c = comprobantes.postear(usuario, c.id());
        db.ejecutar("UPDATE depreciacion SET comprobante_id = ? WHERE ejercicio = ? AND mes = ? AND "
                + "comprobante_id IS NULL", c.id(), ejercicio, mes);
        auditoria.registrar(usuario, "ACTIVOS.DEPRECIAR", "depreciacion", ejercicio + "-" + mes,
                "Depreciacion por " + Dinero.formato(total) + " CUP; comprobante " + c.numeroTexto());
        return c;
    }

    public void baja(Usuario usuario, long activoId, LocalDate fecha, String motivo) {
        Activo a = activo(activoId);
        if ("BAJA".equals(a.estado())) {
            throw new ReglaNegocioException("El activo ya fue dado de baja");
        }
        periodos.exigirAbierto(fecha, "dar de baja el activo");
        BigDecimal resto = a.valorInicial().subtract(a.depreciacionAcum());
        Comprobante c = comprobantes.crear(usuario, fecha, "OPERACION", "BAJA-" + a.inventario(),
                "Baja del activo " + a.descripcion() + ": " + motivo, "CUP",
                List.of(Partida.de("122", "Depreciacion acumulada dada de baja", a.depreciacionAcum(),
                                BigDecimal.ZERO),
                        Partida.de("505", "Perdida por baja de activo", resto, BigDecimal.ZERO),
                        Partida.de("121", "Baja de activo fijo", BigDecimal.ZERO, a.valorInicial())));
        c = comprobantes.postear(usuario, c.id());
        db.ejecutar("UPDATE activo_fijo SET estado = 'BAJA' WHERE id = ?", activoId);
        db.ejecutar("INSERT INTO movimiento_activo (activo_id, tipo, fecha, importe, detalle, comprobante_id) "
                + "VALUES (?,?,?,?,?,?)", activoId, "BAJA", fecha, Dinero.de(a.valorInicial()), motivo, c.id());
        auditoria.registrar(usuario, "ACTIVOS.BAJA", "activo_fijo", activoId,
                "Activo " + a.inventario() + " dado de baja: " + motivo);
    }

    public void traslado(Usuario usuario, long activoId, String nuevaArea, LocalDate fecha) {
        Activo a = activo(activoId);
        if (nuevaArea == null || nuevaArea.isBlank()) {
            throw new ReglaNegocioException("Debe indicar el area de destino");
        }
        db.ejecutar("UPDATE activo_fijo SET area = ? WHERE id = ?", nuevaArea, activoId);
        db.ejecutar("INSERT INTO movimiento_activo (activo_id, tipo, fecha, detalle) VALUES (?,?,?,?)",
                activoId, "TRASLADO", fecha, "Traslado de " + a.area() + " a " + nuevaArea);
        auditoria.registrar(usuario, "ACTIVOS.TRASLADO", "activo_fijo", activoId,
                "Activo " + a.inventario() + " trasladado a " + nuevaArea);
    }

    public void revalorizar(Usuario usuario, long activoId, BigDecimal nuevoValor, LocalDate fecha) {
        Activo a = activo(activoId);
        if (nuevoValor == null || nuevoValor.signum() <= 0) {
            throw new ReglaNegocioException("El nuevo valor debe ser mayor que cero");
        }
        periodos.exigirAbierto(fecha, "revalorizar el activo");
        BigDecimal diferencia = nuevoValor.subtract(a.valorInicial());
        if (diferencia.signum() == 0) {
            throw new ReglaNegocioException("El nuevo valor es igual al actual");
        }
        Comprobante c = comprobantes.crear(usuario, fecha, "OPERACION", "REVAL-" + a.inventario(),
                "Revalorizacion del activo " + a.descripcion(), "CUP",
                diferencia.signum() > 0
                        ? List.of(Partida.de("121", "Revalorizacion de activo", diferencia, BigDecimal.ZERO),
                        Partida.de("310", "Revalorizacion de activo", BigDecimal.ZERO, diferencia))
                        : List.of(Partida.de("310", "Revalorizacion de activo", diferencia.negate(), BigDecimal.ZERO),
                        Partida.de("121", "Revalorizacion de activo", BigDecimal.ZERO, diferencia.negate())));
        c = comprobantes.postear(usuario, c.id());
        db.ejecutar("UPDATE activo_fijo SET valor_inicial = ? WHERE id = ?", Dinero.de(nuevoValor), activoId);
        db.ejecutar("INSERT INTO movimiento_activo (activo_id, tipo, fecha, importe, detalle, comprobante_id) "
                + "VALUES (?,?,?,?,?,?)", activoId, "REVALORIZACION", fecha, Dinero.de(diferencia),
                "Nuevo valor " + Dinero.formato(nuevoValor), c.id());
        auditoria.registrar(usuario, "ACTIVOS.REVALORIZAR", "activo_fijo", activoId,
                "Activo " + a.inventario() + " revalorizado a " + Dinero.formato(nuevoValor));
    }

    public void reparacion(Usuario usuario, long activoId, BigDecimal importe, LocalDate fecha,
                           String contrapartida) {
        Activo a = activo(activoId);
        if (importe == null || importe.signum() <= 0) {
            throw new ReglaNegocioException("El importe de la reparacion debe ser mayor que cero");
        }
        periodos.exigirAbierto(fecha, "registrar la reparacion");
        Comprobante c = comprobantes.crear(usuario, fecha, "OPERACION", "REP-" + a.inventario(),
                "Reparacion general del activo " + a.descripcion(), "CUP",
                List.of(Partida.de("121", "Reparacion de activo", importe, BigDecimal.ZERO),
                        Partida.de(contrapartida, "Reparacion de activo", BigDecimal.ZERO, importe)));
        c = comprobantes.postear(usuario, c.id());
        db.ejecutar("UPDATE activo_fijo SET valor_inicial = valor_inicial + ? WHERE id = ?",
                Dinero.de(importe), activoId);
        db.ejecutar("INSERT INTO movimiento_activo (activo_id, tipo, fecha, importe, detalle, comprobante_id) "
                        + "VALUES (?,?,?,?,?,?)", activoId, "REPARACION", fecha, Dinero.de(importe),
                "Reparacion que incrementa el valor", c.id());
        auditoria.registrar(usuario, "ACTIVOS.REPARACION", "activo_fijo", activoId,
                "Reparacion de " + Dinero.formato(importe) + " CUP");
    }

    public void cambiarEstado(Usuario usuario, long activoId, String estado, LocalDate fecha, String detalle) {
        if (!List.of("ALQUILADO", "EN_REPARACION", "ACTIVO").contains(estado)) {
            throw new ReglaNegocioException("Estado de activo no valido: " + estado);
        }
        Activo a = activo(activoId);
        db.ejecutar("UPDATE activo_fijo SET estado = ? WHERE id = ?", estado, activoId);
        db.ejecutar("INSERT INTO movimiento_activo (activo_id, tipo, fecha, detalle) VALUES (?,?,?,?)",
                activoId, estado, fecha, detalle);
        auditoria.registrar(usuario, "ACTIVOS.ESTADO", "activo_fijo", activoId,
                "Activo " + a.inventario() + " pasa a " + estado);
    }

    public Reporte totalmenteDepreciados() {
        Reporte r = new Reporte(reportes.entidad(), "Activos fijos totalmente depreciados",
                "Activos con depreciacion acumulada igual a su base",
                new String[]{"INVENTARIO", "DESCRIPCION", "AREA", "VALOR", "DEPRECIACION"},
                new int[]{12, 30, 12, 15, 15},
                new boolean[]{false, false, false, true, true});
        for (Activo a : activos()) {
            if (a.depreciacionAcum().compareTo(a.valorInicial().subtract(a.valorResidual())) >= 0) {
                r.fila(a.inventario(), a.descripcion(), a.area(), a.valorInicial(), a.depreciacionAcum());
            }
        }
        return r;
    }

    public Reporte porArea() {
        Reporte r = new Reporte(reportes.entidad(), "Activos fijos por area de responsabilidad",
                "Totales por area",
                new String[]{"AREA", "ACTIVOS", "VALOR", "DEPRECIACION", "VALOR NETO"},
                new int[]{18, 9, 16, 16, 16},
                new boolean[]{false, true, true, true, true});
        List<Object[]> filas = db.lista("SELECT area, COUNT(*), SUM(valor_inicial), SUM(depreciacion_acum), "
                        + "SUM(valor_inicial - depreciacion_acum) FROM activo_fijo WHERE estado <> 'BAJA' "
                        + "GROUP BY area ORDER BY area",
                rs -> new Object[]{rs.getString(1), rs.getInt(2), rs.getBigDecimal(3), rs.getBigDecimal(4),
                        rs.getBigDecimal(5)});
        BigDecimal totalValor = BigDecimal.ZERO;
        BigDecimal totalDep = BigDecimal.ZERO;
        for (Object[] f : filas) {
            r.fila(f[0], f[1], f[2], f[3], f[4]);
            totalValor = totalValor.add((BigDecimal) f[2]);
            totalDep = totalDep.add((BigDecimal) f[3]);
        }
        r.fila("TOTAL GENERAL", null, totalValor, totalDep, totalValor.subtract(totalDep));
        return r;
    }

    public Reporte submayor(long activoId) {
        Activo a = activo(activoId);
        Reporte r = new Reporte(reportes.entidad(), "Submayor de activo fijo",
                a.inventario() + " - " + a.descripcion(),
                new String[]{"FECHA", "TIPO", "DETALLE", "IMPORTE", "DEPRECIACION"},
                new int[]{10, 14, 36, 14, 14},
                new boolean[]{false, false, false, true, true});
        r.fila(a.fechaAlta(), "ALTA", a.descripcion(), a.valorInicial(), null);
        for (Object[] d : db.lista("SELECT ejercicio, mes, importe FROM depreciacion WHERE activo_id = ? "
                        + "ORDER BY ejercicio, mes", rs -> new Object[]{rs.getInt(1), rs.getInt(2),
                        rs.getBigDecimal(3)}, activoId)) {
            r.fila(d[0] + "-" + String.format("%02d", d[1]), "DEPRECIACION", "Depreciacion mensual",
                    null, d[2]);
        }
        for (MovimientoActivo m : movimientos(activoId)) {
            r.fila(m.fecha(), m.tipo(), m.detalle(), m.importe(), null);
        }
        r.fila("", "", "VALOR ACTUAL", a.valorInicial(), a.depreciacionAcum());
        r.fila("", "", "VALOR NETO", a.valorNeto(), null);
        return r;
    }

    public List<MovimientoActivo> movimientos(long activoId) {
        return db.lista("SELECT id, activo_id, tipo, fecha, importe, detalle, comprobante_id "
                        + "FROM movimiento_activo WHERE activo_id = ? ORDER BY fecha, id",
                rs -> new MovimientoActivo(rs.getLong(1), rs.getLong(2), rs.getString(3),
                        rs.getDate(4).toLocalDate(), rs.getBigDecimal(5), rs.getString(6),
                        (Long) rs.getObject(7)), activoId);
    }

    public Reporte altasBajas(LocalDate desde, LocalDate hasta) {
        Reporte r = new Reporte(reportes.entidad(), "Altas y bajas de activos fijos",
                "Del " + desde + " al " + hasta,
                new String[]{"FECHA", "INVENTARIO", "TIPO", "DETALLE", "IMPORTE"},
                new int[]{10, 14, 10, 34, 16},
                new boolean[]{false, false, false, false, true});
        for (Object[] f : db.lista("SELECT m.fecha, a.inventario, m.tipo, m.detalle, m.importe "
                        + "FROM movimiento_activo m JOIN activo_fijo a ON a.id = m.activo_id "
                        + "WHERE m.tipo IN ('ALTA','BAJA') AND m.fecha BETWEEN ? AND ? ORDER BY m.fecha",
                rs -> new Object[]{rs.getDate(1).toLocalDate(), rs.getString(2), rs.getString(3),
                        rs.getString(4), rs.getBigDecimal(5)}, desde, hasta)) {
            r.fila(f[0], f[1], f[2], f[3], f[4]);
        }
        return r;
    }

    public Reporte movimientosReporte(String tipo) {
        Reporte r = new Reporte(reportes.entidad(), "Movimientos de activos fijos: " + tipo,
                "Todos los movimientos registrados",
                new String[]{"FECHA", "INVENTARIO", "DESCRIPCION", "IMPORTE", "DETALLE"},
                new int[]{10, 12, 26, 14, 28},
                new boolean[]{false, false, false, true, false});
        for (Object[] f : db.lista("SELECT m.fecha, a.inventario, a.descripcion, m.importe, m.detalle "
                        + "FROM movimiento_activo m JOIN activo_fijo a ON a.id = m.activo_id "
                        + "WHERE m.tipo = ? ORDER BY m.fecha, m.id",
                rs -> new Object[]{rs.getDate(1).toLocalDate(), rs.getString(2), rs.getString(3),
                        rs.getBigDecimal(4), rs.getString(5)}, tipo)) {
            r.fila(f[0], f[1], f[2], f[3], f[4]);
        }
        return r;
    }

    public Reporte consecutivo() {
        Reporte r = new Reporte(reportes.entidad(), "Activos fijos por consecutivo de inventario",
                "Listado general",
                new String[]{"INVENTARIO", "DESCRIPCION", "AREA", "FECHA ALTA", "VALOR", "DEPRECIACION", "ESTADO"},
                new int[]{11, 26, 12, 10, 14, 13, 11},
                new boolean[]{false, false, false, false, true, true, false});
        for (Activo a : activos()) {
            r.fila(a.inventario(), a.descripcion(), a.area(), a.fechaAlta(), a.valorInicial(),
                    a.depreciacionAcum(), a.estado());
        }
        return r;
    }

    public Reporte saldos() {
        Reporte r = new Reporte(reportes.entidad(), "Saldos por cuenta de activos fijos",
                "Resumen por cuenta y subcuenta",
                new String[]{"CUENTA", "DESCRIPCION", "VALOR", "DEPRECIACION", "NETO"},
                new int[]{10, 32, 16, 16, 16},
                new boolean[]{false, false, true, true, true});
        for (Object[] f : db.lista("SELECT cuenta, COUNT(*), SUM(valor_inicial), SUM(depreciacion_acum), "
                        + "SUM(valor_inicial - depreciacion_acum) FROM activo_fijo WHERE estado <> 'BAJA' "
                        + "GROUP BY cuenta ORDER BY cuenta",
                rs -> new Object[]{rs.getString(1), rs.getInt(2), rs.getBigDecimal(3), rs.getBigDecimal(4),
                        rs.getBigDecimal(5)})) {
            r.fila(f[0], "Activos fijos tangibles", f[2], f[3], f[4]);
        }
        return r;
    }

    public void cerrarModulo(Usuario usuario, int ejercicio, int mes) {
        boolean tieneActivos = db.existe("SELECT COUNT(*) FROM activo_fijo WHERE estado <> 'BAJA'");
        if (tieneActivos && !db.existe("SELECT COUNT(*) FROM depreciacion WHERE ejercicio = ? AND mes = ?",
                ejercicio, mes)) {
            throw new ReglaNegocioException("Debe ejecutar la depreciacion del periodo antes de cerrar el modulo");
        }
        periodos.cerrarModulo(usuario, "ACTIVOS", ejercicio, mes);
    }

    public void cierreAnual(Usuario usuario, int ejercicio) {
        if (periodos.abierto(ejercicio, 12)) {
            throw new ReglaNegocioException("Primero debe cerrar el mes de diciembre del modulo de activos");
        }
        db.ejecutar("DELETE FROM movimiento_activo WHERE tipo NOT IN ('ALQUILER','EN_REPARACION') "
                + "AND fecha < ?", LocalDate.of(ejercicio + 1, 1, 1));
        periodos.cerrarModulo(usuario, "ACTIVOS", ejercicio, 12);
        auditoria.registrar(usuario, "ACTIVOS.CIERRE.ANUAL", "activo_fijo", ejercicio,
                "Cierre anual: se eliminaron los movimientos del ejercicio excepto alquileres y reparaciones");
    }

    private static Activo mapear(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Activo(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                rs.getBigDecimal(6), rs.getBigDecimal(7), rs.getInt(8), rs.getBigDecimal(9),
                rs.getDate(10).toLocalDate(), rs.getString(11), rs.getString(12), rs.getString(13));
    }
}
