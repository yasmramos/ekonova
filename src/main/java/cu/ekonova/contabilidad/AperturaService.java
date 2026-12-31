package cu.ekonova.contabilidad;

import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import cu.ekonova.db.Db;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Apertura de saldos en el Mayor a partir de un Balance de Comprobacion. */
public final class AperturaService {

    private final Db db;
    private final Auditoria auditoria;
    private final PeriodoService periodos;
    private final ComprobanteService comprobantes;

    public AperturaService(Db db, Auditoria auditoria, PeriodoService periodos,
                           ComprobanteService comprobantes) {
        this.db = db;
        this.auditoria = auditoria;
        this.periodos = periodos;
        this.comprobantes = comprobantes;
    }

    public Comprobante abrir(Usuario usuario, int ejercicio, List<Partida> saldos) {
        if (saldos == null || saldos.isEmpty()) {
            throw new ReglaNegocioException("Debe registrar al menos una cuenta en la apertura");
        }
        LocalDate fecha = LocalDate.of(ejercicio, 1, 1);
        periodos.exigirAbierto(fecha, "registrar la apertura de saldos");
        if (db.existe("SELECT COUNT(*) FROM apertura WHERE ejercicio = ?", ejercicio)) {
            throw new ReglaNegocioException("La apertura del ejercicio " + ejercicio + " ya fue registrada");
        }
        if (db.existe("SELECT COUNT(*) FROM comprobante WHERE estado = 'POSTEADO' AND fecha <= ?", fecha)) {
            throw new ReglaNegocioException("Ya existen movimientos posteados hasta " + fecha
                    + "; la apertura solo procede al inicio de la explotacion del sistema");
        }
        BigDecimal debe = saldos.stream().map(Partida::debeCup).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal haber = saldos.stream().map(Partida::haberCup).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (debe.compareTo(haber) != 0) {
            throw new ReglaNegocioException("El Balance de Comprobacion de la apertura no esta cuadrado. "
                    + "Debitos: " + debe + " Creditos: " + haber);
        }
        Comprobante c = comprobantes.crearSistema(usuario, fecha, "APERTURA", "APERTURA-" + ejercicio,
                "Apertura de saldos del ejercicio " + ejercicio, "CUP", saldos);
        c = comprobantes.postearSistema(usuario, c.id());
        db.ejecutar("INSERT INTO apertura (ejercicio, comprobante_id, estado) VALUES (?,?,?)",
                ejercicio, c.id(), "ABIERTA");
        auditoria.registrar(usuario, "APERTURA.ABRIR", "apertura", ejercicio,
                "Apertura registrada con " + saldos.size() + " cuentas por " + debe + " CUP");
        return c;
    }

    public void cerrar(Usuario usuario, int ejercicio) {
        long comprobanteId = db.uno("SELECT comprobante_id FROM apertura WHERE ejercicio = ?",
                        rs -> rs.getLong(1), ejercicio)
                .orElseThrow(() -> new ReglaNegocioException("No existe apertura registrada para " + ejercicio));
        String estado = db.uno("SELECT estado FROM apertura WHERE ejercicio = ?", rs -> rs.getString(1), ejercicio)
                .orElse("ABIERTA");
        if ("CERRADA".equals(estado)) {
            throw new ReglaNegocioException("La apertura del ejercicio " + ejercicio + " ya esta cerrada");
        }
        Comprobante c = comprobantes.obtener(comprobanteId);
        if (!c.cuadrado()) {
            throw new ReglaNegocioException("No se puede cerrar la apertura: el balance que genera no esta cuadrado");
        }
        db.ejecutar("UPDATE apertura SET estado = 'CERRADA', fecha_cierre = ?, usuario = ? WHERE ejercicio = ?",
                java.time.LocalDateTime.now(), usuario.login(), ejercicio);
        auditoria.registrar(usuario, "APERTURA.CERRAR", "apertura", ejercicio,
                "Apertura cerrada; comprobante " + c.numeroTexto());
    }

    public boolean existe(int ejercicio) {
        return db.existe("SELECT COUNT(*) FROM apertura WHERE ejercicio = ?", ejercicio);
    }

    public String estado(int ejercicio) {
        return db.uno("SELECT estado FROM apertura WHERE ejercicio = ?", rs -> rs.getString(1), ejercicio)
                .orElse(null);
    }
}
