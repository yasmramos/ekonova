package cu.ekonova.facturacion;

import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.cobros.CobrosService;
import cu.ekonova.contabilidad.Comprobante;
import cu.ekonova.contabilidad.ComprobanteService;
import cu.ekonova.contabilidad.Partida;
import cu.ekonova.contabilidad.PeriodoService;
import cu.ekonova.core.Dinero;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import cu.ekonova.db.Db;
import cu.ekonova.inventario.InventarioService;
import cu.ekonova.reportes.Reporte;
import cu.ekonova.reportes.ReporteService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Modulo de facturacion: numeracion consecutiva, inmutabilidad, pedidos y reportes. */
public final class FacturacionService {

    public record Linea(String producto, String descripcion, BigDecimal cantidad, BigDecimal precio,
                        BigDecimal descuentoPct) {
    }

    public record Factura(long id, int numero, String cliente, LocalDate fecha, LocalDate vencimiento,
                          String moneda, BigDecimal subtotal, BigDecimal descuento, BigDecimal total,
                          String estado, Long comprobanteId, String motivoCancelacion) {
    }

    public record Pedido(long id, int numero, String cliente, LocalDate fecha, String estado,
                         BigDecimal total, List<Linea> lineas) {
    }

    private final Db db;
    private final Auditoria auditoria;
    private final ComprobanteService comprobantes;
    private final PeriodoService periodos;
    private final CobrosService cobros;
    private final InventarioService inventario;
    private final ReporteService reportes;

    public FacturacionService(Db db, Auditoria auditoria, ComprobanteService comprobantes,
                              PeriodoService periodos, CobrosService cobros,
                              InventarioService inventario, ReporteService reportes) {
        this.db = db;
        this.auditoria = auditoria;
        this.comprobantes = comprobantes;
        this.periodos = periodos;
        this.cobros = cobros;
        this.inventario = inventario;
        this.reportes = reportes;
    }

    public Factura emitir(Usuario usuario, String cliente, LocalDate fecha, LocalDate vencimiento,
                          List<Linea> lineas, BigDecimal descuentoGlobalPct) {
        periodos.exigirAbierto(fecha, "emitir la factura");
        if (lineas == null || lineas.isEmpty()) {
            throw new ReglaNegocioException("La factura debe tener al menos una linea");
        }
        if (vencimiento == null || vencimiento.isBefore(fecha)) {
            throw new ReglaNegocioException("La fecha de vencimiento debe ser igual o posterior a la factura");
        }
        CobrosService.Tercero clienteDatos = cobros.tercero(cliente);
        if (!"CLIENTE".equals(clienteDatos.tipo())) {
            throw new ReglaNegocioException("El tercero " + cliente + " no es un cliente");
        }
        return db.transaccion(() -> {
            int numero = db.entero("SELECT COALESCE(MAX(numero),0) + 1 FROM factura");
            BigDecimal subtotal = BigDecimal.ZERO;
            BigDecimal descuento = BigDecimal.ZERO;
            List<BigDecimal> importes = new ArrayList<>();
            List<BigDecimal> costos = new ArrayList<>();
            for (Linea l : lineas) {
                if (l.cantidad() == null || l.cantidad().signum() <= 0) {
                    throw new ReglaNegocioException("La cantidad de la linea " + l.descripcion()
                            + " debe ser mayor que cero");
                }
                if (l.precio() == null || l.precio().signum() < 0) {
                    throw new ReglaNegocioException("El precio de la linea " + l.descripcion()
                            + " no puede ser negativo");
                }
                BigDecimal bruto = l.cantidad().multiply(l.precio()).setScale(2, RoundingMode.HALF_UP);
                BigDecimal pctLinea = l.descuentoPct() == null ? BigDecimal.ZERO : l.descuentoPct();
                BigDecimal descLinea = Dinero.porcentaje(bruto, pctLinea);
                subtotal = subtotal.add(bruto);
                descuento = descuento.add(descLinea);
                importes.add(bruto.subtract(descLinea));
                costos.add(costoLinea(l));
            }
            BigDecimal pctGlobal = descuentoGlobalPct == null ? BigDecimal.ZERO : descuentoGlobalPct;
            BigDecimal descuentoGlobal = Dinero.porcentaje(subtotal.subtract(descuento), pctGlobal);
            descuento = descuento.add(descuentoGlobal);
            BigDecimal total = subtotal.subtract(descuento);
            long facturaId = db.insertar("INSERT INTO factura (numero, cliente, fecha, vencimiento, moneda, "
                            + "subtotal, descuento, total, estado) VALUES (?,?,?,?,?,?,?,?, 'EMITIDA')",
                    numero, cliente, fecha, vencimiento, "CUP", Dinero.de(subtotal), Dinero.de(descuento),
                    Dinero.de(total));
            for (int i = 0; i < lineas.size(); i++) {
                Linea l = lineas.get(i);
                db.ejecutar("INSERT INTO factura_linea (factura_id, producto, descripcion, cantidad, precio, "
                                + "descuento_pct, importe, costo) VALUES (?,?,?,?,?,?,?,?)",
                        facturaId, l.producto(), l.descripcion(), l.cantidad(), l.precio(),
                        l.descuentoPct() == null ? BigDecimal.ZERO : l.descuentoPct(),
                        importes.get(i), costos.get(i));
            }
            BigDecimal costoTotal = costos.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            for (Linea l : lineas) {
                if (l.producto() != null && !l.producto().isBlank()) {
                    InventarioService.Producto p = inventario.producto(l.producto());
                    long lote = inventario.capturarLote(usuario, "SALIDA", fecha, List.of(
                            new InventarioService.EntradaMovimiento(p.almacen(), p.codigo(), "FAC-" + numero,
                                    1, l.cantidad(), null, null, null, "501")));
                    inventario.postearLote(usuario, lote);
                }
            }
            Comprobante c = comprobantes.crear(usuario, fecha, "FACTURA", "FAC-" + numero,
                    "Factura " + numero + " a " + clienteDatos.nombre(), "CUP",
                    List.of(Partida.de(clienteDatos.cuenta(), "Factura " + numero, total, BigDecimal.ZERO),
                            Partida.de("401", "Venta segun factura " + numero, BigDecimal.ZERO, total)));
            c = comprobantes.postear(usuario, c.id());
            db.ejecutar("UPDATE factura SET comprobante_id = ? WHERE id = ?", c.id(), facturaId);
            long documentoId = cobros.registrarDocumento("CXC", cliente, "FAC-" + numero, fecha, vencimiento,
                    total, "CUP", "FACTURA", facturaId);
            auditoria.registrar(usuario, "FACTURA.EMITIR", "factura", facturaId,
                    "Factura " + numero + " a " + cliente + " por " + Dinero.formato(total)
                            + " CUP (costo de ventas " + Dinero.formato(costoTotal) + "); documento CxC "
                            + documentoId);
            return factura(facturaId);
        });
    }

    private BigDecimal costoLinea(Linea l) {
        if (l.producto() == null || l.producto().isBlank()) {
            return BigDecimal.ZERO;
        }
        InventarioService.Producto p = inventario.producto(l.producto());
        if (p.existencia().signum() == 0) {
            return BigDecimal.ZERO;
        }
        return p.importe().divide(p.existencia(), 4, RoundingMode.HALF_UP)
                .multiply(l.cantidad()).setScale(2, RoundingMode.HALF_UP);
    }

    public Factura factura(long id) {
        return db.uno("SELECT id, numero, cliente, fecha, vencimiento, moneda, subtotal, descuento, total, estado, "
                        + "comprobante_id, motivo_cancelacion FROM factura WHERE id = ?",
                rs -> new Factura(rs.getLong(1), rs.getInt(2), rs.getString(3), rs.getDate(4).toLocalDate(),
                        rs.getDate(5).toLocalDate(), rs.getString(6), rs.getBigDecimal(7), rs.getBigDecimal(8),
                        rs.getBigDecimal(9), rs.getString(10), (Long) rs.getObject(11), rs.getString(12)), id)
                .orElseThrow(() -> new ReglaNegocioException("La factura " + id + " no existe"));
    }

    public List<Factura> facturas(LocalDate desde, LocalDate hasta, String estado) {
        StringBuilder sql = new StringBuilder("SELECT id, numero, cliente, fecha, vencimiento, moneda, subtotal, "
                + "descuento, total, estado, comprobante_id, motivo_cancelacion FROM factura WHERE 1=1");
        List<Object> p = new ArrayList<>();
        if (desde != null) {
            sql.append(" AND fecha >= ?");
            p.add(desde);
        }
        if (hasta != null) {
            sql.append(" AND fecha <= ?");
            p.add(hasta);
        }
        if (estado != null && !estado.isBlank()) {
            sql.append(" AND estado = ?");
            p.add(estado);
        }
        sql.append(" ORDER BY fecha, numero");
        return db.lista(sql.toString(), rs -> new Factura(rs.getLong(1), rs.getInt(2), rs.getString(3),
                rs.getDate(4).toLocalDate(), rs.getDate(5).toLocalDate(), rs.getString(6), rs.getBigDecimal(7),
                rs.getBigDecimal(8), rs.getBigDecimal(9), rs.getString(10), (Long) rs.getObject(11),
                rs.getString(12)), p.toArray());
    }

    public List<Linea> lineas(long facturaId) {
        return db.lista("SELECT producto, descripcion, cantidad, precio, descuento_pct FROM factura_linea "
                        + "WHERE factura_id = ? ORDER BY id",
                rs -> new Linea(rs.getString(1), rs.getString(2), rs.getBigDecimal(3), rs.getBigDecimal(4),
                        rs.getBigDecimal(5)), facturaId);
    }

    public void cancelar(Usuario usuario, long facturaId, String motivo) {
        Factura f = factura(facturaId);
        if (!"EMITIDA".equals(f.estado())) {
            throw new ReglaNegocioException("Solo se pueden cancelar facturas emitidas");
        }
        if (motivo == null || motivo.isBlank()) {
            throw new ReglaNegocioException("Debe indicar el motivo de la cancelacion");
        }
        Long documentoId = db.uno("SELECT id FROM documento WHERE origen = 'FACTURA' AND referencia_id = ?",
                rs -> rs.getLong(1), facturaId).orElse(null);
        if (documentoId != null) {
            CobrosService.Documento d = cobros.documento(documentoId);
            if (d.pendiente().compareTo(d.importe()) != 0) {
                throw new ReglaNegocioException("La factura tiene cobros aplicados; no puede cancelarse. "
                        + "Aplique una devolucion o nota de credito");
            }
        }
        db.transaccion(() -> {
            Comprobante c = comprobantes.crear(usuario, LocalDate.now(), "RECTIFICATIVO", "NC-" + f.numero(),
                    "Cancelacion de la factura " + f.numero() + ": " + motivo, "CUP",
                    List.of(Partida.de("401", "Cancelacion factura " + f.numero(), f.total(), BigDecimal.ZERO),
                            Partida.de(cobros.tercero(f.cliente()).cuenta(),
                                    "Cancelacion factura " + f.numero(), BigDecimal.ZERO, f.total())));
            comprobantes.postear(usuario, c.id());
            List<Object[]> lineasConCosto = db.lista("SELECT producto, cantidad, costo FROM factura_linea "
                    + "WHERE factura_id = ? AND producto IS NOT NULL", rs -> new Object[]{rs.getString(1),
                    rs.getBigDecimal(2), rs.getBigDecimal(3)}, facturaId);
            for (Object[] linea : lineasConCosto) {
                InventarioService.Producto p = inventario.producto((String) linea[0]);
                long lote = inventario.capturarLote(usuario, "ENTRADA", LocalDate.now(), List.of(
                        new InventarioService.EntradaMovimiento(p.almacen(), p.codigo(), "NC-" + f.numero(),
                                1, (BigDecimal) linea[1], (BigDecimal) linea[2], null, null, "501")));
                inventario.postearLote(usuario, lote);
            }
            db.ejecutar("UPDATE factura SET estado = 'CANCELADA', motivo_cancelacion = ? WHERE id = ?",
                    motivo, facturaId);
            if (documentoId != null) {
                db.ejecutar("UPDATE documento SET pendiente = 0 WHERE id = ?", documentoId);
            }
            auditoria.registrar(usuario, "FACTURA.CANCELAR", "factura", facturaId,
                    "Factura " + f.numero() + " cancelada: " + motivo);
            return null;
        });
    }

    public long crearPedido(Usuario usuario, String cliente, LocalDate fecha, List<Linea> lineas) {
        cobros.tercero(cliente);
        if (lineas == null || lineas.isEmpty()) {
            throw new ReglaNegocioException("El pedido debe tener al menos una linea");
        }
        return db.transaccion(() -> {
            int numero = db.entero("SELECT COALESCE(MAX(numero),0) + 1 FROM pedido");
            BigDecimal total = lineas.stream()
                    .map(l -> l.cantidad().multiply(l.precio()).setScale(2, RoundingMode.HALF_UP))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            long id = db.insertar("INSERT INTO pedido (numero, cliente, fecha, estado, total) "
                    + "VALUES (?,?,?, 'PENDIENTE', ?)", numero, cliente, fecha, Dinero.de(total));
            for (Linea l : lineas) {
                db.ejecutar("INSERT INTO pedido_linea (pedido_id, producto, descripcion, cantidad, precio) "
                                + "VALUES (?,?,?,?,?)",
                        id, l.producto(), l.descripcion(), l.cantidad(), l.precio());
            }
            auditoria.registrar(usuario, "PEDIDO.CREAR", "pedido", id, "Pedido " + numero + " creado");
            return id;
        });
    }

    public void modificarPedido(Usuario usuario, long pedidoId, List<Linea> lineas) {
        Pedido p = pedido(pedidoId);
        if (!"PENDIENTE".equals(p.estado())) {
            throw new ReglaNegocioException("Solo se pueden modificar pedidos pendientes");
        }
        if (lineas == null || lineas.isEmpty()) {
            throw new ReglaNegocioException("El pedido debe tener al menos una linea");
        }
        db.transaccion(() -> {
            db.ejecutar("DELETE FROM pedido_linea WHERE pedido_id = ?", pedidoId);
            BigDecimal total = BigDecimal.ZERO;
            for (Linea l : lineas) {
                BigDecimal importe = l.cantidad().multiply(l.precio()).setScale(2, RoundingMode.HALF_UP);
                total = total.add(importe);
                db.ejecutar("INSERT INTO pedido_linea (pedido_id, producto, descripcion, cantidad, precio) "
                                + "VALUES (?,?,?,?,?)",
                        pedidoId, l.producto(), l.descripcion(), l.cantidad(), l.precio());
            }
            db.ejecutar("UPDATE pedido SET total = ? WHERE id = ?", Dinero.de(total), pedidoId);
            auditoria.registrar(usuario, "PEDIDO.MODIFICAR", "pedido", pedidoId,
                    "Pedido " + p.numero() + " modificado");
            return null;
        });
    }

    public void anularPedido(Usuario usuario, long pedidoId) {
        Pedido p = pedido(pedidoId);
        if (!"PENDIENTE".equals(p.estado())) {
            throw new ReglaNegocioException("Solo se pueden anular pedidos pendientes");
        }
        db.ejecutar("UPDATE pedido SET estado = 'ANULADO' WHERE id = ?", pedidoId);
        auditoria.registrar(usuario, "PEDIDO.ANULAR", "pedido", pedidoId, "Pedido " + p.numero() + " anulado");
    }

    public Pedido pedido(long id) {
        Pedido cabecera = db.uno("SELECT id, numero, cliente, fecha, estado, total FROM pedido WHERE id = ?",
                rs -> new Pedido(rs.getLong(1), rs.getInt(2), rs.getString(3), rs.getDate(4).toLocalDate(),
                        rs.getString(5), rs.getBigDecimal(6), List.of()), id)
                .orElseThrow(() -> new ReglaNegocioException("El pedido " + id + " no existe"));
        List<Linea> lineas = db.lista("SELECT producto, descripcion, cantidad, precio, 0 FROM pedido_linea "
                        + "WHERE pedido_id = ? ORDER BY id",
                rs -> new Linea(rs.getString(1), rs.getString(2), rs.getBigDecimal(3), rs.getBigDecimal(4),
                        BigDecimal.ZERO), id);
        return new Pedido(cabecera.id(), cabecera.numero(), cabecera.cliente(), cabecera.fecha(),
                cabecera.estado(), cabecera.total(), lineas);
    }

    public List<Pedido> pedidosPendientes() {
        return db.lista("SELECT id FROM pedido WHERE estado = 'PENDIENTE' ORDER BY fecha, numero",
                rs -> pedido(rs.getLong(1)));
    }

    public Factura facturarPedido(Usuario usuario, long pedidoId, LocalDate fecha, LocalDate vencimiento) {
        Pedido p = pedido(pedidoId);
        if (!"PENDIENTE".equals(p.estado())) {
            throw new ReglaNegocioException("Solo se pueden facturar pedidos pendientes");
        }
        Factura f = emitir(usuario, p.cliente(), fecha, vencimiento, p.lineas(), BigDecimal.ZERO);
        db.ejecutar("UPDATE pedido SET estado = 'FACTURADO' WHERE id = ?", pedidoId);
        auditoria.registrar(usuario, "PEDIDO.FACTURAR", "pedido", pedidoId,
                "Pedido " + p.numero() + " facturado con la factura " + f.numero());
        return f;
    }

    public Reporte reporteFacturas(LocalDate desde, LocalDate hasta, String estado) {
        Reporte r = new Reporte(reportes.entidad(), "Relacion de facturas",
                "Del " + desde + " al " + hasta,
                new String[]{"NUMERO", "CLIENTE", "FECHA", "VENCE", "SUBTOTAL", "DESCUENTO", "TOTAL", "ESTADO"},
                new int[]{7, 10, 10, 10, 13, 11, 13, 9},
                new boolean[]{false, false, false, false, true, true, true, false});
        for (Factura f : facturas(desde, hasta, estado)) {
            r.fila(f.numero(), f.cliente(), f.fecha(), f.vencimiento(), f.subtotal(), f.descuento(),
                    f.total(), f.estado());
        }
        return r;
    }

    public Reporte reporteCanceladas() {
        Reporte r = new Reporte(reportes.entidad(), "Facturas canceladas", "Todas las facturas canceladas",
                new String[]{"NUMERO", "CLIENTE", "FECHA", "TOTAL", "MOTIVO"},
                new int[]{7, 10, 10, 13, 40},
                new boolean[]{false, false, false, true, false});
        for (Factura f : facturas(null, null, "CANCELADA")) {
            r.fila(f.numero(), f.cliente(), f.fecha(), f.total(), f.motivoCancelacion());
        }
        return r;
    }

    public Reporte reportePlazos() {
        Reporte r = new Reporte(reportes.entidad(), "Plazos de cobro a clientes", "Facturas emitidas",
                new String[]{"FACTURA", "CLIENTE", "FECHA", "VENCE", "PLAZO (DIAS)", "TOTAL"},
                new int[]{7, 10, 10, 10, 12, 14},
                new boolean[]{false, false, false, false, true, true});
        for (Factura f : facturas(null, null, "EMITIDA")) {
            r.fila(f.numero(), f.cliente(), f.fecha(), f.vencimiento(),
                    java.time.temporal.ChronoUnit.DAYS.between(f.fecha(), f.vencimiento()), f.total());
        }
        return r;
    }

    public Reporte reporteVencimientos(LocalDate corte) {
        Reporte r = new Reporte(reportes.entidad(), "Fechas de vencimiento de adeudos",
                "Al " + corte,
                new String[]{"FACTURA", "CLIENTE", "VENCE", "DIAS VENCIDA", "TOTAL"},
                new int[]{7, 10, 10, 12, 14},
                new boolean[]{false, false, false, true, true});
        for (Factura f : facturas(null, null, "EMITIDA")) {
            long dias = java.time.temporal.ChronoUnit.DAYS.between(f.vencimiento(), corte);
            r.fila(f.numero(), f.cliente(), f.vencimiento(), Math.max(0, dias), f.total());
        }
        return r;
    }

    public Reporte reportePedidosPendientes() {
        Reporte r = new Reporte(reportes.entidad(), "Pedidos de clientes pendientes",
                "Todos los pedidos pendientes",
                new String[]{"PEDIDO", "CLIENTE", "FECHA", "TOTAL"},
                new int[]{8, 12, 10, 16},
                new boolean[]{false, false, false, true});
        for (Pedido p : pedidosPendientes()) {
            r.fila(p.numero(), p.cliente(), p.fecha(), p.total());
        }
        return r;
    }

    public void cerrarModulo(Usuario usuario, int ejercicio, int mes) {
        periodos.cerrarModulo(usuario, "FACTURACION", ejercicio, mes);
    }
}
