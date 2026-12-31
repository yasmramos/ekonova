package cu.ekonova.cobros;

import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.caja.CajaService;
import cu.ekonova.contabilidad.Comprobante;
import cu.ekonova.contabilidad.ComprobanteService;
import cu.ekonova.contabilidad.Partida;
import cu.ekonova.contabilidad.PeriodoService;
import cu.ekonova.contabilidad.CuentaService;
import cu.ekonova.core.Dinero;
import cu.ekonova.core.Parametros;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import cu.ekonova.db.Db;
import cu.ekonova.reportes.Reporte;
import cu.ekonova.reportes.ReporteService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** Modulo de cobros y pagos: derechos y obligaciones, aplicaciones y analisis por edades. */
public final class CobrosService {

    public record Tercero(String codigo, String nombre, String tipo, String cuenta,
                          BigDecimal limiteCredito) {
    }

    public record Documento(long id, String tipo, String tercero, String documento, LocalDate fecha,
                            LocalDate vencimiento, BigDecimal importe, BigDecimal pendiente, String moneda,
                            String origen, Long referenciaId) {
    }

    public record Aplicacion(long documentoId, BigDecimal importe) {
    }

    public record Edad(String tercero, String nombre, String documento, LocalDate fecha,
                       LocalDate vencimiento, BigDecimal pendiente, long dias, String rango) {
    }

    private final Db db;
    private final Auditoria auditoria;
    private final ComprobanteService comprobantes;
    private final PeriodoService periodos;
    private final CuentaService cuentas;
    private final CajaService caja;
    private final Parametros parametros;
    private final ReporteService reportes;

    public CobrosService(Db db, Auditoria auditoria, ComprobanteService comprobantes, PeriodoService periodos,
                         CuentaService cuentas, CajaService caja, Parametros parametros, ReporteService reportes) {
        this.db = db;
        this.auditoria = auditoria;
        this.comprobantes = comprobantes;
        this.periodos = periodos;
        this.cuentas = cuentas;
        this.caja = caja;
        this.parametros = parametros;
        this.reportes = reportes;
    }

    public List<Tercero> terceros(String tipo) {
        String filtro = tipo == null || tipo.isBlank() ? "" : " WHERE tipo = ?";
        Object[] parametro = tipo == null || tipo.isBlank() ? new Object[]{} : new Object[]{tipo};
        return db.lista("SELECT codigo, nombre, tipo, cuenta, limite_credito FROM tercero" + filtro
                + " ORDER BY nombre", rs -> new Tercero(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getBigDecimal(5)), parametro);
    }

    public Tercero tercero(String codigo) {
        return db.uno("SELECT codigo, nombre, tipo, cuenta, limite_credito FROM tercero WHERE codigo = ?",
                rs -> new Tercero(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getBigDecimal(5)), codigo)
                .orElseThrow(() -> new ReglaNegocioException("El tercero " + codigo + " no existe"));
    }

    public void crearTercero(Usuario usuario, String codigo, String nombre, String tipo, String cuenta,
                             BigDecimal limiteCredito) {
        if (codigo == null || codigo.isBlank() || nombre == null || nombre.isBlank()) {
            throw new ReglaNegocioException("Debe indicar codigo y nombre del tercero");
        }
        if (!"CLIENTE".equals(tipo) && !"PROVEEDOR".equals(tipo)) {
            throw new ReglaNegocioException("El tipo de tercero debe ser CLIENTE o PROVEEDOR");
        }
        if (!cuentas.esAfectable(cuenta)) {
            throw new ReglaNegocioException("La cuenta " + cuenta + " no admite movimientos");
        }
        db.ejecutar("INSERT INTO tercero (codigo, nombre, tipo, cuenta, limite_credito) VALUES (?,?,?,?,?)",
                codigo, nombre, tipo, cuenta, Dinero.de(limiteCredito));
        auditoria.registrar(usuario, "COBROS.TERCERO", "tercero", codigo, "Tercero creado: " + nombre);
    }

    /** Registra un documento sin generar asiento (usado por facturacion o aperturas). */
    public long registrarDocumento(String tipo, String tercero, String documento, LocalDate fecha,
                                   LocalDate vencimiento, BigDecimal importe, String moneda, String origen,
                                   Long referenciaId) {
        if (!"CXC".equals(tipo) && !"CXP".equals(tipo)) {
            throw new ReglaNegocioException("El tipo de documento debe ser CXC o CXP");
        }
        if (importe == null || importe.signum() <= 0) {
            throw new ReglaNegocioException("El importe del documento debe ser mayor que cero");
        }
        return db.insertar("INSERT INTO documento (tipo, tercero, documento, fecha, vencimiento, importe, "
                        + "pendiente, moneda, origen, referencia_id) VALUES (?,?,?,?,?,?,?,?,?,?)",
                tipo, tercero, documento, fecha, vencimiento, Dinero.de(importe), Dinero.de(importe),
                moneda, origen, referenciaId);
    }

    public Documento registrarCxC(Usuario usuario, String tercero, String documento, LocalDate fecha,
                                  LocalDate vencimiento, BigDecimal importe, String moneda) {
        Tercero t = tercero(tercero);
        periodos.exigirAbierto(fecha, "registrar la cuenta por cobrar");
        long id = registrarDocumento("CXC", tercero, documento, fecha, vencimiento, importe, moneda,
                "OPERACION", null);
        Comprobante c = comprobantes.crear(usuario, fecha, "COBRO", documento,
                "Cuenta por cobrar a " + t.nombre(), moneda,
                List.of(Partida.de(t.cuenta(), "CxC " + t.nombre(), importe, BigDecimal.ZERO),
                        Partida.de("401", "Venta segun documento " + documento, BigDecimal.ZERO, importe)));
        comprobantes.postear(usuario, c.id());
        auditoria.registrar(usuario, "COBROS.CXC", "documento", id, "CxC registrada por "
                + Dinero.formato(importe));
        return documento(id);
    }

    public Documento registrarCxP(Usuario usuario, String tercero, String documento, LocalDate fecha,
                                  LocalDate vencimiento, BigDecimal importe, String moneda, String cuentaGasto) {
        Tercero t = tercero(tercero);
        periodos.exigirAbierto(fecha, "registrar la cuenta por pagar");
        long id = registrarDocumento("CXP", tercero, documento, fecha, vencimiento, importe, moneda,
                "OPERACION", null);
        Comprobante c = comprobantes.crear(usuario, fecha, "PAGO", documento,
                "Cuenta por pagar a " + t.nombre(), moneda,
                List.of(Partida.de(cuentaGasto, "Compra a " + t.nombre(), importe, BigDecimal.ZERO),
                        Partida.de(t.cuenta(), "CxP " + t.nombre(), BigDecimal.ZERO, importe)));
        comprobantes.postear(usuario, c.id());
        auditoria.registrar(usuario, "COBROS.CXP", "documento", id, "CxP registrada por "
                + Dinero.formato(importe));
        return documento(id);
    }

    public Documento documento(long id) {
        return db.uno("SELECT id, tipo, tercero, documento, fecha, vencimiento, importe, pendiente, moneda, "
                        + "origen, referencia_id FROM documento WHERE id = ?",
                rs -> new Documento(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getDate(5).toLocalDate(), rs.getDate(6) == null ? null : rs.getDate(6).toLocalDate(),
                        rs.getBigDecimal(7), rs.getBigDecimal(8), rs.getString(9), rs.getString(10),
                        (Long) rs.getObject(11)), id)
                .orElseThrow(() -> new ReglaNegocioException("El documento " + id + " no existe"));
    }

    public List<Documento> documentos(String tipo, String tercero, boolean soloPendientes) {
        StringBuilder sql = new StringBuilder("SELECT id, tipo, tercero, documento, fecha, vencimiento, importe, "
                + "pendiente, moneda, origen, referencia_id FROM documento WHERE 1=1");
        List<Object> p = new ArrayList<>();
        if (tipo != null && !tipo.isBlank()) {
            sql.append(" AND tipo = ?");
            p.add(tipo);
        }
        if (tercero != null && !tercero.isBlank()) {
            sql.append(" AND tercero = ?");
            p.add(tercero);
        }
        if (soloPendientes) {
            sql.append(" AND pendiente > 0");
        }
        sql.append(" ORDER BY fecha, id");
        return db.lista(sql.toString(), rs -> new Documento(rs.getLong(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getDate(5).toLocalDate(),
                rs.getDate(6) == null ? null : rs.getDate(6).toLocalDate(), rs.getBigDecimal(7),
                rs.getBigDecimal(8), rs.getString(9), rs.getString(10), (Long) rs.getObject(11)), p.toArray());
    }

    public long cobrar(Usuario usuario, String tercero, String documento, LocalDate fecha, BigDecimal importe,
                       String cuentaCaja, List<Aplicacion> aplicaciones) {
        return registrarCobroPago(usuario, "COBRO", tercero, documento, fecha, importe, cuentaCaja, aplicaciones);
    }

    public long pagar(Usuario usuario, String tercero, String documento, LocalDate fecha, BigDecimal importe,
                      String cuentaCaja, List<Aplicacion> aplicaciones) {
        return registrarCobroPago(usuario, "PAGO", tercero, documento, fecha, importe, cuentaCaja, aplicaciones);
    }

    private long registrarCobroPago(Usuario usuario, String tipo, String terceroCodigo, String documento,
                                    LocalDate fecha, BigDecimal importe, String cuentaCaja,
                                    List<Aplicacion> aplicaciones) {
        periodos.exigirAbierto(fecha, "registrar el cobro o pago");
        if (importe == null || importe.signum() <= 0) {
            throw new ReglaNegocioException("El importe del cobro o pago debe ser mayor que cero");
        }
        Tercero tercero = tercero(terceroCodigo);
        String tipoDocumento = "COBRO".equals(tipo) ? "CXC" : "CXP";
        List<Aplicacion> aplicar = aplicaciones == null || aplicaciones.isEmpty()
                ? aplicarFifo(tipoDocumento, terceroCodigo, importe)
                : aplicaciones;
        BigDecimal totalAplicado = aplicar.stream().map(Aplicacion::importe).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (!Dinero.iguales(totalAplicado, importe)) {
            throw new ReglaNegocioException("El importe aplicado (" + Dinero.formato(totalAplicado)
                    + ") no coincide con el importe del " + tipo.toLowerCase() + " ("
                    + Dinero.formato(importe) + ")");
        }
        for (Aplicacion a : aplicar) {
            Documento d = documento(a.documentoId());
            if (!d.tercero().equals(terceroCodigo)) {
                throw new ReglaNegocioException("El documento " + d.documento() + " no pertenece al tercero");
            }
            if (a.importe().signum() <= 0 || a.importe().compareTo(d.pendiente()) > 0) {
                throw new ReglaNegocioException("El importe aplicado al documento " + d.documento()
                        + " excede su saldo pendiente");
            }
        }
        Comprobante c;
        if ("COBRO".equals(tipo)) {
            c = comprobantes.crear(usuario, fecha, "COBRO", documento,
                    "Cobro a " + tercero.nombre(), "CUP",
                    List.of(Partida.de(cuentaCaja, "Cobro a " + tercero.nombre(), importe, BigDecimal.ZERO),
                            Partida.de(tercero.cuenta(), "Cobro a " + tercero.nombre(), BigDecimal.ZERO, importe)));
        } else {
            c = comprobantes.crear(usuario, fecha, "PAGO", documento,
                    "Pago a " + tercero.nombre(), "CUP",
                    List.of(Partida.de(tercero.cuenta(), "Pago a " + tercero.nombre(), importe, BigDecimal.ZERO),
                            Partida.de(cuentaCaja, "Pago a " + tercero.nombre(), BigDecimal.ZERO, importe)));
        }
        c = comprobantes.postear(usuario, c.id());
        caja.registrarMovimientoEspejo(usuario, cuentaCaja, fecha, documento,
                ("COBRO".equals(tipo) ? "Cobro a " : "Pago a ") + tercero.nombre(),
                "COBRO".equals(tipo) ? "INGRESO" : "EGRESO", importe, c.id());
        long id = db.insertar("INSERT INTO cobro_pago (tipo, tercero, documento, fecha, importe, moneda, "
                        + "comprobante_id) VALUES (?,?,?,?,?,?,?)",
                tipo, terceroCodigo, documento, fecha, Dinero.de(importe), "CUP", c.id());
        for (Aplicacion a : aplicar) {
            db.ejecutar("INSERT INTO aplicacion (cobro_pago_id, documento_id, importe) VALUES (?,?,?)",
                    id, a.documentoId(), Dinero.de(a.importe()));
            db.ejecutar("UPDATE documento SET pendiente = pendiente - ? WHERE id = ?",
                    Dinero.de(a.importe()), a.documentoId());
        }
        auditoria.registrar(usuario, "COBROS." + tipo, "cobro_pago", id,
                tipo + " de " + Dinero.formato(importe) + " a " + tercero.nombre());
        return id;
    }

    private List<Aplicacion> aplicarFifo(String tipoDocumento, String tercero, BigDecimal importe) {
        List<Aplicacion> resultado = new ArrayList<>();
        BigDecimal restante = importe;
        for (Documento d : documentos(tipoDocumento, tercero, true)) {
            if (restante.signum() <= 0) {
                break;
            }
            BigDecimal aplicar = d.pendiente().min(restante);
            resultado.add(new Aplicacion(d.id(), aplicar));
            restante = restante.subtract(aplicar);
        }
        if (restante.signum() > 0) {
            throw new ReglaNegocioException("El importe excede el saldo pendiente del tercero en "
                    + Dinero.formato(restante));
        }
        return resultado;
    }

    public void transferirAEfectos(Usuario usuario, long documentoId) {
        Documento d = documento(documentoId);
        if (!"CXC".equals(d.tipo())) {
            throw new ReglaNegocioException("Solo se transfieren a efectos las cuentas por cobrar");
        }
        Comprobante c = comprobantes.crear(usuario, LocalDate.now(), "OPERACION", "EFECTOS-" + d.documento(),
                "Transferencia a efectos por cobrar de " + d.documento(), "CUP",
                List.of(Partida.de("103", "Efecto por cobrar", d.pendiente(), BigDecimal.ZERO),
                        Partida.de("104", "Transferencia a efectos", BigDecimal.ZERO, d.pendiente())));
        comprobantes.postear(usuario, c.id());
        db.ejecutar("UPDATE documento SET origen = 'EFECTOS' WHERE id = ?", documentoId);
        auditoria.registrar(usuario, "COBROS.EFECTOS", "documento", documentoId,
                "Documento transferido a efectos por cobrar");
    }

    public void devolverDeEfectos(Usuario usuario, long documentoId) {
        Documento d = documento(documentoId);
        if (!"EFECTOS".equals(d.origen())) {
            throw new ReglaNegocioException("El documento no esta en efectos por cobrar");
        }
        Comprobante c = comprobantes.crear(usuario, LocalDate.now(), "OPERACION", "EFECTOS-" + d.documento(),
                "Devolucion de efectos a cuentas por cobrar de " + d.documento(), "CUP",
                List.of(Partida.de("104", "Devolucion de efectos", d.pendiente(), BigDecimal.ZERO),
                        Partida.de("103", "Devolucion de efectos", BigDecimal.ZERO, d.pendiente())));
        comprobantes.postear(usuario, c.id());
        db.ejecutar("UPDATE documento SET origen = 'OPERACION' WHERE id = ?", documentoId);
        auditoria.registrar(usuario, "COBROS.EFECTOS.DEVOLVER", "documento", documentoId,
                "Documento devuelto de efectos a cuentas por cobrar");
    }

    public List<Edad> analisisEdades(String tipoDocumento, LocalDate corte) {
        List<String> rangos = parametros.lista("cobros.edades");
        List<Edad> resultado = new ArrayList<>();
        for (Documento d : documentos(tipoDocumento, null, true)) {
            LocalDate referencia = d.vencimiento() == null || d.vencimiento().equals(d.fecha())
                    ? d.fecha() : d.vencimiento();
            long dias = Math.max(0, ChronoUnit.DAYS.between(referencia, corte));
            String rango = rango(dias, rangos);
            String nombre = db.uno("SELECT nombre FROM tercero WHERE codigo = ?", rs -> rs.getString(1),
                    d.tercero()).orElse(d.tercero());
            resultado.add(new Edad(d.tercero(), nombre, d.documento(), d.fecha(), d.vencimiento(),
                    d.pendiente(), dias, rango));
        }
        return resultado;
    }

    private static String rango(long dias, List<String> cortes) {
        long anterior = 0;
        for (String corte : cortes) {
            long limite = Long.parseLong(corte.trim());
            if (dias <= limite) {
                return anterior + "-" + limite;
            }
            anterior = limite + 1;
        }
        return ">" + anterior;
    }

    public Reporte reporteEdades(String tipoDocumento, LocalDate corte) {
        List<Edad> edades = analisisEdades(tipoDocumento, corte);
        Reporte r = new Reporte(reportes.entidad(), "Analisis por edades",
                (("CXC".equals(tipoDocumento)) ? "Cuentas por cobrar" : "Cuentas por pagar")
                        + " al " + corte,
                new String[]{"TERCERO", "NOMBRE", "DOCUMENTO", "FECHA", "VENCE", "PENDIENTE", "DIAS", "RANGO"},
                new int[]{9, 26, 12, 10, 10, 13, 7, 8},
                new boolean[]{false, false, false, false, false, true, true, false});
        for (Edad e : edades) {
            r.fila(e.tercero(), e.nombre(), e.documento(), e.fecha(), e.vencimiento(), e.pendiente(),
                    e.dias(), e.rango());
        }
        return r;
    }

    public Reporte submayor(String terceroCodigo) {
        Tercero t = tercero(terceroCodigo);
        Reporte r = new Reporte(reportes.entidad(), "Submayor de cobros y pagos",
                t.codigo() + " - " + t.nombre(),
                new String[]{"DOCUMENTO", "FECHA", "VENCE", "IMPORTE", "PENDIENTE", "ORIGEN"},
                new int[]{14, 10, 10, 15, 15, 12},
                new boolean[]{false, false, false, true, true, false});
        for (Documento d : documentos(null, terceroCodigo, false)) {
            r.fila(d.documento(), d.fecha(), d.vencimiento(), d.importe(), d.pendiente(), d.origen());
        }
        r.fila("", "", "SALDO PENDIENTE", null,
                db.decimal("SELECT COALESCE(SUM(pendiente),0) FROM documento WHERE tercero = ?", terceroCodigo), null);
        return r;
    }

    public Reporte registroOperaciones(String tipo, LocalDate desde, LocalDate hasta) {
        Reporte r = new Reporte(reportes.entidad(), "Registro de operaciones",
                tipo + " del " + desde + " al " + hasta,
                new String[]{"DOCUMENTO", "TERCERO", "FECHA", "IMPORTE", "COMPROBANTE"},
                new int[]{14, 12, 10, 16, 10},
                new boolean[]{false, false, false, true, false});
        for (Object[] fila : db.lista("SELECT c.documento, c.tercero, c.fecha, c.importe, c.comprobante_id "
                        + "FROM cobro_pago c WHERE c.tipo = ? AND c.fecha BETWEEN ? AND ? ORDER BY c.fecha, c.id",
                rs -> new Object[]{rs.getString(1), rs.getString(2), rs.getDate(3).toLocalDate(),
                        rs.getBigDecimal(4), rs.getObject(5)}, tipo, desde, hasta)) {
            r.fila(fila[0], fila[1], fila[2], fila[3], fila[4]);
        }
        return r;
    }

    public void cerrarModulo(Usuario usuario, int ejercicio, int mes) {
        periodos.cerrarModulo(usuario, "COBROS", ejercicio, mes);
    }
}
