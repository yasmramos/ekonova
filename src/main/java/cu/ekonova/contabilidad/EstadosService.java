package cu.ekonova.contabilidad;

import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.config.Config;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import cu.ekonova.db.Db;
import cu.ekonova.reportes.Reporte;
import cu.ekonova.reportes.ReporteService;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Emision de los estados financieros y registro de los modelos emitidos.
 */
public final class EstadosService {

    private final Db db;
    private final Config config;
    private final Auditoria auditoria;
    private final ReporteService reportes;

    public EstadosService(Db db, Config config, Auditoria auditoria, ReporteService reportes) {
        this.db = db;
        this.config = config;
        this.auditoria = auditoria;
        this.reportes = reportes;
    }

    public String emitir(Usuario usuario, int ejercicio, int mes, String modelo) {
        Reporte reporte = switch (modelo.toUpperCase()) {
            case "BALANCE GENERAL" ->
                reportes.balanceGeneral(ejercicio, mes);
            case "ESTADO DE RESULTADOS" ->
                reportes.estadoResultados(ejercicio, mes);
            default ->
                throw new ReglaNegocioException("Modelo no valido: " + modelo
                        + ". Use BALANCE GENERAL o ESTADO DE RESULTADOS");
        };
        Path archivo = reporte.guardar(config.rutaReportes());
        db.ejecutar("INSERT INTO estado_emitido (ejercicio, modelo, fecha, ruta) VALUES (?,?,?,?)",
                ejercicio, modelo.toUpperCase(), LocalDateTime.now(), archivo.toString());
        auditoria.registrar(usuario, "ESTADO.EMITIR", "estado_financiero", modelo,
                "Estado " + modelo + " del ejercicio " + ejercicio + " guardado en " + archivo);
        return reporte.texto();
    }

    public List<String> emitidos(int ejercicio) {
        return db.lista("SELECT DISTINCT modelo FROM estado_emitido WHERE ejercicio = ? ORDER BY modelo",
                rs -> rs.getString(1), ejercicio);
    }
}
