package cu.ekonova.contabilidad;

import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.core.Dinero;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import cu.ekonova.db.Db;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Captacion, correccion, posteo y consulta de comprobantes de operaciones. */
public final class ComprobanteService {

    public static final Set<String> TIPOS = Set.of("OPERACION", "APERTURA", "CIERRE", "DEPRECIACION",
            "NOMINA", "INVENTARIO", "COBRO", "PAGO", "FACTURA", "RECTIFICATIVO");

    private final Db db;
    private final Auditoria auditoria;
    private final PeriodoService periodos;
    private final CuentaService cuentas;

    public ComprobanteService(Db db, Auditoria auditoria, PeriodoService periodos, CuentaService cuentas) {
        this.db = db;
        this.auditoria = auditoria;
        this.periodos = periodos;
        this.cuentas = cuentas;
    }

    public Comprobante crear(Usuario usuario, LocalDate fecha, String tipo, String documento,
                             String descripcion, String moneda, List<Partida> partidas) {
        return crearInterno(usuario, fecha, tipo, documento, descripcion, moneda, partidas, false);
    }

    /** Comprobantes generados por procesos del sistema (apertura, cierre, depreciacion, nomina). */
    public Comprobante crearSistema(Usuario usuario, LocalDate fecha, String tipo, String documento,
                                    String descripcion, String moneda, List<Partida> partidas) {
        return crearInterno(usuario, fecha, tipo, documento, descripcion, moneda, partidas, true);
    }

    private Comprobante crearInterno(Usuario usuario, LocalDate fecha, String tipo, String documento,
                                     String descripcion, String moneda, List<Partida> partidas, boolean sistema) {
        exigirEscritura(usuario);
        if (fecha == null) {
            throw new ReglaNegocioException("La fecha del comprobante es obligatoria");
        }
        if (sistema) {
            if (periodos.porFecha(fecha).isEmpty()) {
                throw new ReglaNegocioException("La fecha " + fecha + " no pertenece a ningun periodo contable");
            }
        } else {
            periodos.exigirAbierto(fecha, "registrar el comprobante");
        }
        String tipoNormalizado = tipo == null ? "OPERACION" : tipo.trim().toUpperCase();
        if (!TIPOS.contains(tipoNormalizado)) {
            throw new ReglaNegocioException("Tipo de comprobante no valido: " + tipo);
        }
        String documentoPrimario = documento == null ? "" : documento.trim();
        if (documentoPrimario.isEmpty()) {
            throw new ReglaNegocioException("El numero del documento primario es obligatorio");
        }
        if (documentoPrimario.length() > 60) {
            throw new ReglaNegocioException("El numero del documento primario admite hasta 60 caracteres");
        }
        BigDecimal tasa = tasa(moneda);
        List<Partida> normalizadas = validarPartidas(partidas, tasa);
        BigDecimal totalDebe = normalizadas.stream().map(Partida::debeCup)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalHaber = normalizadas.stream().map(Partida::haberCup)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        String estado = Dinero.iguales(totalDebe, totalHaber) ? Comprobante.CUADRADO : Comprobante.DESCUADRADO;

        long id = db.insertar("INSERT INTO comprobante (numero, fecha, tipo, documento, descripcion, moneda, tasa, "
                        + "estado, total_debe, total_haber, ejercicio, mes, origen, creado_por, creado_en) "
                        + "VALUES (NULL,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                fecha, tipoNormalizado, documentoPrimario,
                descripcion == null ? "" : descripcion.trim(), moneda.toUpperCase(), tasa, estado,
                Dinero.de(totalDebe), Dinero.de(totalHaber), fecha.getYear(), fecha.getMonthValue(),
                sistema ? "SISTEMA" : "USUARIO", usuario.login(), LocalDateTime.now());
        insertarPartidas(id, normalizadas);
        Comprobante creado = obtener(id);
        auditoria.registrar(usuario, "COMPROBANTE.CREAR", "comprobante", id,
                "Comprobante " + creado.tipo() + " doc. " + documentoPrimario + " por "
                        + Dinero.formato(totalDebe) + " CUP (" + estado + ")");
        return creado;
    }

    public Comprobante actualizar(Usuario usuario, long id, LocalDate fecha, String tipo, String documento,
                                  String descripcion, String moneda, List<Partida> partidas) {
        exigirEscritura(usuario);
        Comprobante actual = obtener(id);
        if (actual.posteado()) {
            throw new ReglaNegocioException("El comprobante ya fue traspasado al Mayor y no puede modificarse");
        }
        if (fecha == null) {
            throw new ReglaNegocioException("La fecha del comprobante es obligatoria");
        }
        periodos.exigirAbierto(fecha, "modificar el comprobante");
        String tipoNormalizado = tipo == null ? actual.tipo() : tipo.trim().toUpperCase();
        if (!TIPOS.contains(tipoNormalizado)) {
            throw new ReglaNegocioException("Tipo de comprobante no valido: " + tipo);
        }
        String documentoPrimario = documento == null ? "" : documento.trim();
        if (documentoPrimario.isEmpty()) {
            throw new ReglaNegocioException("El numero del documento primario es obligatorio");
        }
        BigDecimal tasa = tasa(moneda);
        List<Partida> normalizadas = validarPartidas(partidas, tasa);
        BigDecimal totalDebe = normalizadas.stream().map(Partida::debeCup).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalHaber = normalizadas.stream().map(Partida::haberCup).reduce(BigDecimal.ZERO, BigDecimal::add);
        String estado = Dinero.iguales(totalDebe, totalHaber) ? Comprobante.CUADRADO : Comprobante.DESCUADRADO;
        db.ejecutar("UPDATE comprobante SET fecha=?, tipo=?, documento=?, descripcion=?, moneda=?, tasa=?, "
                        + "estado=?, total_debe=?, total_haber=?, ejercicio=?, mes=? WHERE id=?",
                fecha, tipoNormalizado, documentoPrimario, descripcion == null ? "" : descripcion.trim(),
                moneda.toUpperCase(), tasa, estado, Dinero.de(totalDebe), Dinero.de(totalHaber),
                fecha.getYear(), fecha.getMonthValue(), id);
        db.ejecutar("DELETE FROM partida WHERE comprobante_id = ?", id);
        insertarPartidas(id, normalizadas);
        auditoria.registrar(usuario, "COMPROBANTE.ACTUALIZAR", "comprobante", id,
                "Comprobante actualizado; total " + Dinero.formato(totalDebe) + " CUP (" + estado + ")");
        return obtener(id);
    }

    public void eliminar(Usuario usuario, long id) {
        exigirEscritura(usuario);
        Comprobante c = obtener(id);
        if (c.posteado()) {
            throw new ReglaNegocioException("No se puede borrar el comprobante " + c.numeroTexto()
                    + ": ya fue traspasado al Mayor");
        }
        db.ejecutar("DELETE FROM comprobante WHERE id = ?", id);
        auditoria.registrar(usuario, "COMPROBANTE.ELIMINAR", "comprobante", id,
                "Comprobante borrado (no posteado), doc. " + c.documento());
    }

    public Comprobante postear(Usuario usuario, long id) {
        return postearInterno(usuario, id, false);
    }

    public Comprobante postearSistema(Usuario usuario, long id) {
        return postearInterno(usuario, id, true);
    }

    private Comprobante postearInterno(Usuario usuario, long id, boolean sistema) {
        exigirEscritura(usuario);
        Comprobante c = obtener(id);
        if (c.posteado()) {
            throw new ReglaNegocioException("El comprobante " + c.numeroTexto() + " ya fue traspasado al Mayor");
        }
        if (!c.cuadrado()) {
            throw new ReglaNegocioException("No se puede postear un comprobante descuadrado. Diferencia: "
                    + Dinero.formato(c.diferencia()) + " CUP");
        }
        if (!sistema) {
            periodos.exigirAbierto(c.fecha(), "postear el comprobante");
        }
        int numero = siguienteNumero(c.ejercicio());
        db.ejecutar("UPDATE comprobante SET numero=?, estado='POSTEADO', posteado_por=?, posteado_en=? WHERE id=?",
                numero, usuario.login(), LocalDateTime.now(), id);
        auditoria.registrar(usuario, "COMPROBANTE.POSTEAR", "comprobante", id,
                "Registro previo al posteo:\n" + registroVisual(c));
        return obtener(id);
    }

    public List<Comprobante> postearLote(Usuario usuario, List<Long> ids) {
        List<Comprobante> resultado = new ArrayList<>();
        for (Long id : ids) {
            resultado.add(postear(usuario, id));
        }
        return resultado;
    }

    public Comprobante obtener(long id) {
        Comprobante cabecera = db.uno("SELECT id, numero, fecha, tipo, documento, descripcion, moneda, tasa, estado, "
                        + "total_debe, total_haber, ejercicio, mes, origen, creado_por, creado_en, posteado_por, "
                        + "posteado_en FROM comprobante WHERE id = ?", ComprobanteService::mapear, id)
                .orElseThrow(() -> new ReglaNegocioException("El comprobante " + id + " no existe"));
        return conPartidas(cabecera);
    }

    public List<Comprobante> listar(Integer ejercicio, Integer mes, String estado) {
        StringBuilder sql = new StringBuilder("SELECT id, numero, fecha, tipo, documento, descripcion, moneda, tasa, "
                + "estado, total_debe, total_haber, ejercicio, mes, origen, creado_por, creado_en, posteado_por, "
                + "posteado_en FROM comprobante WHERE 1=1");
        List<Object> parametros = new ArrayList<>();
        if (ejercicio != null) {
            sql.append(" AND ejercicio = ?");
            parametros.add(ejercicio);
        }
        if (mes != null) {
            sql.append(" AND mes = ?");
            parametros.add(mes);
        }
        if (estado != null && !estado.isBlank()) {
            sql.append(" AND estado = ?");
            parametros.add(estado);
        }
        sql.append(" ORDER BY fecha, id");
        return db.lista(sql.toString(), ComprobanteService::mapear, parametros.toArray());
    }

    public int contarSinPostear(int ejercicio, int mes) {
        return db.entero("SELECT COUNT(*) FROM comprobante WHERE ejercicio=? AND mes=? AND estado <> 'POSTEADO'",
                ejercicio, mes);
    }

    public int siguienteNumero(int ejercicio) {
        return db.entero("SELECT COALESCE(MAX(numero),0) + 1 FROM comprobante WHERE ejercicio = ?", ejercicio);
    }

    public List<Moneda> monedas() {
        return db.lista("SELECT codigo, nombre, tasa_cup FROM moneda ORDER BY codigo",
                rs -> new Moneda(rs.getString(1), rs.getString(2), rs.getBigDecimal(3)));
    }

    public BigDecimal tasa(String moneda) {
        if (moneda == null || moneda.isBlank()) {
            throw new ReglaNegocioException("Debe indicar la moneda del comprobante");
        }
        return db.uno("SELECT tasa_cup FROM moneda WHERE codigo = ?", rs -> rs.getBigDecimal(1),
                        moneda.trim().toUpperCase())
                .orElseThrow(() -> new ReglaNegocioException("La moneda " + moneda + " no esta registrada"));
    }

    private List<Partida> validarPartidas(List<Partida> partidas, BigDecimal tasa) {
        if (partidas == null || partidas.size() < 2) {
            throw new ReglaNegocioException("El comprobante debe tener al menos dos partidas");
        }
        List<Partida> resultado = new ArrayList<>();
        int linea = 1;
        for (Partida p : partidas) {
            if (p == null || p.cuenta() == null || p.cuenta().isBlank()) {
                throw new ReglaNegocioException("La partida " + linea + " no tiene cuenta");
            }
            Cuenta cuenta = cuentas.obtener(p.cuenta());
            if (!cuenta.activa()) {
                throw new ReglaNegocioException("La cuenta " + cuenta.codigo() + " esta inactiva");
            }
            if (!cuentas.esAfectable(cuenta.codigo())) {
                throw new ReglaNegocioException("La cuenta " + cuenta.codigo()
                        + " es de agrupacion; seleccione una subcuenta afectable");
            }
            BigDecimal debe = Dinero.de(p.debe());
            BigDecimal haber = Dinero.de(p.haber());
            if (debe.signum() < 0 || haber.signum() < 0) {
                throw new ReglaNegocioException("Los importes de la partida " + linea + " no pueden ser negativos");
            }
            if (debe.signum() > 0 && haber.signum() > 0) {
                throw new ReglaNegocioException("La partida " + linea
                        + " no puede tener debito y credito a la vez");
            }
            if (debe.signum() == 0 && haber.signum() == 0) {
                throw new ReglaNegocioException("La partida " + linea + " no tiene importe");
            }
            String detalle = (p.descripcion() == null || p.descripcion().isBlank())
                    ? cuenta.nombre() : p.descripcion().trim();
            resultado.add(new Partida(linea, cuenta.codigo(), detalle, debe, haber,
                    Dinero.de(debe.multiply(tasa)), Dinero.de(haber.multiply(tasa)), p.centroCosto())
                    .conLinea(linea));
            linea++;
        }
        BigDecimal total = resultado.stream().map(Partida::debeCup).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.signum() == 0) {
            throw new ReglaNegocioException("El importe total del comprobante debe ser mayor que cero");
        }
        return resultado;
    }

    private void insertarPartidas(long comprobanteId, List<Partida> partidas) {
        for (Partida p : partidas) {
            db.ejecutar("INSERT INTO partida (comprobante_id, linea, cuenta, descripcion, debe, haber, debe_cup, "
                            + "haber_cup, centro_costo) VALUES (?,?,?,?,?,?,?,?,?)",
                    comprobanteId, p.linea(), p.cuenta(), p.descripcion(), p.debe(), p.haber(),
                    p.debeCup(), p.haberCup(), p.centroCosto());
        }
    }

    private Comprobante conPartidas(Comprobante c) {
        List<Partida> partidas = db.lista("SELECT linea, cuenta, descripcion, debe, haber, debe_cup, haber_cup, "
                + "centro_costo FROM partida WHERE comprobante_id = ? ORDER BY linea", rs -> new Partida(
                rs.getInt("linea"),
                rs.getString("cuenta"),
                rs.getString("descripcion"),
                rs.getBigDecimal("debe"),
                rs.getBigDecimal("haber"),
                rs.getBigDecimal("debe_cup"),
                rs.getBigDecimal("haber_cup"),
                rs.getString("centro_costo")), c.id());
        return new Comprobante(c.id(), c.numero(), c.fecha(), c.tipo(), c.documento(), c.descripcion(),
                c.moneda(), c.tasa(), c.estado(), c.totalDebe(), c.totalHaber(), c.ejercicio(), c.mes(),
                c.origen(), c.creadoPor(), c.creadoEn(), c.posteadoPor(), c.posteadoEn(), partidas);
    }

    /** Registro impreso o visual que se emite antes del posteo (requisito del modulo de Contabilidad). */
    public String registroVisual(Comprobante c) {
        StringBuilder sb = new StringBuilder();
        sb.append("COMPROBANTE ").append(c.numeroTexto()).append("  FECHA: ").append(c.fecha())
                .append("  TIPO: ").append(c.tipo()).append('\n');
        sb.append("DOCUMENTO PRIMARIO: ").append(c.documento()).append("  MONEDA: ").append(c.moneda())
                .append("  TASA: ").append(c.tasa()).append('\n');
        sb.append("DESCRIPCION: ").append(c.descripcion()).append('\n');
        sb.append("----------------------------------------------------------------------------\n");
        for (Partida p : c.partidas()) {
            sb.append(String.format("%-8s %-6s %-34s %14s %14s%n", p.linea(), p.cuenta(),
                    recortar(p.descripcion(), 34), Dinero.formato(p.debeCup()), Dinero.formato(p.haberCup())));
        }
        sb.append("----------------------------------------------------------------------------\n");
        sb.append(String.format("%-49s %14s %14s%n", "TOTALES", Dinero.formato(c.totalDebe()),
                Dinero.formato(c.totalHaber())));
        return sb.toString();
    }

    private static String recortar(String texto, int largo) {
        if (texto == null) {
            return "";
        }
        return texto.length() <= largo ? texto : texto.substring(0, largo - 1) + ".";
    }

    private void exigirEscritura(Usuario usuario) {
        if (usuario == null) {
            throw new ReglaNegocioException("Debe iniciar sesion para realizar esta operacion");
        }
        if (!usuario.puedeEscribir()) {
            throw new ReglaNegocioException("El usuario " + usuario.login() + " no tiene permisos de escritura");
        }
    }

    private static Comprobante mapear(java.sql.ResultSet rs) throws java.sql.SQLException {
        int numero = rs.getInt("numero");
        boolean sinNumero = rs.wasNull();
        return new Comprobante(
                rs.getLong("id"),
                sinNumero ? null : numero,
                rs.getDate("fecha").toLocalDate(),
                rs.getString("tipo"),
                rs.getString("documento"),
                rs.getString("descripcion"),
                rs.getString("moneda"),
                rs.getBigDecimal("tasa"),
                rs.getString("estado"),
                rs.getBigDecimal("total_debe"),
                rs.getBigDecimal("total_haber"),
                rs.getInt("ejercicio"),
                rs.getInt("mes"),
                rs.getString("origen"),
                rs.getString("creado_por"),
                rs.getTimestamp("creado_en").toLocalDateTime(),
                rs.getString("posteado_por"),
                rs.getTimestamp("posteado_en") == null ? null : rs.getTimestamp("posteado_en").toLocalDateTime(),
                List.of());
    }
}
