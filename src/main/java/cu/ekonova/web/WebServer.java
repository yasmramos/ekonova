package cu.ekonova.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import cu.ekonova.Aplicacion;
import cu.ekonova.cobros.CobrosService;
import cu.ekonova.contabilidad.Comprobante;
import cu.ekonova.contabilidad.Partida;
import cu.ekonova.contabilidad.Periodo;
import cu.ekonova.core.ConfirmacionRequeridaException;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import cu.ekonova.facturacion.FacturacionService;
import cu.ekonova.inventario.InventarioService;
import cu.ekonova.nomina.NominaService;
import cu.ekonova.reportes.Reporte;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/**
 * Servidor HTTP con API JSON y la interfaz web del sistema.
 */
public final class WebServer {

    private record Sesion(Usuario usuario, long expira) {

    }

    private static final class NoAutorizado extends RuntimeException {
    }

    private final Aplicacion app;
    private final ObjectMapper json = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final Map<String, Sesion> sesiones = new ConcurrentHashMap<>();
    private HttpServer servidor;

    public WebServer(Aplicacion app) {
        this.app = app;
    }

    public void iniciar() {
        try {
            servidor = HttpServer.create(new InetSocketAddress(app.config.puerto()), 0);
            servidor.createContext("/", this::atender);
            servidor.setExecutor(Executors.newFixedThreadPool(12));
            servidor.start();
            System.out.println("Interfaz web: http://localhost:" + app.config.puerto());
            System.out.println("Usuario inicial: admin / admin123 (cambie la clave al primer uso)");
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo iniciar el servidor en el puerto "
                    + app.config.puerto() + ": " + e.getMessage(), e);
        }
    }

    public void detener() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private void atender(HttpExchange ex) {
        try {
            String ruta = ex.getRequestURI().getPath();
            if (ruta.startsWith("/api/")) {
                api(ex, ruta);
            } else {
                estatico(ex, ruta);
            }
        } catch (NoAutorizado e) {
            error(ex, 401, "Sesion no valida o expirada. Inicie sesion nuevamente.");
        } catch (ConfirmacionRequeridaException e) {
            error(ex, 409, e.getMessage());
        } catch (ReglaNegocioException e) {
            error(ex, 400, e.getMessage());
        } catch (IllegalArgumentException e) {
            error(ex, 400, e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            error(ex, 500, "Error interno del sistema: " + e.getMessage());
        } finally {
            ex.close();
        }
    }

    private void api(HttpExchange ex, String ruta) throws IOException {
        String metodo = ex.getRequestMethod();
        if (ruta.equals("/api/login") && metodo.equals("POST")) {
            login(ex);
            return;
        }
        Usuario usuario = autenticar(ex);
        if (ruta.equals("/api/clave") && metodo.equals("POST")) {
            cambiarClave(ex, usuario);
            return;
        }
        if (contabilidad(ex, metodo, ruta, usuario)) {
            return;
        }
        if (modulos(ex, metodo, ruta, usuario)) {
            return;
        }
        if (reportes(ex, metodo, ruta, usuario)) {
            return;
        }
        error(ex, 404, "Ruta no encontrada: " + metodo + " " + ruta);
    }

    private void login(HttpExchange ex) throws IOException {
        JsonNode b = cuerpo(ex);
        Usuario usuario = app.autenticar(texto(b, "usuario"), texto(b, "clave"));
        String token = UUID.randomUUID().toString();
        sesiones.put(token, new Sesion(usuario, System.currentTimeMillis() + 8 * 3600_000L));
        Map<String, Object> respuesta = new LinkedHashMap<>();
        respuesta.put("token", token);
        respuesta.put("usuario", usuario);
        responder(ex, 200, respuesta);
    }

    private void cambiarClave(HttpExchange ex, Usuario usuario) throws IOException {
        JsonNode b = cuerpo(ex);
        Usuario verificado = app.autenticar(usuario.login(), texto(b, "claveActual"));
        app.usuarios.cambiarClave(verificado, verificado.login(), texto(b, "claveNueva"));
        app.auditoria.registrar(verificado, "USUARIO.CLAVE", "usuario", verificado.login(),
                "Cambio de clave del usuario " + verificado.login());
        responder(ex, 200, Map.of("mensaje", "Clave actualizada"));
    }

    private Usuario autenticar(HttpExchange ex) {
        String cabecera = ex.getRequestHeaders().getFirst("Authorization");
        String token = null;
        if (cabecera != null && cabecera.startsWith("Bearer ")) {
            token = cabecera.substring(7).trim();
        }
        if (token == null) {
            String cookie = ex.getRequestHeaders().getFirst("Cookie");
            if (cookie != null) {
                for (String parte : cookie.split(";")) {
                    String[] par = parte.trim().split("=", 2);
                    if (par.length == 2 && par[0].equals("ekonova_sesion")) {
                        token = par[1];
                    }
                }
            }
        }
        if (token == null) {
            throw new NoAutorizado();
        }
        Sesion sesion = sesiones.get(token);
        if (sesion == null || sesion.expira() < System.currentTimeMillis()) {
            sesiones.remove(token);
            throw new NoAutorizado();
        }
        return sesion.usuario();
    }

    private boolean contabilidad(HttpExchange ex, String metodo, String ruta, Usuario usuario) throws IOException {
        Map<String, String> v;
        if ((v = vars("POST", "/api/logout", metodo, ruta)) != null) {
            sesiones.clear();
            responder(ex, 200, Map.of("mensaje", "Sesion cerrada"));
            return true;
        }
        if ((v = vars("GET", "/api/estado", metodo, ruta)) != null) {
            Periodo p = app.periodos.vigente();
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("empresa", app.entidad());
            r.put("periodo", p);
            r.put("usuario", usuario);
            r.put("modulos", app.periodos.modulosInstalados());
            r.put("monedas", app.comprobantes.monedas());
            r.put("comprobantesSinPostear", app.comprobantes.contarSinPostear(p.ejercicio(), p.mes()));
            r.put("modulosPendientes", app.periodos.modulosPendientesCierre(p.ejercicio(), p.mes()));
            r.put("cierre", app.cierres.estado(p.ejercicio(), p.mes()));
            r.put("entidades", app.db.entero("SELECT COUNT(*) FROM empresa"));
            responder(ex, 200, r);
            return true;
        }
        if ((v = vars("GET", "/api/cuentas", metodo, ruta)) != null) {
            boolean afectables = "true".equals(q(ex, "afectables"));
            responder(ex, 200, afectables ? app.cuentas.afectables() : app.cuentas.listar());
            return true;
        }
        if ((v = vars("POST", "/api/cuentas", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            app.cuentas.crear(usuario, texto(b, "codigo"), texto(b, "nombre"), texto(b, "tipo"),
                    texto(b, "naturaleza"), texto(b, "padre"));
            responder(ex, 200, Map.of("mensaje", "Cuenta creada"));
            return true;
        }
        if ((v = vars("DELETE", "/api/cuentas/{codigo}", metodo, ruta)) != null) {
            app.cuentas.eliminar(usuario, v.get("codigo"));
            responder(ex, 200, Map.of("mensaje", "Cuenta eliminada"));
            return true;
        }
        if ((v = vars("GET", "/api/monedas", metodo, ruta)) != null) {
            responder(ex, 200, app.comprobantes.monedas());
            return true;
        }
        if ((v = vars("GET", "/api/comprobantes", metodo, ruta)) != null) {
            Integer ejercicio = qInt(ex, "ejercicio");
            Integer mes = qInt(ex, "mes");
            String estado = q(ex, "estado");
            responder(ex, 200, app.comprobantes.listar(ejercicio, mes, estado));
            return true;
        }
        if ((v = vars("GET", "/api/comprobantes/{id}", metodo, ruta)) != null) {
            responder(ex, 200, app.comprobantes.obtener(id(v)));
            return true;
        }
        if ((v = vars("GET", "/api/comprobantes/{id}/registro", metodo, ruta)) != null) {
            Comprobante c = app.comprobantes.obtener(id(v));
            responder(ex, 200, Map.of("texto", app.comprobantes.registroVisual(c)));
            return true;
        }
        if ((v = vars("POST", "/api/comprobantes", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            Comprobante c = app.comprobantes.crear(usuario, fecha(b, "fecha"), texto(b, "tipo"),
                    texto(b, "documento"), texto(b, "descripcion"), texto(b, "moneda"), partidas(b));
            responder(ex, 200, c);
            return true;
        }
        if ((v = vars("PUT", "/api/comprobantes/{id}", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            Comprobante c = app.comprobantes.actualizar(usuario, id(v), fecha(b, "fecha"), texto(b, "tipo"),
                    texto(b, "documento"), texto(b, "descripcion"), texto(b, "moneda"), partidas(b));
            responder(ex, 200, c);
            return true;
        }
        if ((v = vars("DELETE", "/api/comprobantes/{id}", metodo, ruta)) != null) {
            app.comprobantes.eliminar(usuario, id(v));
            responder(ex, 200, Map.of("mensaje", "Comprobante eliminado"));
            return true;
        }
        if ((v = vars("POST", "/api/comprobantes/{id}/postear", metodo, ruta)) != null) {
            responder(ex, 200, app.comprobantes.postear(usuario, id(v)));
            return true;
        }
        if ((v = vars("POST", "/api/comprobantes/postear", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            List<Long> ids = new ArrayList<>();
            b.path("ids").forEach(n -> ids.add(n.asLong()));
            responder(ex, 200, app.comprobantes.postearLote(usuario, ids));
            return true;
        }
        if ((v = vars("GET", "/api/mayor", metodo, ruta)) != null) {
            int ejercicio = qInt(ex, "ejercicio") == null ? app.periodos.vigente().ejercicio()
                    : qInt(ex, "ejercicio");
            int mes = qInt(ex, "mes") == null ? app.periodos.vigente().mes() : qInt(ex, "mes");
            responder(ex, 200, app.mayor.mayor(obligatorio(q(ex, "cuenta"), "cuenta"), ejercicio, mes));
            return true;
        }
        if ((v = vars("GET", "/api/balance", metodo, ruta)) != null) {
            int ejercicio = qInt(ex, "ejercicio") == null ? app.periodos.vigente().ejercicio()
                    : qInt(ex, "ejercicio");
            int mes = qInt(ex, "mes") == null ? app.periodos.vigente().mes() : qInt(ex, "mes");
            responder(ex, 200, app.mayor.balanceComprobacion(ejercicio, mes));
            return true;
        }
        if ((v = vars("GET", "/api/periodos", metodo, ruta)) != null) {
            int ejercicio = qInt(ex, "ejercicio") == null ? app.periodos.vigente().ejercicio()
                    : qInt(ex, "ejercicio");
            responder(ex, 200, app.periodos.listar(ejercicio));
            return true;
        }
        if ((v = vars("GET", "/api/cierres/estado", metodo, ruta)) != null) {
            int ejercicio = qInt(ex, "ejercicio") == null ? app.periodos.vigente().ejercicio()
                    : qInt(ex, "ejercicio");
            int mes = qInt(ex, "mes") == null ? app.periodos.vigente().mes() : qInt(ex, "mes");
            responder(ex, 200, app.cierres.estado(ejercicio, mes));
            return true;
        }
        if ((v = vars("POST", "/api/cierres/mensual", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            app.cierres.cerrarMensual(usuario, b.path("confirmar").asBoolean(false));
            responder(ex, 200, Map.of("mensaje", "Cierre mensual ejecutado"));
            return true;
        }
        if ((v = vars("POST", "/api/cierres/nominales", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            responder(ex, 200, app.cierres.cerrarCuentasNominales(usuario, b.path("ejercicio").asInt()));
            return true;
        }
        if ((v = vars("POST", "/api/cierres/anual", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            app.cierres.cerrarAnual(usuario, b.path("ejercicio").asInt(), b.path("confirmar").asBoolean(false));
            responder(ex, 200, Map.of("mensaje", "Cierre anual ejecutado"));
            return true;
        }
        if ((v = vars("POST", "/api/cierres/modulo", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            String modulo = texto(b, "modulo");
            int ejercicio = b.path("ejercicio").asInt();
            int mes = b.path("mes").asInt();
            switch (modulo) {
                case "CAJA" ->
                    app.caja.cerrarModulo(usuario, ejercicio, mes);
                case "INVENTARIO" ->
                    app.inventario.cerrarModulo(usuario, ejercicio, mes);
                case "COBROS" ->
                    app.cobros.cerrarModulo(usuario, ejercicio, mes);
                case "FACTURACION" ->
                    app.facturacion.cerrarModulo(usuario, ejercicio, mes);
                case "ACTIVOS" ->
                    app.activos.cerrarModulo(usuario, ejercicio, mes);
                case "NOMINAS" ->
                    app.nomina.cerrarModulo(usuario, ejercicio, mes);
                default ->
                    throw new ReglaNegocioException("Modulo desconocido: " + modulo);
            }
            responder(ex, 200, Map.of("mensaje", "Modulo " + modulo + " cerrado"));
            return true;
        }
        if ((v = vars("POST", "/api/estados", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            String texto = app.estados.emitir(usuario, b.path("ejercicio").asInt(), b.path("mes").asInt(),
                    texto(b, "modelo"));
            responder(ex, 200, Map.of("texto", texto));
            return true;
        }
        if ((v = vars("GET", "/api/estados", metodo, ruta)) != null) {
            responder(ex, 200, app.estados.emitidos(qInt(ex, "ejercicio") == null
                    ? app.periodos.vigente().ejercicio() : qInt(ex, "ejercicio")));
            return true;
        }
        if ((v = vars("GET", "/api/auditoria", metodo, ruta)) != null) {
            responder(ex, 200, app.auditoria.listar(qInt(ex, "limite") == null ? 200 : qInt(ex, "limite")));
            return true;
        }
        if ((v = vars("GET", "/api/salvas", metodo, ruta)) != null) {
            responder(ex, 200, app.respaldos.historial());
            return true;
        }
        if ((v = vars("GET", "/api/salvas/disponibles", metodo, ruta)) != null) {
            responder(ex, 200, app.respaldos.salvasDisponibles());
            return true;
        }
        if ((v = vars("POST", "/api/salvas", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            Path rutaSalva = app.respaldos.salvar(usuario, texto(b, "tipo") == null ? "MANUAL" : texto(b, "tipo"));
            responder(ex, 200, Map.of("ruta", rutaSalva.toString()));
            return true;
        }
        if ((v = vars("POST", "/api/salvas/restaurar", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            app.respaldos.restaurar(usuario, Path.of(obligatorio(texto(b, "ruta"), "ruta")));
            responder(ex, 200, Map.of("mensaje", "Base de datos restaurada"));
            return true;
        }
        if ((v = vars("POST", "/api/datos/exportar", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            Path destino = b.has("directorio") ? Path.of(texto(b, "directorio"))
                    : app.config.datos().resolve("exportacion");
            responder(ex, 200, Map.of("archivos", app.respaldos.exportarCsv(destino).stream()
                    .map(Path::toString).toList()));
            return true;
        }
        if ((v = vars("POST", "/api/datos/importar", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            app.respaldos.importarCsv(usuario, Path.of(obligatorio(texto(b, "directorio"), "directorio")));
            responder(ex, 200, Map.of("mensaje", "Datos importados"));
            return true;
        }
        if ((v = vars("GET", "/api/apertura", metodo, ruta)) != null) {
            int ejercicio = qInt(ex, "ejercicio") == null ? app.periodos.vigente().ejercicio()
                    : qInt(ex, "ejercicio");
            responder(ex, 200, Map.of("existe", app.apertura.existe(ejercicio),
                    "estado", app.apertura.estado(ejercicio) == null ? "" : app.apertura.estado(ejercicio)));
            return true;
        }
        if ((v = vars("POST", "/api/apertura", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            List<Partida> saldos = new ArrayList<>();
            b.path("saldos").forEach(n -> saldos.add(Partida.de(texto(n, "cuenta"), texto(n, "descripcion"),
                    decimal(n, "debe"), decimal(n, "haber"))));
            responder(ex, 200, app.apertura.abrir(usuario, b.path("ejercicio").asInt(), saldos));
            return true;
        }
        if ((v = vars("POST", "/api/apertura/cerrar", metodo, ruta)) != null) {
            app.apertura.cerrar(usuario, cuerpo(ex).path("ejercicio").asInt());
            responder(ex, 200, Map.of("mensaje", "Apertura cerrada"));
            return true;
        }
        if ((v = vars("GET", "/api/ayuda/{proceso}", metodo, ruta)) != null) {
            String proceso = v.get("proceso");
            responder(ex, 200, app.db.uno("SELECT proceso, titulo, contenido FROM ayuda WHERE proceso = ?",
                    rs -> Map.of("proceso", rs.getString(1), "titulo", rs.getString(2),
                            "contenido", rs.getString(3)), proceso)
                    .orElseThrow(() -> new ReglaNegocioException("No existe ayuda para " + proceso)));
            return true;
        }
        return false;
    }

    private boolean modulos(HttpExchange ex, String metodo, String ruta, Usuario usuario) throws IOException {
        Map<String, String> v;
        if ((v = vars("GET", "/api/caja/cuentas", metodo, ruta)) != null) {
            responder(ex, 200, app.caja.cuentas());
            return true;
        }
        if ((v = vars("POST", "/api/caja/cuentas", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            long id = app.caja.crearCuenta(usuario, texto(b, "banco"), texto(b, "numero"), texto(b, "moneda"),
                    texto(b, "cuentaContable"), decimal(b, "saldoInicial"));
            responder(ex, 200, Map.of("id", id));
            return true;
        }
        if ((v = vars("GET", "/api/caja/movimientos", metodo, ruta)) != null) {
            long cuenta = Long.parseLong(obligatorio(q(ex, "cuenta"), "cuenta"));
            LocalDate desde = qFecha(ex, "desde") == null ? LocalDate.now().withDayOfMonth(1) : qFecha(ex, "desde");
            LocalDate hasta = qFecha(ex, "hasta") == null ? LocalDate.now() : qFecha(ex, "hasta");
            responder(ex, 200, app.caja.movimientos(cuenta, desde, hasta));
            return true;
        }
        if ((v = vars("POST", "/api/caja/movimientos", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            responder(ex, 200, app.caja.registrarMovimiento(usuario, b.path("cuentaId").asLong(),
                    fecha(b, "fecha"), texto(b, "referencia"), texto(b, "descripcion"), texto(b, "tipo"),
                    decimal(b, "importe"), texto(b, "contrapartida")));
            return true;
        }
        if ((v = vars("POST", "/api/caja/conciliaciones", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            List<Long> ids = new ArrayList<>();
            b.path("movimientos").forEach(n -> ids.add(n.asLong()));
            responder(ex, 200, app.caja.conciliar(usuario, b.path("cuentaId").asLong(), fecha(b, "fecha"),
                    decimal(b, "saldoBanco"), ids));
            return true;
        }
        if ((v = vars("GET", "/api/caja/conciliaciones/{id}", metodo, ruta)) != null) {
            responder(ex, 200, Map.of("texto", app.caja.reporteConciliacion(id(v)).texto()));
            return true;
        }
        if ((v = vars("GET", "/api/inventario/almacenes", metodo, ruta)) != null) {
            responder(ex, 200, app.inventario.almacenes());
            return true;
        }
        if ((v = vars("POST", "/api/inventario/almacenes", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            app.inventario.crearAlmacen(usuario, texto(b, "codigo"), texto(b, "nombre"));
            responder(ex, 200, Map.of("mensaje", "Almacen creado en apertura"));
            return true;
        }
        if ((v = vars("POST", "/api/inventario/almacenes/{codigo}/cerrar-apertura", metodo, ruta)) != null) {
            app.inventario.cerrarAperturaAlmacen(usuario, v.get("codigo"));
            responder(ex, 200, Map.of("mensaje", "Apertura del almacen cerrada"));
            return true;
        }
        if ((v = vars("GET", "/api/inventario/productos", metodo, ruta)) != null) {
            responder(ex, 200, app.inventario.productos());
            return true;
        }
        if ((v = vars("POST", "/api/inventario/productos", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            app.inventario.crearProducto(usuario, texto(b, "codigo"), texto(b, "nombre"), texto(b, "unidad"),
                    texto(b, "almacen"), texto(b, "cuentaInventario"));
            responder(ex, 200, Map.of("mensaje", "Producto creado"));
            return true;
        }
        if ((v = vars("POST", "/api/inventario/apertura", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            app.inventario.abrirProducto(usuario, texto(b, "producto"), decimal(b, "cantidad"),
                    decimal(b, "importe"));
            responder(ex, 200, Map.of("mensaje", "Existencia de apertura registrada"));
            return true;
        }
        if ((v = vars("GET", "/api/inventario/lotes/{id}", metodo, ruta)) != null) {
            long lote = id(v);
            responder(ex, 200, Map.of("lote", app.inventario.lote(lote),
                    "movimientos", app.inventario.movimientosLote(lote)));
            return true;
        }
        if ((v = vars("POST", "/api/inventario/lotes", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            List<InventarioService.EntradaMovimiento> movimientos = new ArrayList<>();
            b.path("movimientos").forEach(n -> movimientos.add(new InventarioService.EntradaMovimiento(
                    texto(n, "almacen"), texto(n, "producto"), texto(n, "documento"),
                    n.path("prelacion").asInt(movimientos.size() + 1), decimal(n, "cantidad"),
                    decimal(n, "importe"), decimal(n, "existenciaDoc"), texto(n, "centroCosto"),
                    texto(n, "contrapartida"))));
            responder(ex, 200, Map.of("lote", app.inventario.capturarLote(usuario, texto(b, "tipo"),
                    fecha(b, "fecha"), movimientos)));
            return true;
        }
        if ((v = vars("POST", "/api/inventario/lotes/{id}/postear", metodo, ruta)) != null) {
            responder(ex, 200, app.inventario.postearLote(usuario, id(v)));
            return true;
        }
        if ((v = vars("POST", "/api/inventario/transferencias", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            responder(ex, 200, Map.of("lote", app.inventario.transferir(usuario, texto(b, "producto"),
                    texto(b, "destino"), decimal(b, "cantidad"), texto(b, "documento"),
                    fecha(b, "fecha"))));
            return true;
        }
        if ((v = vars("GET", "/api/inventario/diferencias/{id}", metodo, ruta)) != null) {
            responder(ex, 200, Map.of("texto", app.inventario.diferencias(id(v)).texto()));
            return true;
        }
        if ((v = vars("GET", "/api/inventario/submayor/{producto}", metodo, ruta)) != null) {
            responder(ex, 200, Map.of("texto", app.inventario.submayor(v.get("producto")).texto()));
            return true;
        }
        if ((v = vars("GET", "/api/terceros", metodo, ruta)) != null) {
            responder(ex, 200, app.cobros.terceros(q(ex, "tipo")));
            return true;
        }
        if ((v = vars("POST", "/api/terceros", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            app.cobros.crearTercero(usuario, texto(b, "codigo"), texto(b, "nombre"), texto(b, "tipo"),
                    texto(b, "cuenta"), decimal(b, "limiteCredito"));
            responder(ex, 200, Map.of("mensaje", "Tercero creado"));
            return true;
        }
        if ((v = vars("GET", "/api/cobros/documentos", metodo, ruta)) != null) {
            boolean pendientes = "true".equals(q(ex, "pendientes"));
            responder(ex, 200, app.cobros.documentos(q(ex, "tipo"), q(ex, "tercero"), pendientes));
            return true;
        }
        if ((v = vars("POST", "/api/cobros/documentos", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            String tipo = texto(b, "tipo");
            if ("CXP".equals(tipo)) {
                responder(ex, 200, app.cobros.registrarCxP(usuario, texto(b, "tercero"),
                        texto(b, "documento"), fecha(b, "fecha"), fecha(b, "vencimiento"),
                        decimal(b, "importe"), texto(b, "moneda"),
                        texto(b, "cuentaGasto") == null ? "503" : texto(b, "cuentaGasto")));
            } else {
                responder(ex, 200, app.cobros.registrarCxC(usuario, texto(b, "tercero"),
                        texto(b, "documento"), fecha(b, "fecha"), fecha(b, "vencimiento"),
                        decimal(b, "importe"), texto(b, "moneda")));
            }
            return true;
        }
        if ((v = vars("POST", "/api/cobros/cobros", metodo, ruta)) != null) {
            responder(ex, 200, Map.of("id", cobrarPagar(ex, usuario, true)));
            return true;
        }
        if ((v = vars("POST", "/api/cobros/pagos", metodo, ruta)) != null) {
            responder(ex, 200, Map.of("id", cobrarPagar(ex, usuario, false)));
            return true;
        }
        if ((v = vars("POST", "/api/cobros/efectos", metodo, ruta)) != null) {
            app.cobros.transferirAEfectos(usuario, cuerpo(ex).path("documentoId").asLong());
            responder(ex, 200, Map.of("mensaje", "Documento transferido a efectos por cobrar"));
            return true;
        }
        if ((v = vars("POST", "/api/cobros/efectos/devolver", metodo, ruta)) != null) {
            app.cobros.devolverDeEfectos(usuario, cuerpo(ex).path("documentoId").asLong());
            responder(ex, 200, Map.of("mensaje", "Documento devuelto a cuentas por cobrar"));
            return true;
        }
        if ((v = vars("GET", "/api/cobros/edades", metodo, ruta)) != null) {
            responder(ex, 200, app.cobros.analisisEdades(q(ex, "tipo") == null ? "CXC" : q(ex, "tipo"),
                    qFecha(ex, "corte") == null ? LocalDate.now() : qFecha(ex, "corte")));
            return true;
        }
        if ((v = vars("GET", "/api/cobros/submayor/{tercero}", metodo, ruta)) != null) {
            responder(ex, 200, Map.of("texto", app.cobros.submayor(v.get("tercero")).texto()));
            return true;
        }
        if ((v = vars("GET", "/api/cobros/operaciones", metodo, ruta)) != null) {
            LocalDate desde = qFecha(ex, "desde") == null ? LocalDate.now().withDayOfMonth(1) : qFecha(ex, "desde");
            LocalDate hasta = qFecha(ex, "hasta") == null ? LocalDate.now() : qFecha(ex, "hasta");
            responder(ex, 200, Map.of("texto", app.cobros.registroOperaciones(
                    q(ex, "tipo") == null ? "COBRO" : q(ex, "tipo"), desde, hasta).texto()));
            return true;
        }
        if ((v = vars("GET", "/api/facturas", metodo, ruta)) != null) {
            responder(ex, 200, app.facturacion.facturas(qFecha(ex, "desde"), qFecha(ex, "hasta"),
                    q(ex, "estado")));
            return true;
        }
        if ((v = vars("GET", "/api/facturas/{id}", metodo, ruta)) != null) {
            long factura = id(v);
            responder(ex, 200, Map.of("factura", app.facturacion.factura(factura),
                    "lineas", app.facturacion.lineas(factura)));
            return true;
        }
        if ((v = vars("POST", "/api/facturas", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            responder(ex, 200, app.facturacion.emitir(usuario, texto(b, "cliente"), fecha(b, "fecha"),
                    fecha(b, "vencimiento"), lineas(b), decimal(b, "descuento")));
            return true;
        }
        if ((v = vars("POST", "/api/facturas/{id}/cancelar", metodo, ruta)) != null) {
            app.facturacion.cancelar(usuario, id(v), texto(cuerpo(ex), "motivo"));
            responder(ex, 200, Map.of("mensaje", "Factura cancelada"));
            return true;
        }
        if ((v = vars("GET", "/api/pedidos", metodo, ruta)) != null) {
            responder(ex, 200, app.facturacion.pedidosPendientes());
            return true;
        }
        if ((v = vars("POST", "/api/pedidos", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            responder(ex, 200, Map.of("id", app.facturacion.crearPedido(usuario, texto(b, "cliente"),
                    fecha(b, "fecha"), lineas(b))));
            return true;
        }
        if ((v = vars("POST", "/api/pedidos/{id}/facturar", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            responder(ex, 200, app.facturacion.facturarPedido(usuario, id(v), fecha(b, "fecha"),
                    fecha(b, "vencimiento")));
            return true;
        }
        if ((v = vars("GET", "/api/activos", metodo, ruta)) != null) {
            responder(ex, 200, app.activos.activos());
            return true;
        }
        if ((v = vars("POST", "/api/activos", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            responder(ex, 200, Map.of("id", app.activos.cargar(usuario, texto(b, "inventario"),
                    texto(b, "descripcion"), texto(b, "area"), texto(b, "cuenta"), decimal(b, "valorInicial"),
                    decimal(b, "valorResidual"), b.path("vidaMeses").asInt(), fecha(b, "fechaAlta"),
                    texto(b, "tipo"), texto(b, "cuentaDepreciacion"))));
            return true;
        }
        if ((v = vars("POST", "/api/activos/depreciar", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            responder(ex, 200, app.activos.depreciar(usuario, b.path("ejercicio").asInt(),
                    b.path("mes").asInt()));
            return true;
        }
        if ((v = vars("POST", "/api/activos/cerrar-carga", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            app.activos.cerrarCarga(usuario, b.path("ejercicio").asInt(), b.path("mes").asInt());
            responder(ex, 200, Map.of("mensaje", "Carga inicial cerrada y conciliada con el Mayor"));
            return true;
        }
        if ((v = vars("POST", "/api/activos/{id}/baja", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            app.activos.baja(usuario, id(v), fecha(b, "fecha"), texto(b, "motivo"));
            responder(ex, 200, Map.of("mensaje", "Activo dado de baja"));
            return true;
        }
        if ((v = vars("POST", "/api/activos/{id}/traslado", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            app.activos.traslado(usuario, id(v), texto(b, "area"), fecha(b, "fecha"));
            responder(ex, 200, Map.of("mensaje", "Activo trasladado"));
            return true;
        }
        if ((v = vars("POST", "/api/activos/{id}/revalorizacion", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            app.activos.revalorizar(usuario, id(v), decimal(b, "valor"), fecha(b, "fecha"));
            responder(ex, 200, Map.of("mensaje", "Activo revalorizado"));
            return true;
        }
        if ((v = vars("POST", "/api/activos/{id}/reparacion", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            app.activos.reparacion(usuario, id(v), decimal(b, "importe"), fecha(b, "fecha"),
                    texto(b, "contrapartida"));
            responder(ex, 200, Map.of("mensaje", "Reparacion registrada"));
            return true;
        }
        if ((v = vars("POST", "/api/activos/{id}/estado", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            app.activos.cambiarEstado(usuario, id(v), texto(b, "estado"), fecha(b, "fecha"),
                    texto(b, "detalle"));
            responder(ex, 200, Map.of("mensaje", "Estado del activo actualizado"));
            return true;
        }
        if ((v = vars("GET", "/api/trabajadores", metodo, ruta)) != null) {
            responder(ex, 200, app.nomina.trabajadores());
            return true;
        }
        if ((v = vars("POST", "/api/trabajadores", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            app.nomina.crearTrabajador(usuario, texto(b, "codigo"), texto(b, "nombre"),
                    decimal(b, "salarioBase"), texto(b, "categoria"));
            responder(ex, 200, Map.of("mensaje", "Trabajador creado"));
            return true;
        }
        if ((v = vars("POST", "/api/trabajadores/{codigo}/salario", metodo, ruta)) != null) {
            app.nomina.actualizarSalario(usuario, v.get("codigo"), decimal(cuerpo(ex), "salario"));
            responder(ex, 200, Map.of("mensaje", "Salario actualizado"));
            return true;
        }
        if ((v = vars("GET", "/api/nominas", metodo, ruta)) != null) {
            int ejercicio = qInt(ex, "ejercicio") == null ? app.periodos.vigente().ejercicio()
                    : qInt(ex, "ejercicio");
            int mes = qInt(ex, "mes") == null ? app.periodos.vigente().mes() : qInt(ex, "mes");
            responder(ex, 200, app.nomina.nominas(ejercicio, mes));
            return true;
        }
        if ((v = vars("POST", "/api/nominas", metodo, ruta)) != null) {
            JsonNode b = cuerpo(ex);
            List<NominaService.Entrada> entradas = new ArrayList<>();
            b.path("entradas").forEach(n -> entradas.add(new NominaService.Entrada(texto(n, "trabajador"),
                    decimal(n, "dias"), decimal(n, "otrosDescuentos"))));
            responder(ex, 200, app.nomina.calcular(usuario, texto(b, "tipo"), fecha(b, "fecha"), entradas));
            return true;
        }
        if ((v = vars("GET", "/api/nominas/{id}", metodo, ruta)) != null) {
            long nomina = id(v);
            responder(ex, 200, Map.of("nomina", app.nomina.nomina(nomina),
                    "detalles", app.nomina.detalles(nomina)));
            return true;
        }
        if ((v = vars("GET", "/api/nomina/vacaciones", metodo, ruta)) != null) {
            responder(ex, 200, Map.of("texto", app.nomina.submayorVacaciones().texto()));
            return true;
        }
        return false;
    }

    private long cobrarPagar(HttpExchange ex, Usuario usuario, boolean cobro) throws IOException {
        JsonNode b = cuerpo(ex);
        List<CobrosService.Aplicacion> aplicaciones = new ArrayList<>();
        b.path("aplicaciones").forEach(n -> aplicaciones.add(new CobrosService.Aplicacion(
                n.path("documentoId").asLong(), decimal(n, "importe"))));
        if (cobro) {
            return app.cobros.cobrar(usuario, texto(b, "tercero"), texto(b, "documento"), fecha(b, "fecha"),
                    decimal(b, "importe"), texto(b, "cuentaCaja"), aplicaciones);
        }
        return app.cobros.pagar(usuario, texto(b, "tercero"), texto(b, "documento"), fecha(b, "fecha"),
                decimal(b, "importe"), texto(b, "cuentaCaja"), aplicaciones);
    }

    private boolean reportes(HttpExchange ex, String metodo, String ruta, Usuario usuario) throws IOException {
        Map<String, String> v;
        if ((v = vars("GET", "/api/reportes/{tipo}", metodo, ruta)) != null) {
            Reporte reporte = construirReporte(v.get("tipo"), ex);
            int total = reporte.totalPaginas();
            int desde = qInt(ex, "paginaDesde") == null ? 1 : qInt(ex, "paginaDesde");
            int hasta = qInt(ex, "paginaHasta") == null ? total : qInt(ex, "paginaHasta");
            Map<String, Object> respuesta = new LinkedHashMap<>();
            respuesta.put("texto", reporte.texto(desde, hasta));
            respuesta.put("paginas", total);
            respuesta.put("tipo", v.get("tipo"));
            if ("true".equals(q(ex, "guardar"))) {
                respuesta.put("archivo", reporte.guardar(app.config.rutaReportes()).toString());
            }
            responder(ex, 200, respuesta);
            return true;
        }
        return false;
    }

    private Reporte construirReporte(String tipo, HttpExchange ex) {
        Periodo p = app.periodos.vigente();
        int ejercicio = qInt(ex, "ejercicio") == null ? p.ejercicio() : qInt(ex, "ejercicio");
        int mes = qInt(ex, "mes") == null ? p.mes() : qInt(ex, "mes");
        LocalDate hoy = LocalDate.now();
        LocalDate desde = qFecha(ex, "desde") == null ? LocalDate.of(ejercicio, 1, 1) : qFecha(ex, "desde");
        LocalDate hasta = qFecha(ex, "hasta") == null ? hoy : qFecha(ex, "hasta");
        return switch (tipo) {
            case "balance" ->
                app.reportes.balanceGeneral(ejercicio, mes);
            case "resultados" ->
                app.reportes.estadoResultados(ejercicio, mes);
            case "comprobacion" ->
                app.reportes.balanceComprobacion(ejercicio, mes);
            case "comprobantes" ->
                app.reportes.edicionComprobantes(ejercicio, mes);
            case "listado" ->
                app.reportes.listadoComprobantes(ejercicio, mes);
            case "mayor" ->
                app.reportes.consultaMayor(obligatorio(q(ex, "cuenta"), "cuenta"), ejercicio, mes);
            case "historico" ->
                app.reportes.ficheroHistorico(
                q(ex, "desdeCuenta") == null ? "101" : q(ex, "desdeCuenta"),
                q(ex, "hastaCuenta") == null ? "999" : q(ex, "hastaCuenta"),
                ejercicio, qInt(ex, "mesDesde") == null ? 1 : qInt(ex, "mesDesde"),
                qInt(ex, "mesHasta") == null ? mes : qInt(ex, "mesHasta"));
            case "inventario-productos" ->
                app.inventario.reporteProductos();
            case "inventario-saldos" ->
                app.inventario.reporteSaldos();
            case "inventario-submayor" ->
                app.inventario.submayor(obligatorio(q(ex, "producto"), "producto"));
            case "inventario-movimientos" ->
                app.inventario.reporteMovimientos(
                obligatorio(q(ex, "producto"), "producto"));
            case "inventario-ociosos" ->
                app.inventario.reporteOciosos(
                qInt(ex, "dias") == null ? 90 : qInt(ex, "dias"));
            case "inventario-lento" ->
                app.inventario.reporteLentoMovimiento(
                qInt(ex, "dias") == null ? 90 : qInt(ex, "dias"),
                qInt(ex, "movimientos") == null ? 2 : qInt(ex, "movimientos"));
            case "inventario-conteo" ->
                app.inventario.reporteConteo(
                qInt(ex, "porcentaje") == null ? 100 : qInt(ex, "porcentaje"));
            case "inventario-diferencias" ->
                app.inventario.diferencias(
                Long.parseLong(obligatorio(q(ex, "id"), "id")));
            case "cobros-edades" ->
                app.cobros.reporteEdades(q(ex, "tipo") == null ? "CXC" : q(ex, "tipo"),
                qFecha(ex, "corte") == null ? hoy : qFecha(ex, "corte"));
            case "cobros-submayor" ->
                app.cobros.submayor(obligatorio(q(ex, "tercero"), "tercero"));
            case "cobros-operaciones" ->
                app.cobros.registroOperaciones(
                q(ex, "tipo") == null ? "COBRO" : q(ex, "tipo"), desde, hasta);
            case "facturas" ->
                app.facturacion.reporteFacturas(desde, hasta, q(ex, "estado"));
            case "facturas-canceladas" ->
                app.facturacion.reporteCanceladas();
            case "plazos" ->
                app.facturacion.reportePlazos();
            case "vencimientos" ->
                app.facturacion.reporteVencimientos(hasta);
            case "pedidos" ->
                app.facturacion.reportePedidosPendientes();
            case "activos-totalmente" ->
                app.activos.totalmenteDepreciados();
            case "activos-area" ->
                app.activos.porArea();
            case "activos-submayor" ->
                app.activos.submayor(
                Long.parseLong(obligatorio(q(ex, "id"), "id")));
            case "activos-altas-bajas" ->
                app.activos.altasBajas(desde, hasta);
            case "activos-traslados" ->
                app.activos.movimientosReporte("TRASLADO");
            case "activos-revalorizaciones" ->
                app.activos.movimientosReporte("REVALORIZACION");
            case "activos-reparaciones" ->
                app.activos.movimientosReporte("REPARACION");
            case "activos-consecutivo" ->
                app.activos.consecutivo();
            case "activos-saldos" ->
                app.activos.saldos();
            case "nomina" ->
                app.nomina.reporteNomina(Long.parseLong(obligatorio(q(ex, "id"), "id")));
            case "vacaciones" ->
                app.nomina.submayorVacaciones();
            case "alerta-vacaciones" ->
                app.nomina.alerta20Dias();
            case "flujo-caja" ->
                app.caja.flujoCaja(desde, hasta);
            case "conciliacion" ->
                app.caja.reporteConciliacion(
                Long.parseLong(obligatorio(q(ex, "id"), "id")));
            case "auditoria" -> {
                Reporte r = new Reporte(app.entidad(), "Traza de auditoria", "Ultimos procesos registrados",
                        new String[]{"FECHA", "USUARIO", "PROCESO", "DETALLE"},
                        new int[]{18, 10, 24, 55},
                        new boolean[]{false, false, false, false});
                app.auditoria.listar(500).forEach(a -> r.fila(a.fecha().toString(), a.usuario(),
                        a.proceso(), a.detalle()));
                yield r;
            }
            default ->
                throw new ReglaNegocioException("Reporte no valido: " + tipo);
        };
    }

    private void estatico(HttpExchange ex, String ruta) throws IOException {
        String recurso = ruta.equals("/") ? "/web/index.html" : "/web" + ruta;
        try (InputStream in = WebServer.class.getResourceAsStream(recurso)) {
            if (in == null) {
                error(ex, 404, "Recurso no encontrado");
                return;
            }
            byte[] bytes = in.readAllBytes();
            String tipo = recurso.endsWith(".css") ? "text/css"
                    : recurso.endsWith(".js") ? "application/javascript" : "text/html";
            ex.getResponseHeaders().set("Content-Type", tipo + "; charset=UTF-8");
            ex.sendResponseHeaders(200, bytes.length);
            try (OutputStream out = ex.getResponseBody()) {
                out.write(bytes);
            }
        }
    }

    private void responder(HttpExchange ex, int estado, Object datos) throws IOException {
        byte[] bytes = json.writeValueAsBytes(datos);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(estado, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }

    private void error(HttpExchange ex, int estado, String mensaje) {
        try {
            byte[] bytes = json.writeValueAsBytes(Map.of("error", mensaje == null ? "Error" : mensaje));
            ex.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            ex.sendResponseHeaders(estado, bytes.length);
            try (OutputStream out = ex.getResponseBody()) {
                out.write(bytes);
            }
        } catch (IOException | IllegalStateException ignored) {
            // la respuesta ya fue enviada
        }
    }

    private JsonNode cuerpo(HttpExchange ex) throws IOException {
        byte[] datos = ex.getRequestBody().readAllBytes();
        if (datos.length == 0) {
            return json.createObjectNode();
        }
        return json.readTree(datos);
    }

    private static Map<String, String> vars(String metodoEsperado, String patron, String metodo, String ruta) {
        if (!metodoEsperado.equals(metodo)) {
            return null;
        }
        String[] esperado = patron.split("/");
        String[] real = ruta.split("/");
        if (esperado.length != real.length) {
            return null;
        }
        Map<String, String> valores = new HashMap<>();
        for (int i = 0; i < esperado.length; i++) {
            if (esperado[i].startsWith("{")) {
                String nombre = esperado[i].substring(1, esperado[i].length() - 1);
                if (nombre.equals("id") && !real[i].matches("\\d+")) {
                    return null;
                }
                valores.put(nombre, real[i]);
            } else if (!esperado[i].equals(real[i])) {
                return null;
            }
        }
        return valores;
    }

    private static String texto(JsonNode nodo, String campo) {
        JsonNode valor = nodo.get(campo);
        return valor == null || valor.isNull() ? null : valor.asText();
    }

    private static BigDecimal decimal(JsonNode nodo, String campo) {
        JsonNode valor = nodo.get(campo);
        return valor == null || valor.isNull() || valor.asText().isBlank() ? null
                : new BigDecimal(valor.asText().replace(",", "."));
    }

    private static LocalDate fecha(JsonNode nodo, String campo) {
        String valor = texto(nodo, campo);
        return valor == null || valor.isBlank() ? null : LocalDate.parse(valor);
    }

    private static List<Partida> partidas(JsonNode nodo) {
        List<Partida> partidas = new ArrayList<>();
        nodo.path("partidas").forEach(n -> partidas.add(Partida.de(texto(n, "cuenta"), texto(n, "descripcion"),
                decimal(n, "debe"), decimal(n, "haber"))));
        return partidas;
    }

    private static List<FacturacionService.Linea> lineas(JsonNode nodo) {
        List<FacturacionService.Linea> lineas = new ArrayList<>();
        nodo.path("lineas").forEach(n -> lineas.add(new FacturacionService.Linea(texto(n, "producto"),
                texto(n, "descripcion"), decimal(n, "cantidad"), decimal(n, "precio"),
                decimal(n, "descuento"))));
        return lineas;
    }

    private static long id(Map<String, String> vars) {
        return Long.parseLong(vars.get("id"));
    }

    private static String obligatorio(String valor, String nombre) {
        if (valor == null || valor.isBlank()) {
            throw new ReglaNegocioException("Falta el parametro " + nombre);
        }
        return valor;
    }

    private static String q(HttpExchange ex, String nombre) {
        String consulta = ex.getRequestURI().getQuery();
        if (consulta == null || consulta.isBlank()) {
            return null;
        }
        for (String parte : consulta.split("&")) {
            String[] par = parte.split("=", 2);
            if (par[0].equals(nombre) && par.length == 2) {
                return java.net.URLDecoder.decode(par[1], StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private static Integer qInt(HttpExchange ex, String nombre) {
        String valor = q(ex, nombre);
        return valor == null || valor.isBlank() ? null : Integer.parseInt(valor);
    }

    private static LocalDate qFecha(HttpExchange ex, String nombre) {
        String valor = q(ex, nombre);
        return valor == null || valor.isBlank() ? null : LocalDate.parse(valor);
    }
}
