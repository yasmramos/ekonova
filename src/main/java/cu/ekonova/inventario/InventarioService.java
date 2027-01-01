package cu.ekonova.inventario;

import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.contabilidad.Comprobante;
import cu.ekonova.contabilidad.ComprobanteService;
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
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Modulo de inventarios: almacenes, productos, movimientos, posteo, submayor y conteos. */
public final class InventarioService {

    public record Almacen(String codigo, String nombre, String estado) {
    }

    public record Producto(String codigo, String nombre, String unidad, String almacen, String cuentaInventario,
                           BigDecimal precioUnitario, BigDecimal existencia, BigDecimal importe, String seccion,
                           String estante, String casilla, String tipoAjuste, LocalDate fechaApertura,
                           LocalDate fechaUltMov) {
    }

    public record EntradaMovimiento(String almacen, String producto, String documento, int prelacion,
                                    BigDecimal cantidad, BigDecimal importe, BigDecimal existenciaDoc,
                                    String centroCosto, String contrapartida) {
    }

    public record Lote(long id, LocalDate fecha, String tipo, boolean posteado, Long comprobanteId) {
    }

    public record Movimiento(long id, long lote, String tipo, String almacen, String producto, LocalDate fecha,
                             String documento, int prelacion, BigDecimal cantidad, BigDecimal importe,
                             BigDecimal existenciaDoc, BigDecimal existenciaResultante, BigDecimal diferencia,
                             String centroCosto, String contrapartida, boolean posteado, Long comprobanteId) {
    }

    private final Db db;
    private final Auditoria auditoria;
    private final ComprobanteService comprobantes;
    private final PeriodoService periodos;
    private final CuentaService cuentas;
    private final ReporteService reportes;

    public InventarioService(Db db, Auditoria auditoria, ComprobanteService comprobantes, PeriodoService periodos,
                             CuentaService cuentas, ReporteService reportes) {
        this.db = db;
        this.auditoria = auditoria;
        this.comprobantes = comprobantes;
        this.periodos = periodos;
        this.cuentas = cuentas;
        this.reportes = reportes;
    }

    public void crearAlmacen(Usuario usuario, String codigo, String nombre) {
        if (codigo == null || !codigo.matches("[A-Za-z0-9-]{2,20}")) {
            throw new ReglaNegocioException("Codigo de almacen invalido");
        }
        if (db.existe("SELECT COUNT(*) FROM almacen WHERE codigo = ?", codigo)) {
            throw new ReglaNegocioException("Ya existe el almacen " + codigo);
        }
        db.ejecutar("INSERT INTO almacen (codigo, nombre, estado) VALUES (?,?, 'EN_APERTURA')", codigo, nombre);
        auditoria.registrar(usuario, "INVENTARIO.ALMACEN", "almacen", codigo, "Almacen creado: " + nombre);
    }

    public List<Almacen> almacenes() {
        return db.lista("SELECT codigo, nombre, estado FROM almacen ORDER BY codigo",
                rs -> new Almacen(rs.getString(1), rs.getString(2), rs.getString(3)));
    }

    public void cerrarAperturaAlmacen(Usuario usuario, String codigo) {
        Almacen a = almacen(codigo);
        if (!"EN_APERTURA".equals(a.estado())) {
            throw new ReglaNegocioException("El almacen " + codigo + " no esta en apertura");
        }
        db.ejecutar("UPDATE almacen SET estado = 'ABIERTO' WHERE codigo = ?", codigo);
        auditoria.registrar(usuario, "INVENTARIO.APERTURA.CERRAR", "almacen", codigo,
                "Cierre de apertura del almacen " + codigo + "; no se admiten nuevos productos");
    }

    public void abrirAlmacen(Usuario usuario, String codigo) {
        almacen(codigo);
        db.ejecutar("UPDATE almacen SET estado = 'ABIERTO' WHERE codigo = ?", codigo);
        auditoria.registrar(usuario, "INVENTARIO.ALMACEN.ABRIR", "almacen", codigo, "Almacen abierto");
    }

    public Almacen almacen(String codigo) {
        return db.uno("SELECT codigo, nombre, estado FROM almacen WHERE codigo = ?",
                rs -> new Almacen(rs.getString(1), rs.getString(2), rs.getString(3)), codigo)
                .orElseThrow(() -> new ReglaNegocioException("El almacen " + codigo + " no existe"));
    }

    public void crearProducto(Usuario usuario, String codigo, String nombre, String unidad, String almacen,
                              String cuentaInventario) {
        if (codigo == null || codigo.isBlank() || nombre == null || nombre.isBlank()) {
            throw new ReglaNegocioException("Debe indicar codigo y nombre del producto");
        }
        Almacen a = almacen(almacen);
        if (!"EN_APERTURA".equals(a.estado())) {
            throw new ReglaNegocioException("Solo se pueden crear productos mientras el almacen esta en apertura");
        }
        if (!cuentas.esAfectable(cuentaInventario)) {
            throw new ReglaNegocioException("La cuenta de inventario " + cuentaInventario + " no es afectable");
        }
        if (db.existe("SELECT COUNT(*) FROM producto WHERE codigo = ?", codigo)) {
            throw new ReglaNegocioException("Ya existe el producto " + codigo);
        }
        db.ejecutar("INSERT INTO producto (codigo, nombre, unidad, almacen, cuenta_inventario, precio_unitario, "
                        + "existencia, importe, fecha_apertura) VALUES (?,?,?,?,?,0,0,0,NULL)",
                codigo, nombre, unidad, almacen, cuentaInventario);
        auditoria.registrar(usuario, "INVENTARIO.PRODUCTO", "producto", codigo,
                "Producto creado: " + nombre + " en almacen " + almacen);
    }

    public void abrirProducto(Usuario usuario, String codigo, BigDecimal cantidad, BigDecimal importe) {
        Producto p = producto(codigo);
        Almacen a = almacen(p.almacen());
        if (!"EN_APERTURA".equals(a.estado())) {
            throw new ReglaNegocioException("El almacen " + a.codigo() + " ya cerro su apertura; "
                    + "use un movimiento de entrada");
        }
        if (cantidad == null || cantidad.signum() < 0 || importe == null || importe.signum() < 0) {
            throw new ReglaNegocioException("Cantidad e importe de apertura no pueden ser negativos");
        }
        BigDecimal precio = cantidad.signum() == 0 ? BigDecimal.ZERO
                : importe.divide(cantidad, 4, RoundingMode.HALF_UP);
        db.ejecutar("UPDATE producto SET existencia = ?, importe = ?, precio_unitario = ?, fecha_apertura = ? "
                        + "WHERE codigo = ?",
                cantidad, Dinero.de(importe), precio, LocalDate.now(), codigo);
        auditoria.registrar(usuario, "INVENTARIO.APERTURA", "producto", codigo,
                "Apertura: " + cantidad + " " + p.unidad() + " por " + Dinero.formato(importe) + " CUP");
    }

    public List<Producto> productos() {
        return db.lista("SELECT codigo, nombre, unidad, almacen, cuenta_inventario, precio_unitario, existencia, "
                + "importe, seccion, estante, casilla, tipo_ajuste, fecha_apertura, fecha_ult_mov "
                + "FROM producto ORDER BY codigo", InventarioService::mapearProducto);
    }

    public Producto producto(String codigo) {
        return db.uno("SELECT codigo, nombre, unidad, almacen, cuenta_inventario, precio_unitario, existencia, "
                + "importe, seccion, estante, casilla, tipo_ajuste, fecha_apertura, fecha_ult_mov "
                + "FROM producto WHERE codigo = ?", InventarioService::mapearProducto, codigo)
                .orElseThrow(() -> new ReglaNegocioException("El producto " + codigo + " no existe"));
    }

    public long capturarLote(Usuario usuario, String tipo, LocalDate fecha, List<EntradaMovimiento> movimientos) {
        if (movimientos == null || movimientos.isEmpty()) {
            throw new ReglaNegocioException("Debe capturar al menos un movimiento");
        }
        periodos.exigirAbierto(fecha, "capturar movimientos de inventario");
        String tipoNormalizado = tipo == null ? "" : tipo.toUpperCase();
        if (!List.of("ENTRADA", "SALIDA", "TRANSFERENCIA").contains(tipoNormalizado)) {
            throw new ReglaNegocioException("Tipo de movimiento no valido: " + tipo);
        }
        long lote = db.insertar("INSERT INTO lote_inventario (fecha, tipo, usuario, posteado) VALUES (?,?,?,FALSE)",
                LocalDateTime.now(), tipoNormalizado, usuario.login());
        int prelacion = 1;
        for (EntradaMovimiento e : movimientos) {
            Producto p = producto(e.producto());
            Almacen a = almacen(e.almacen());
            if (!"ABIERTO".equals(a.estado())) {
                throw new ReglaNegocioException("El almacen " + a.codigo() + " no esta abierto para movimientos");
            }
            if (e.cantidad() == null || e.cantidad().signum() <= 0) {
                throw new ReglaNegocioException("La cantidad del producto " + p.codigo() + " debe ser mayor que cero");
            }
            BigDecimal promedio = promedio(p);
            BigDecimal importe;
            BigDecimal existenciaResultante;
            if (tipoNormalizado.equals("ENTRADA")) {
                importe = e.importe() == null || e.importe().signum() == 0
                        ? Dinero.de(promedio.multiply(e.cantidad())) : Dinero.de(e.importe());
                existenciaResultante = p.existencia().add(e.cantidad());
            } else {
                importe = Dinero.de(promedio.multiply(e.cantidad()));
                existenciaResultante = p.existencia().subtract(e.cantidad());
            }
            if (existenciaResultante.signum() < 0) {
                throw new ReglaNegocioException("La existencia del producto " + p.codigo()
                        + " quedaria negativa; revise la cantidad");
            }
            BigDecimal existenciaDoc = e.existenciaDoc() == null ? existenciaResultante : e.existenciaDoc();
            BigDecimal diferencia = existenciaResultante.subtract(existenciaDoc);
            db.ejecutar("INSERT INTO movimiento_inventario (lote, tipo, almacen, producto, fecha, documento, "
                            + "prelacion, cantidad, importe, existencia_doc, existencia_resultante, diferencia, "
                            + "centro_costo, cuenta_contrapartida, posteado) "
                            + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,FALSE)",
                    lote, tipoNormalizado, e.almacen(), e.producto(), fecha, e.documento(), prelacion++,
                    e.cantidad(), importe, existenciaDoc, existenciaResultante, diferencia,
                    e.centroCosto(), e.contrapartida());
        }
        auditoria.registrar(usuario, "INVENTARIO.CAPTURAR", "lote", lote,
                "Lote " + tipoNormalizado + " con " + movimientos.size() + " movimientos");
        return lote;
    }

    public Lote lote(long id) {
        return db.uno("SELECT id, CAST(fecha AS DATE), tipo, posteado, comprobante_id FROM lote_inventario WHERE id = ?",
                rs -> new Lote(rs.getLong(1), rs.getDate(2).toLocalDate(), rs.getString(3), rs.getBoolean(4),
                        (Long) rs.getObject(5)), id)
                .orElseThrow(() -> new ReglaNegocioException("El lote " + id + " no existe"));
    }

    public List<Movimiento> movimientosLote(long loteId) {
        return db.lista("SELECT id, lote, tipo, almacen, producto, fecha, documento, prelacion, cantidad, importe, "
                + "existencia_doc, existencia_resultante, diferencia, centro_costo, cuenta_contrapartida, posteado, "
                + "comprobante_id FROM movimiento_inventario WHERE lote = ? ORDER BY prelacion",
                InventarioService::mapearMovimiento, loteId);
    }

    public Reporte diferencias(long loteId) {
        Lote lote = lote(loteId);
        Reporte r = new Reporte(reportes.entidad(), "Diferencias de inventario",
                "Lote " + loteId + " del " + lote.fecha(),
                new String[]{"PRODUCTO", "ALMACEN", "DOCUMENTO", "CANTIDAD", "EXIST. DOC.", "EXIST. SUBM.",
                        "DIFERENCIA"},
                new int[]{12, 10, 12, 12, 12, 12, 12},
                new boolean[]{false, false, false, true, true, true, true});
        for (Movimiento m : movimientosLote(loteId)) {
            if (m.diferencia().signum() != 0) {
                r.fila(m.producto(), m.almacen(), m.documento(), m.cantidad(), m.existenciaDoc(),
                        m.existenciaResultante(), m.diferencia());
            }
        }
        r.nota("Solo se postean los movimientos sin diferencias.");
        return r;
    }

    public Comprobante postearLote(Usuario usuario, long loteId) {
        return db.transaccion(() -> {
            Lote lote = lote(loteId);
            if (lote.posteado()) {
                throw new ReglaNegocioException("El lote " + loteId + " ya fue posteado");
            }
            List<Movimiento> movimientos = movimientosLote(loteId);
            List<String> conDiferencia = movimientos.stream()
                    .filter(m -> m.diferencia().signum() != 0)
                    .map(Movimiento::producto).toList();
            if (!conDiferencia.isEmpty()) {
                throw new ReglaNegocioException("No se puede postear el lote: existen diferencias en los productos "
                        + String.join(", ", conDiferencia) + ". Genere el listado de diferencias para su investigacion");
            }
            Map<String, BigDecimal> contrapartidas = new LinkedHashMap<>();
            Map<String, BigDecimal> cuentasInventario = new LinkedHashMap<>();
            BigDecimal total = BigDecimal.ZERO;
            for (Movimiento m : movimientos) {
                Producto p = producto(m.producto());
                BigDecimal promedio = promedio(p);
                BigDecimal costo = "ENTRADA".equals(m.tipo()) || "TRANSFERENCIA".equals(m.tipo())
                        ? m.importe() : Dinero.de(promedio.multiply(m.cantidad()));
                BigDecimal nuevaExistencia = "SALIDA".equals(m.tipo())
                        ? p.existencia().subtract(m.cantidad()) : p.existencia().add(m.cantidad());
                BigDecimal nuevoImporte = "SALIDA".equals(m.tipo())
                        ? p.importe().subtract(costo) : p.importe().add(costo);
                if (nuevaExistencia.signum() < 0) {
                    throw new ReglaNegocioException("La existencia del producto " + p.codigo() + " quedaria negativa");
                }
                if (nuevoImporte.signum() < 0) {
                    nuevoImporte = BigDecimal.ZERO;
                }
                BigDecimal nuevoPrecio = nuevaExistencia.signum() == 0 ? p.precioUnitario()
                        : nuevoImporte.divide(nuevaExistencia, 4, RoundingMode.HALF_UP);
                db.ejecutar("UPDATE producto SET existencia = ?, importe = ?, precio_unitario = ?, fecha_ult_mov = ? "
                                + "WHERE codigo = ?",
                        nuevaExistencia, Dinero.de(nuevoImporte), nuevoPrecio, m.fecha(), p.codigo());
                db.ejecutar("UPDATE movimiento_inventario SET importe = ?, existencia_resultante = ?, posteado = TRUE "
                        + "WHERE id = ?", Dinero.de(costo), nuevaExistencia, m.id());
                total = total.add(costo);
                cuentasInventario.merge(p.cuentaInventario(), costo, BigDecimal::add);
                if (m.contrapartida() != null && !m.contrapartida().isBlank()) {
                    contrapartidas.merge(m.contrapartida(), costo, BigDecimal::add);
                }
            }
            Comprobante comprobante = null;
            if (total.signum() > 0 && !contrapartidas.isEmpty()) {
                List<Partida> partidas = new ArrayList<>();
                if ("ENTRADA".equals(lote.tipo())) {
                    cuentasInventario.forEach((cuenta, importe) ->
                            partidas.add(Partida.de(cuenta, "Entrada de inventario", importe, BigDecimal.ZERO)));
                    contrapartidas.forEach((cuenta, importe) ->
                            partidas.add(Partida.de(cuenta, "Entrada de inventario", BigDecimal.ZERO, importe)));
                } else if ("SALIDA".equals(lote.tipo())) {
                    contrapartidas.forEach((cuenta, importe) ->
                            partidas.add(Partida.de(cuenta, "Salida de inventario", importe, BigDecimal.ZERO)));
                    cuentasInventario.forEach((cuenta, importe) ->
                            partidas.add(Partida.de(cuenta, "Salida de inventario", BigDecimal.ZERO, importe)));
                } else {
                    cuentasInventario.forEach((cuenta, importe) -> {
                        partidas.add(Partida.de(cuenta, "Transferencia de inventario", importe, BigDecimal.ZERO));
                        partidas.add(Partida.de(cuenta, "Transferencia de inventario", BigDecimal.ZERO, importe));
                    });
                }
                if (partidas.size() >= 2) {
                    comprobante = comprobantes.crear(usuario, lote.fecha(), "INVENTARIO",
                            "LOTE-" + loteId, "Lote de inventario " + lote.tipo(), "CUP", partidas);
                    comprobante = comprobantes.postear(usuario, comprobante.id());
                }
            }
            db.ejecutar("UPDATE lote_inventario SET posteado = TRUE, comprobante_id = ? WHERE id = ?",
                    comprobante == null ? null : comprobante.id(), loteId);
            db.ejecutar("UPDATE movimiento_inventario SET comprobante_id = ? WHERE lote = ?",
                    comprobante == null ? null : comprobante.id(), loteId);
            auditoria.registrar(usuario, "INVENTARIO.POSTEAR", "lote", loteId,
                    "Lote posteado por " + Dinero.formato(total) + " CUP"
                            + (comprobante == null ? " (sin asiento contable)" : "; comprobante "
                            + comprobante.numeroTexto()));
            return comprobante;
        });
    }

    public long transferir(Usuario usuario, String producto, String almacenDestino, BigDecimal cantidad,
                           String documento, LocalDate fecha) {
        Producto p = producto(producto);
        long lote = capturarLote(usuario, "TRANSFERENCIA", fecha, List.of(
                new EntradaMovimiento(p.almacen(), producto, documento, 1, cantidad, null, null, null,
                        p.cuentaInventario()),
                new EntradaMovimiento(almacenDestino, producto, documento, 2, cantidad, null, null, null,
                        p.cuentaInventario())));
        postearLote(usuario, lote);
        return lote;
    }

    public Reporte reporteProductos() {
        Reporte r = new Reporte(reportes.entidad(), "Productos", "Catalogo de productos",
                new String[]{"CODIGO", "NOMBRE", "ALMACEN", "UNIDAD", "EXISTENCIA", "PRECIO", "IMPORTE"},
                new int[]{12, 30, 10, 8, 12, 12, 14},
                new boolean[]{false, false, false, false, true, true, true});
        for (Producto p : productos()) {
            r.fila(p.codigo(), p.nombre(), p.almacen(), p.unidad(), p.existencia(), p.precioUnitario(), p.importe());
        }
        return r;
    }

    public Reporte reporteSaldos() {
        Reporte r = new Reporte(reportes.entidad(), "Saldos de inventario", "Existencias por cuenta",
                new String[]{"CUENTA", "ALMACEN", "PRODUCTOS", "EXISTENCIA", "IMPORTE"},
                new int[]{10, 12, 12, 14, 16},
                new boolean[]{false, false, true, true, true});
        Map<String, Object[]> resumen = new LinkedHashMap<>();
        for (Producto p : productos()) {
            String clave = p.cuentaInventario() + "|" + p.almacen();
            Object[] fila = resumen.computeIfAbsent(clave, k -> new Object[]{p.cuentaInventario(), p.almacen(),
                    BigDecimal.ZERO, BigDecimal.ZERO});
            fila[2] = ((BigDecimal) fila[2]).add(BigDecimal.ONE);
            fila[3] = ((BigDecimal) fila[3]).add(p.importe());
        }
        for (Object[] fila : resumen.values()) {
            r.fila(fila[0], fila[1], fila[2], null, fila[3]);
        }
        return r;
    }

    public Reporte reporteMovimientos(String producto) {
        Reporte r = new Reporte(reportes.entidad(), "Historico de movimientos",
                "Producto " + producto,
                new String[]{"FECHA", "TIPO", "ALMACEN", "DOCUMENTO", "CANTIDAD", "IMPORTE", "POSTEADO"},
                new int[]{10, 12, 10, 14, 12, 14, 9},
                new boolean[]{false, false, false, false, true, true, false});
        for (Movimiento m : db.lista("SELECT id, lote, tipo, almacen, producto, fecha, documento, prelacion, "
                        + "cantidad, importe, existencia_doc, existencia_resultante, diferencia, centro_costo, "
                        + "cuenta_contrapartida, posteado, comprobante_id FROM movimiento_inventario "
                        + "WHERE producto = ? ORDER BY fecha, lote, prelacion",
                InventarioService::mapearMovimiento, producto)) {
            r.fila(m.fecha(), m.tipo(), m.almacen(), m.documento(), m.cantidad(), m.importe(),
                    m.posteado() ? "SI" : "NO");
        }
        return r;
    }

    public Reporte submayor(String producto) {
        Producto p = producto(producto);
        List<Movimiento> movimientos = db.lista("SELECT id, lote, tipo, almacen, producto, fecha, documento, "
                        + "prelacion, cantidad, importe, existencia_doc, existencia_resultante, diferencia, "
                        + "centro_costo, cuenta_contrapartida, posteado, comprobante_id FROM movimiento_inventario "
                        + "WHERE producto = ? AND posteado = TRUE ORDER BY fecha, lote, prelacion",
                InventarioService::mapearMovimiento, producto);
        BigDecimal saldoCantidad = p.existencia();
        BigDecimal saldoImporte = p.importe();
        for (Movimiento m : movimientos) {
            saldoCantidad = "SALIDA".equals(m.tipo()) ? saldoCantidad.add(m.cantidad())
                    : saldoCantidad.subtract(m.cantidad());
            saldoImporte = "SALIDA".equals(m.tipo()) ? saldoImporte.add(m.importe())
                    : saldoImporte.subtract(m.importe());
        }
        Reporte r = new Reporte(reportes.entidad(), "Submayor de inventario",
                "Producto " + p.codigo() + " - " + p.nombre() + " (" + p.unidad() + ")",
                new String[]{"FECHA", "TIPO", "DOCUMENTO", "CANTIDAD", "IMPORTE", "SALDO CANT.", "SALDO IMP."},
                new int[]{10, 10, 14, 11, 13, 12, 14},
                new boolean[]{false, false, false, true, true, true, true});
        BigDecimal cantidad = saldoCantidad;
        BigDecimal importe = saldoImporte;
        r.fila("", "INICIAL", "", null, null, cantidad, importe);
        for (Movimiento m : movimientos) {
            if ("SALIDA".equals(m.tipo())) {
                cantidad = cantidad.subtract(m.cantidad());
                importe = importe.subtract(m.importe());
            } else {
                cantidad = cantidad.add(m.cantidad());
                importe = importe.add(m.importe());
            }
            r.fila(m.fecha(), m.tipo(), m.documento(), m.cantidad(), m.importe(), cantidad, importe);
        }
        r.fila("", "FINAL", "", null, null, p.existencia(), p.importe());
        return r;
    }

    public Reporte reporteOciosos(int dias) {
        Reporte r = new Reporte(reportes.entidad(), "Productos ociosos",
                "Sin movimiento en los ultimos " + dias + " dias",
                new String[]{"CODIGO", "NOMBRE", "ALMACEN", "EXISTENCIA", "IMPORTE", "ULTIMO MOVIMIENTO"},
                new int[]{12, 30, 10, 12, 14, 14},
                new boolean[]{false, false, false, true, true, false});
        LocalDate limite = LocalDate.now().minusDays(dias);
        for (Producto p : productos()) {
            if (p.fechaUltMov() == null || p.fechaUltMov().isBefore(limite)) {
                r.fila(p.codigo(), p.nombre(), p.almacen(), p.existencia(), p.importe(),
                        p.fechaUltMov() == null ? "sin movimientos" : p.fechaUltMov());
            }
        }
        return r;
    }

    public Reporte reporteLentoMovimiento(int dias, int maxMovimientos) {
        Reporte r = new Reporte(reportes.entidad(), "Productos de lento movimiento",
                "Menos de " + maxMovimientos + " movimientos en " + dias + " dias",
                new String[]{"CODIGO", "NOMBRE", "EXISTENCIA", "IMPORTE", "MOVIMIENTOS"},
                new int[]{12, 32, 12, 14, 12},
                new boolean[]{false, false, true, true, true});
        LocalDate desde = LocalDate.now().minusDays(dias);
        for (Producto p : productos()) {
            int cantidad = db.entero("SELECT COUNT(*) FROM movimiento_inventario WHERE producto = ? AND fecha >= ?",
                    p.codigo(), desde);
            if (cantidad < maxMovimientos) {
                r.fila(p.codigo(), p.nombre(), p.existencia(), p.importe(), cantidad);
            }
        }
        return r;
    }

    public Reporte reporteConteo(int porcentaje) {
        if (porcentaje != 10 && porcentaje != 100) {
            throw new ReglaNegocioException("El conteo solo admite el 10 por ciento o el 100 por ciento");
        }
        Reporte r = new Reporte(reportes.entidad(), "Conteo fisico a ciegas",
                "Muestra del " + porcentaje + " por ciento",
                new String[]{"CODIGO", "NOMBRE", "ALMACEN", "UNIDAD", "EXIST. SISTEMA", "CONTEO FISICO"},
                new int[]{12, 30, 10, 8, 14, 14},
                new boolean[]{false, false, false, false, true, false});
        List<Producto> lista = productos();
        for (Producto p : lista) {
            boolean incluir = porcentaje == 100
                    || Math.abs(p.codigo().hashCode()) % 10 == 0;
            if (incluir) {
                r.fila(p.codigo(), p.nombre(), p.almacen(), p.unidad(), p.existencia(), "__________");
            }
        }
        return r;
    }

    public void cerrarModulo(Usuario usuario, int ejercicio, int mes) {
        if (db.existe("SELECT COUNT(*) FROM lote_inventario WHERE posteado = FALSE AND "
                + "CAST(fecha AS DATE) BETWEEN ? AND ?", LocalDate.of(ejercicio, mes, 1),
                LocalDate.of(ejercicio, mes, 1).withDayOfMonth(LocalDate.of(ejercicio, mes, 1).lengthOfMonth()))) {
            throw new ReglaNegocioException("Existen lotes de inventario pendientes de posteo en el periodo");
        }
        periodos.cerrarModulo(usuario, "INVENTARIO", ejercicio, mes);
    }

    public void cierreAnual(Usuario usuario, int ejercicio) {
        if (periodos.abierto(ejercicio, 12)) {
            throw new ReglaNegocioException("Primero debe cerrar el mes de diciembre del modulo de inventarios");
        }
        periodos.cerrarModulo(usuario, "INVENTARIO", ejercicio, 12);
        auditoria.registrar(usuario, "INVENTARIO.CIERRE.ANUAL", "inventario", ejercicio,
                "Cierre anual del modulo de inventarios");
    }

    private BigDecimal promedio(Producto p) {
        return p.existencia().signum() == 0 ? p.precioUnitario()
                : p.importe().divide(p.existencia(), 4, RoundingMode.HALF_UP);
    }

    private static Producto mapearProducto(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Producto(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                rs.getString(5), rs.getBigDecimal(6), rs.getBigDecimal(7), rs.getBigDecimal(8),
                rs.getString(9), rs.getString(10), rs.getString(11), rs.getString(12),
                rs.getDate(13) == null ? null : rs.getDate(13).toLocalDate(),
                rs.getDate(14) == null ? null : rs.getDate(14).toLocalDate());
    }

    private static Movimiento mapearMovimiento(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Movimiento(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getString(5),
                rs.getDate(6).toLocalDate(), rs.getString(7), rs.getInt(8), rs.getBigDecimal(9),
                rs.getBigDecimal(10), rs.getBigDecimal(11), rs.getBigDecimal(12), rs.getBigDecimal(13),
                rs.getString(14), rs.getString(15), rs.getBoolean(16), (Long) rs.getObject(17));
    }
}
