package cu.ekonova.contabilidad;

import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.auditoria.RespaldoService;
import cu.ekonova.core.ConfirmacionRequeridaException;
import cu.ekonova.core.Dinero;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import cu.ekonova.db.Db;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Cierres mensual y anual, y cierre contable de las cuentas nominales. */
public final class CierreService {

    public record EstadoCierre(int ejercicio, int mes, int comprobantesSinPostear,
                               List<String> modulosPendientes, boolean cuadrado,
                               boolean nominalesCerradas, boolean estadosEmitidos) {
    }

    private final Db db;
    private final Auditoria auditoria;
    private final PeriodoService periodos;
    private final ComprobanteService comprobantes;
    private final RespaldoService respaldos;

    public CierreService(Db db, Auditoria auditoria, PeriodoService periodos,
                         ComprobanteService comprobantes, RespaldoService respaldos) {
        this.db = db;
        this.auditoria = auditoria;
        this.periodos = periodos;
        this.comprobantes = comprobantes;
        this.respaldos = respaldos;
    }

    public EstadoCierre estado(int ejercicio, int mes) {
        List<String> pendientes = periodos.modulosPendientesCierre(ejercicio, mes);
        int sinPostear = comprobantes.contarSinPostear(ejercicio, mes);
        BigDecimal nominal = saldoNominal(ejercicio);
        boolean estados = db.existe("SELECT COUNT(*) FROM estado_emitido WHERE ejercicio = ? "
                + "AND modelo IN ('BALANCE GENERAL','ESTADO DE RESULTADOS')", ejercicio)
                && db.entero("SELECT COUNT(DISTINCT modelo) FROM estado_emitido WHERE ejercicio = ? "
                + "AND modelo IN ('BALANCE GENERAL','ESTADO DE RESULTADOS')", ejercicio) == 2;
        return new EstadoCierre(ejercicio, mes, sinPostear, pendientes, sinPostear == 0 && pendientes.isEmpty(),
                nominal.signum() == 0, estados);
    }

    public void cerrarMensual(Usuario usuario, boolean confirmarSalva) {
        Periodo periodo = periodos.vigente();
        if (!periodo.abierto()) {
            throw new ReglaNegocioException("No existe un periodo contable abierto. Ejecute el cierre anual "
                    + "o abra un periodo antes de continuar");
        }
        int sinPostear = comprobantes.contarSinPostear(periodo.ejercicio(), periodo.mes());
        if (sinPostear > 0) {
            throw new ReglaNegocioException("No se puede cerrar el periodo " + periodo.descripcion()
                    + ": quedan " + sinPostear + " comprobantes sin postear al Mayor");
        }
        List<String> pendientes = periodos.modulosPendientesCierre(periodo.ejercicio(), periodo.mes());
        if (!pendientes.isEmpty()) {
            throw new ReglaNegocioException("No se puede cerrar el periodo " + periodo.descripcion()
                    + ": faltan los cierres de los modulos " + String.join(", ", pendientes));
        }
        if (!confirmarSalva) {
            throw new ConfirmacionRequeridaException("Antes de cerrar el periodo " + periodo.descripcion()
                    + " el sistema realizara una salva de informacion. Confirme para continuar.");
        }
        respaldos.salvar(usuario, "CIERRE-MENSUAL");
        periodos.cerrar(periodo);
        if (periodo.mes() < 12) {
            periodos.abrir(periodo.siguiente());
        }
        auditoria.registrar(usuario, "CIERRE.MENSUAL", "periodo",
                periodo.ejercicio() + "-" + periodo.mes(),
                "Cierre mensual del periodo " + periodo.descripcion() + " con salva previa");
    }

    /** Cierra las cuentas nominales (ingresos y gastos) contra el resultado del ejercicio. */
    public Comprobante cerrarCuentasNominales(Usuario usuario, int ejercicio) {
        Periodo diciembre = periodos.obtener(ejercicio, 12);
        if (diciembre.abierto()) {
            throw new ReglaNegocioException("Primero debe cerrar el mes de diciembre del ejercicio " + ejercicio);
        }
        List<Object[]> saldos = db.lista("SELECT p.cuenta, SUM(p.debe_cup - p.haber_cup) AS saldo, cu.nombre "
                        + "FROM partida p JOIN comprobante c ON c.id = p.comprobante_id "
                        + "JOIN cuenta cu ON cu.codigo = p.cuenta "
                        + "WHERE c.estado = 'POSTEADO' AND c.ejercicio = ? AND cu.es_nominal = TRUE "
                        + "GROUP BY p.cuenta, cu.nombre HAVING SUM(p.debe_cup - p.haber_cup) <> 0 ORDER BY p.cuenta",
                rs -> new Object[]{rs.getString(1), rs.getBigDecimal(2), rs.getString(3)}, ejercicio);
        if (saldos.isEmpty()) {
            throw new ReglaNegocioException("Las cuentas nominales del ejercicio " + ejercicio
                    + " ya estan cerradas");
        }
        List<Partida> partidas = new ArrayList<>();
        BigDecimal debe = BigDecimal.ZERO;
        BigDecimal haber = BigDecimal.ZERO;
        for (Object[] fila : saldos) {
            String cuenta = (String) fila[0];
            BigDecimal saldo = (BigDecimal) fila[1];
            String nombre = (String) fila[2];
            if (saldo.signum() > 0) {
                partidas.add(Partida.de(cuenta, "Cierre de " + nombre, BigDecimal.ZERO, saldo));
                haber = haber.add(saldo);
            } else {
                partidas.add(Partida.de(cuenta, "Cierre de " + nombre, saldo.negate(), BigDecimal.ZERO));
                debe = debe.add(saldo.negate());
            }
        }
        BigDecimal diferencia = debe.subtract(haber);
        if (diferencia.signum() > 0) {
            partidas.add(Partida.de("320", "Resultado del ejercicio", BigDecimal.ZERO, diferencia));
        } else if (diferencia.signum() < 0) {
            partidas.add(Partida.de("320", "Resultado del ejercicio", diferencia.negate(), BigDecimal.ZERO));
        }
        LocalDate fecha = LocalDate.of(ejercicio, 12, 31);
        Comprobante c = comprobantes.crearSistema(usuario, fecha, "CIERRE", "CIERRE-" + ejercicio,
                "Cierre contable de las cuentas nominales del ejercicio " + ejercicio, "CUP", partidas);
        c = comprobantes.postearSistema(usuario, c.id());
        auditoria.registrar(usuario, "CIERRE.NOMINALES", "comprobante", c.id(),
                "Cierre de cuentas nominales del ejercicio " + ejercicio + " por " + Dinero.formato(debe.max(haber)));
        return c;
    }

    public void cerrarAnual(Usuario usuario, int ejercicio, boolean confirmarSalva) {
        Periodo diciembre = periodos.obtener(ejercicio, 12);
        if (diciembre.abierto()) {
            throw new ReglaNegocioException("No se puede cerrar el ejercicio " + ejercicio
                    + ": primero debe cerrar el mes de diciembre");
        }
        if (saldoNominal(ejercicio).signum() != 0) {
            throw new ReglaNegocioException("No se puede cerrar el ejercicio " + ejercicio
                    + ": ejecute el cierre contable de las cuentas nominales");
        }
        int modelos = db.entero("SELECT COUNT(DISTINCT modelo) FROM estado_emitido WHERE ejercicio = ? "
                + "AND modelo IN ('BALANCE GENERAL','ESTADO DE RESULTADOS')", ejercicio);
        if (modelos < 2) {
            throw new ReglaNegocioException("No se puede cerrar el ejercicio " + ejercicio
                    + ": emita el Balance General y el Estado de Resultados");
        }
        if (!confirmarSalva) {
            throw new ConfirmacionRequeridaException("Antes del cierre anual se realizara una salva de "
                    + "informacion. Confirme para continuar.");
        }
        respaldos.salvar(usuario, "CIERRE-ANUAL");
        for (Periodo p : periodos.listar(ejercicio)) {
            if (p.abierto()) {
                periodos.cerrar(p);
            }
        }
        periodos.abrir(new Periodo(ejercicio + 1, 1, Periodo.ABIERTO));
        auditoria.registrar(usuario, "CIERRE.ANUAL", "periodo", ejercicio,
                "Cierre anual del ejercicio " + ejercicio + " con salva previa");
    }

    private BigDecimal saldoNominal(int ejercicio) {
        return db.decimal("SELECT COALESCE(SUM(p.debe_cup - p.haber_cup),0) FROM partida p "
                + "JOIN comprobante c ON c.id = p.comprobante_id "
                + "JOIN cuenta cu ON cu.codigo = p.cuenta "
                + "WHERE c.estado = 'POSTEADO' AND c.ejercicio = ? AND cu.es_nominal = TRUE", ejercicio);
    }
}
