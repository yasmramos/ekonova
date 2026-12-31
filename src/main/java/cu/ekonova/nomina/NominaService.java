package cu.ekonova.nomina;

import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.contabilidad.Comprobante;
import cu.ekonova.contabilidad.ComprobanteService;
import cu.ekonova.contabilidad.Partida;
import cu.ekonova.contabilidad.PeriodoService;
import cu.ekonova.core.Dinero;
import cu.ekonova.core.Parametros;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import cu.ekonova.db.Db;
import cu.ekonova.reportes.Reporte;
import cu.ekonova.reportes.ReporteService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Modulo de nominas: trabajadores, calculo, retenciones y submayor de vacaciones. */
public final class NominaService {

    public record Trabajador(String codigo, String nombre, BigDecimal salarioBase, String categoria,
                             boolean activo, BigDecimal diasVacaciones, BigDecimal importeVacaciones) {
    }

    public record Entrada(String trabajador, BigDecimal dias, BigDecimal otrosDescuentos) {
    }

    public record Detalle(long id, String trabajador, String nombre, BigDecimal dias, BigDecimal salario,
                          BigDecimal vacaciones, BigDecimal seguridadSocial, BigDecimal impuestoFt,
                          BigDecimal otros, BigDecimal neto) {
    }

    public record Nomina(long id, String tipo, LocalDate fecha, int ejercicio, int mes, BigDecimal total,
                         Long comprobanteId, String estado) {
    }

    private final Db db;
    private final Auditoria auditoria;
    private final ComprobanteService comprobantes;
    private final PeriodoService periodos;
    private final Parametros parametros;
    private final ReporteService reportes;

    public NominaService(Db db, Auditoria auditoria, ComprobanteService comprobantes, PeriodoService periodos,
                         Parametros parametros, ReporteService reportes) {
        this.db = db;
        this.auditoria = auditoria;
        this.comprobantes = comprobantes;
        this.periodos = periodos;
        this.parametros = parametros;
        this.reportes = reportes;
    }

    public void crearTrabajador(Usuario usuario, String codigo, String nombre, BigDecimal salarioBase,
                                String categoria) {
        if (codigo == null || codigo.isBlank() || nombre == null || nombre.isBlank()) {
            throw new ReglaNegocioException("Debe indicar codigo y nombre del trabajador");
        }
        if (salarioBase == null || salarioBase.signum() <= 0) {
            throw new ReglaNegocioException("El salario base debe ser mayor que cero");
        }
        db.ejecutar("INSERT INTO trabajador (codigo, nombre, salario_base, categoria, activo) "
                + "VALUES (?,?,?,?,TRUE)", codigo, nombre, Dinero.de(salarioBase), categoria);
        auditoria.registrar(usuario, "NOMINA.TRABAJADOR", "trabajador", codigo,
                "Trabajador creado: " + nombre);
    }

    public List<Trabajador> trabajadores() {
        return db.lista("SELECT codigo, nombre, salario_base, categoria, activo, dias_vacaciones, "
                + "importe_vacaciones FROM trabajador ORDER BY nombre", NominaService::mapearTrabajador);
    }

    public Trabajador trabajador(String codigo) {
        return db.uno("SELECT codigo, nombre, salario_base, categoria, activo, dias_vacaciones, "
                        + "importe_vacaciones FROM trabajador WHERE codigo = ?", NominaService::mapearTrabajador,
                codigo)
                .orElseThrow(() -> new ReglaNegocioException("El trabajador " + codigo + " no existe"));
    }

    public void actualizarSalario(Usuario usuario, String codigo, BigDecimal nuevoSalario) {
        trabajador(codigo);
        if (nuevoSalario == null || nuevoSalario.signum() <= 0) {
            throw new ReglaNegocioException("El salario debe ser mayor que cero");
        }
        db.ejecutar("UPDATE trabajador SET salario_base = ? WHERE codigo = ?", Dinero.de(nuevoSalario), codigo);
        auditoria.registrar(usuario, "NOMINA.SALARIO", "trabajador", codigo,
                "Salario actualizado a " + Dinero.formato(nuevoSalario));
    }

    public void crearRetencion(Usuario usuario, String trabajador, String tipo, BigDecimal importe) {
        trabajador(trabajador);
        if (importe == null || importe.signum() <= 0) {
            throw new ReglaNegocioException("El importe de la retencion debe ser mayor que cero");
        }
        db.ejecutar("INSERT INTO retencion (trabajador, tipo, importe) VALUES (?,?,?)",
                trabajador, tipo, Dinero.de(importe));
        auditoria.registrar(usuario, "NOMINA.RETENCION", "trabajador", trabajador,
                "Retencion " + tipo + " por " + Dinero.formato(importe));
    }

    public BigDecimal retencionesPendientes(String trabajador) {
        return db.decimal("SELECT COALESCE(SUM(importe),0) FROM retencion WHERE trabajador = ? AND aplicada = FALSE",
                trabajador);
    }

    public Nomina calcular(Usuario usuario, String tipo, LocalDate fecha, List<Entrada> entradas) {
        periodos.exigirAbierto(fecha, "calcular la nomina");
        String tipoNormalizado = tipo == null ? "" : tipo.toUpperCase();
        if (!List.of("SUELDO", "JORNAL", "VACACIONES").contains(tipoNormalizado)) {
            throw new ReglaNegocioException("Tipo de nomina no valido: use SUELDO, JORNAL o VACACIONES");
        }
        if (entradas == null || entradas.isEmpty()) {
            throw new ReglaNegocioException("Debe incluir al menos un trabajador en la nomina");
        }
        BigDecimal pctVacaciones = parametros.decimal("nomina.pct_vacaciones");
        BigDecimal pctSeguridadSocial = parametros.decimal("nomina.pct_seguridad_social");
        BigDecimal pctImpuesto = parametros.decimal("nomina.pct_impuesto_ft");
        return db.transaccion(() -> {
            long nominaId = db.insertar("INSERT INTO nomina (tipo, fecha, ejercicio, mes, total, estado) "
                    + "VALUES (?,?,?,?,0,'CALCULADA')", tipoNormalizado, fecha, fecha.getYear(),
                    fecha.getMonthValue());
            BigDecimal totalBruto = BigDecimal.ZERO;
            BigDecimal totalVacaciones = BigDecimal.ZERO;
            BigDecimal totalSeguridadSocial = BigDecimal.ZERO;
            BigDecimal totalImpuesto = BigDecimal.ZERO;
            BigDecimal totalNeto = BigDecimal.ZERO;
            BigDecimal totalOtros = BigDecimal.ZERO;
            for (Entrada e : entradas) {
                Trabajador t = trabajador(e.trabajador());
                if (!t.activo()) {
                    throw new ReglaNegocioException("El trabajador " + t.codigo() + " no esta activo");
                }
                BigDecimal dias = e.dias() == null ? BigDecimal.valueOf(30) : e.dias();
                if (dias.signum() <= 0) {
                    throw new ReglaNegocioException("Los dias trabajados del trabajador " + t.codigo()
                            + " deben ser mayores que cero");
                }
                BigDecimal bruto = "JORNAL".equals(tipoNormalizado)
                        ? t.salarioBase().multiply(dias)
                        : t.salarioBase().multiply(dias).divide(BigDecimal.valueOf(30), 2, RoundingMode.HALF_UP);
                BigDecimal vacaciones = Dinero.porcentaje(bruto, pctVacaciones);
                BigDecimal seguridadSocial = Dinero.porcentaje(bruto, pctSeguridadSocial);
                BigDecimal impuesto = Dinero.porcentaje(bruto, pctImpuesto);
                BigDecimal otros = e.otrosDescuentos() == null
                        ? retencionesPendientes(t.codigo()) : e.otrosDescuentos();
                BigDecimal neto = bruto.subtract(seguridadSocial).subtract(otros);
                db.ejecutar("INSERT INTO nomina_detalle (nomina_id, trabajador, dias, salario, vacaciones, "
                                + "seguridad_social, impuesto_ft, otros_descuentos, neto) "
                                + "VALUES (?,?,?,?,?,?,?,?,?)",
                        nominaId, t.codigo(), dias, Dinero.de(bruto), vacaciones, seguridadSocial,
                        impuesto, Dinero.de(otros), Dinero.de(neto));
                if ("VACACIONES".equals(tipoNormalizado)) {
                    db.ejecutar("UPDATE trabajador SET dias_vacaciones = GREATEST(dias_vacaciones - ?, 0), "
                                    + "importe_vacaciones = GREATEST(importe_vacaciones - ?, 0) WHERE codigo = ?",
                            dias, Dinero.de(bruto), t.codigo());
                } else {
                    db.ejecutar("UPDATE trabajador SET dias_vacaciones = dias_vacaciones + ?, "
                                    + "importe_vacaciones = importe_vacaciones + ? WHERE codigo = ?",
                            dias.multiply(BigDecimal.valueOf(2.5)).divide(BigDecimal.valueOf(30), 2,
                                    RoundingMode.HALF_UP), vacaciones, t.codigo());
                }
                db.ejecutar("UPDATE retencion SET aplicada = TRUE, nomina_id = ? "
                        + "WHERE trabajador = ? AND aplicada = FALSE", nominaId, t.codigo());
                totalBruto = totalBruto.add(bruto);
                totalVacaciones = totalVacaciones.add(vacaciones);
                totalSeguridadSocial = totalSeguridadSocial.add(seguridadSocial);
                totalImpuesto = totalImpuesto.add(impuesto);
                totalOtros = totalOtros.add(otros);
                totalNeto = totalNeto.add(neto);
            }
            List<Partida> partidas = new ArrayList<>();
            partidas.add(Partida.de("502", "Nomina de " + tipoNormalizado.toLowerCase(), totalBruto,
                    BigDecimal.ZERO));
            partidas.add(Partida.de("506", "Vacaciones (9.09 por ciento)", totalVacaciones, BigDecimal.ZERO));
            partidas.add(Partida.de("507", "Impuesto fuerza de trabajo", totalImpuesto, BigDecimal.ZERO));
            partidas.add(Partida.de("214", "Nomina por pagar", BigDecimal.ZERO, totalNeto));
            partidas.add(Partida.de("211", "Seguridad social por pagar", BigDecimal.ZERO, totalSeguridadSocial));
            partidas.add(Partida.de("215", "Vacaciones por pagar", BigDecimal.ZERO, totalVacaciones));
            partidas.add(Partida.de("212", "Impuesto fuerza de trabajo por pagar", BigDecimal.ZERO, totalImpuesto));
            if (totalOtros.signum() > 0) {
                partidas.add(Partida.de("213", "Retenciones y descuentos por pagar", BigDecimal.ZERO, totalOtros));
            }
            Comprobante c = comprobantes.crear(usuario, fecha, "NOMINA", "NOMINA-" + nominaId,
                    "Nomina de " + tipoNormalizado.toLowerCase(), "CUP", partidas);
            c = comprobantes.postear(usuario, c.id());
            db.ejecutar("UPDATE nomina SET total = ?, comprobante_id = ?, estado = 'CONTABILIZADA' WHERE id = ?",
                    Dinero.de(totalBruto), c.id(), nominaId);
            auditoria.registrar(usuario, "NOMINA.CALCULAR", "nomina", nominaId,
                    "Nomina " + tipoNormalizado + " por " + Dinero.formato(totalBruto)
                            + " CUP bruto y " + Dinero.formato(totalNeto) + " CUP neto");
            return nomina(nominaId);
        });
    }

    public Nomina nomina(long id) {
        return db.uno("SELECT id, tipo, fecha, ejercicio, mes, total, comprobante_id, estado FROM nomina "
                + "WHERE id = ?", rs -> new Nomina(rs.getLong(1), rs.getString(2), rs.getDate(3).toLocalDate(),
                rs.getInt(4), rs.getInt(5), rs.getBigDecimal(6), (Long) rs.getObject(7), rs.getString(8)), id)
                .orElseThrow(() -> new ReglaNegocioException("La nomina " + id + " no existe"));
    }

    public List<Nomina> nominas(int ejercicio, int mes) {
        return db.lista("SELECT id, tipo, fecha, ejercicio, mes, total, comprobante_id, estado FROM nomina "
                        + "WHERE ejercicio = ? AND mes = ? ORDER BY id",
                rs -> new Nomina(rs.getLong(1), rs.getString(2), rs.getDate(3).toLocalDate(), rs.getInt(4),
                        rs.getInt(5), rs.getBigDecimal(6), (Long) rs.getObject(7), rs.getString(8)),
                ejercicio, mes);
    }

    public List<Detalle> detalles(long nominaId) {
        return db.lista("SELECT d.id, d.trabajador, t.nombre, d.dias, d.salario, d.vacaciones, "
                + "d.seguridad_social, d.impuesto_ft, d.otros_descuentos, d.neto "
                + "FROM nomina_detalle d JOIN trabajador t ON t.codigo = d.trabajador "
                + "WHERE d.nomina_id = ? ORDER BY d.id",
                rs -> new Detalle(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getBigDecimal(4),
                        rs.getBigDecimal(5), rs.getBigDecimal(6), rs.getBigDecimal(7), rs.getBigDecimal(8),
                        rs.getBigDecimal(9), rs.getBigDecimal(10)), nominaId);
    }

    public Reporte reporteNomina(long nominaId) {
        Nomina n = nomina(nominaId);
        Reporte r = new Reporte(reportes.entidad(), "Nomina de " + n.tipo().toLowerCase(),
                "Nomina No. " + nominaId + " del " + n.fecha(),
                new String[]{"CODIGO", "TRABAJADOR", "DIAS", "SALARIO", "VACAC.", "SEG. SOC.", "IMP. F.T.",
                        "OTROS", "NETO"},
                new int[]{8, 24, 7, 12, 10, 10, 10, 10, 12},
                new boolean[]{false, false, true, true, true, true, true, true, true});
        for (Detalle d : detalles(nominaId)) {
            r.fila(d.trabajador(), d.nombre(), d.dias(), d.salario(), d.vacaciones(), d.seguridadSocial(),
                    d.impuestoFt(), d.otros(), d.neto());
        }
        return r;
    }

    public Reporte submayorVacaciones() {
        Reporte r = new Reporte(reportes.entidad(), "Submayor de vacaciones",
                "Acumulado por trabajador en tiempo e importe",
                new String[]{"CODIGO", "TRABAJADOR", "DIAS ACUM.", "IMPORTE ACUM.", "ALERTA"},
                new int[]{8, 30, 11, 15, 12},
                new boolean[]{false, false, true, true, false});
        for (Trabajador t : trabajadores()) {
            r.fila(t.codigo(), t.nombre(), t.diasVacaciones(), t.importeVacaciones(),
                    t.diasVacaciones().compareTo(BigDecimal.valueOf(20)) > 0 ? "MAS DE 20 DIAS" : "");
        }
        return r;
    }

    public Reporte alerta20Dias() {
        Reporte r = new Reporte(reportes.entidad(), "Alerta de vacaciones acumuladas",
                "Trabajadores con mas de 20 dias acumulados",
                new String[]{"CODIGO", "TRABAJADOR", "DIAS ACUM.", "IMPORTE ACUM."},
                new int[]{8, 34, 12, 16},
                new boolean[]{false, false, true, true});
        for (Trabajador t : trabajadores()) {
            if (t.diasVacaciones().compareTo(BigDecimal.valueOf(20)) > 0) {
                r.fila(t.codigo(), t.nombre(), t.diasVacaciones(), t.importeVacaciones());
            }
        }
        return r;
    }

    public void cerrarModulo(Usuario usuario, int ejercicio, int mes) {
        periodos.cerrarModulo(usuario, "NOMINAS", ejercicio, mes);
    }

    private static Trabajador mapearTrabajador(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Trabajador(rs.getString(1), rs.getString(2), rs.getBigDecimal(3), rs.getString(4),
                rs.getBoolean(5), rs.getBigDecimal(6), rs.getBigDecimal(7));
    }
}
