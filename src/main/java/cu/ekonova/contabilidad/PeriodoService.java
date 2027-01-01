package cu.ekonova.contabilidad;

import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import cu.ekonova.db.Db;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Periodos contables y cierres por modulo.
 */
public final class PeriodoService {

    private final Db db;
    private final Auditoria auditoria;

    public PeriodoService(Db db, Auditoria auditoria) {
        this.db = db;
        this.auditoria = auditoria;
    }

    public Periodo vigente() {
        return db.uno("SELECT ejercicio, mes, estado FROM periodo WHERE estado = 'ABIERTO' "
                + "ORDER BY ejercicio DESC, mes DESC LIMIT 1",
                rs -> new Periodo(rs.getInt(1), rs.getInt(2), rs.getString(3)))
                .or(() -> ultimo())
                .orElseThrow(() -> new ReglaNegocioException(
                        "No existe ningun periodo contable. Ejecute el cierre anual o abra un periodo."));
    }

    /**
     * Ultimo periodo registrado; se usa cuando el ejercicio esta pendiente de
     * cierre anual.
     * @return 
     */
    public java.util.Optional<Periodo> ultimo() {
        return db.uno("SELECT ejercicio, mes, estado FROM periodo "
                + "ORDER BY ejercicio DESC, mes DESC LIMIT 1",
                rs -> new Periodo(rs.getInt(1), rs.getInt(2), rs.getString(3)));
    }

    public Optional<Periodo> porFecha(LocalDate fecha) {
        return db.uno("SELECT ejercicio, mes, estado FROM periodo WHERE ejercicio = ? AND mes = ?",
                rs -> new Periodo(rs.getInt(1), rs.getInt(2), rs.getString(3)),
                fecha.getYear(), fecha.getMonthValue());
    }

    public Periodo obtener(int ejercicio, int mes) {
        return db.uno("SELECT ejercicio, mes, estado FROM periodo WHERE ejercicio = ? AND mes = ?",
                rs -> new Periodo(rs.getInt(1), rs.getInt(2), rs.getString(3)), ejercicio, mes)
                .orElseThrow(() -> new ReglaNegocioException(
                        "El periodo " + String.format("%02d/%d", mes, ejercicio) + " no existe"));
    }

    public boolean abierto(int ejercicio, int mes) {
        return porFecha(LocalDate.of(ejercicio, mes, 1)).map(Periodo::abierto).orElse(false);
    }

    public void exigirAbierto(LocalDate fecha, String proceso) {
        Periodo p = porFecha(fecha).orElseThrow(() -> new ReglaNegocioException(
                "La fecha " + fecha + " no pertenece a ningun periodo contable"));
        if (!p.abierto()) {
            throw new ReglaNegocioException("El periodo " + p.descripcion()
                    + " esta cerrado; no se puede " + proceso);
        }
    }

    public void cerrar(Periodo periodo) {
        db.ejecutar("UPDATE periodo SET estado = 'CERRADO', fecha_cierre = ? WHERE ejercicio = ? AND mes = ?",
                LocalDateTime.now(), periodo.ejercicio(), periodo.mes());
    }

    public void abrir(Periodo periodo) {
        db.ejecutar("MERGE INTO periodo (ejercicio, mes, estado, fecha_cierre) KEY (ejercicio, mes) "
                + "VALUES (?,?, 'ABIERTO', NULL)", periodo.ejercicio(), periodo.mes());
    }

    public List<Periodo> listar(int ejercicio) {
        return db.lista("SELECT ejercicio, mes, estado FROM periodo WHERE ejercicio = ? ORDER BY mes",
                rs -> new Periodo(rs.getInt(1), rs.getInt(2), rs.getString(3)), ejercicio);
    }

    public List<Integer> ejercicios() {
        return db.lista("SELECT DISTINCT ejercicio FROM periodo ORDER BY ejercicio DESC", rs -> rs.getInt(1));
    }

    public List<String> modulosInstalados() {
        return db.lista("SELECT codigo FROM modulo_instalado WHERE estado = 'INSTALADO' ORDER BY codigo",
                rs -> rs.getString(1));
    }

    public void instalarModulo(Usuario usuario, String modulo) {
        if (!modulo.matches("[A-Z_]+")) {
            throw new ReglaNegocioException("Codigo de modulo invalido");
        }
        db.ejecutar("MERGE INTO modulo_instalado (codigo, fecha, estado) KEY (codigo) VALUES (?,?,?)",
                modulo, LocalDateTime.now(), "INSTALADO");
        auditoria.registrar(usuario, "MODULO.INSTALAR", "modulo", modulo, "Modulo instalado: " + modulo);
    }

    public void cerrarModulo(Usuario usuario, String modulo, int ejercicio, int mes) {
        Periodo periodo = obtener(ejercicio, mes);
        if (!periodo.abierto()) {
            throw new ReglaNegocioException("El periodo " + periodo.descripcion() + " ya esta cerrado");
        }
        db.ejecutar("MERGE INTO cierre_modulo (ejercicio, mes, modulo, fecha, usuario) KEY (ejercicio, mes, modulo) "
                + "VALUES (?,?,?,?,?)",
                ejercicio, mes, modulo, LocalDateTime.now(), usuario.login());
        auditoria.registrar(usuario, "MODULO.CERRAR", "modulo", modulo,
                "Cierre del modulo " + modulo + " en " + periodo.descripcion());
    }

    public boolean moduloCerrado(String modulo, int ejercicio, int mes) {
        return db.existe("SELECT COUNT(*) FROM cierre_modulo WHERE modulo = ? AND ejercicio = ? AND mes = ?",
                modulo, ejercicio, mes);
    }

    public List<String> modulosPendientesCierre(int ejercicio, int mes) {
        return db.lista("SELECT m.codigo FROM modulo_instalado m WHERE m.estado = 'INSTALADO' "
                + "AND m.codigo <> 'CONTABILIDAD' AND NOT EXISTS (SELECT 1 FROM cierre_modulo c "
                + "WHERE c.modulo = m.codigo AND c.ejercicio = ? AND c.mes = ?) ORDER BY m.codigo",
                rs -> rs.getString(1), ejercicio, mes);
    }
}
