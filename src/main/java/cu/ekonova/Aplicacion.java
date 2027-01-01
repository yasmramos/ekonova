package cu.ekonova;

import cu.ekonova.activos.ActivosService;
import cu.ekonova.auditoria.Auditoria;
import cu.ekonova.auditoria.RespaldoService;
import cu.ekonova.caja.CajaService;
import cu.ekonova.cobros.CobrosService;
import cu.ekonova.config.Config;
import cu.ekonova.contabilidad.AperturaService;
import cu.ekonova.contabilidad.CierreService;
import cu.ekonova.contabilidad.ComprobanteService;
import cu.ekonova.contabilidad.CuentaService;
import cu.ekonova.contabilidad.EstadosService;
import cu.ekonova.contabilidad.MayorService;
import cu.ekonova.contabilidad.PeriodoService;
import cu.ekonova.core.Parametros;
import cu.ekonova.core.Usuario;
import cu.ekonova.core.UsuarioService;
import cu.ekonova.db.Db;
import cu.ekonova.db.EbeanOrm;
import cu.ekonova.db.Esquema;
import cu.ekonova.facturacion.FacturacionService;
import cu.ekonova.inventario.InventarioService;
import cu.ekonova.nomina.NominaService;
import cu.ekonova.reportes.ReporteService;

/**
 * Contenedor de servicios de la aplicacion (un contexto por empresa).
 */
public final class Aplicacion implements AutoCloseable {

    public final Config config;
    public final Db db;
    public final EbeanOrm orm;
    public final Auditoria auditoria;
    public final Parametros parametros;
    public final UsuarioService usuarios;
    public final CuentaService cuentas;
    public final PeriodoService periodos;
    public final ComprobanteService comprobantes;
    public final MayorService mayor;
    public final ReporteService reportes;
    public final AperturaService apertura;
    public final RespaldoService respaldos;
    public final CierreService cierres;
    public final EstadosService estados;
    public final CajaService caja;
    public final InventarioService inventario;
    public final CobrosService cobros;
    public final FacturacionService facturacion;
    public final ActivosService activos;
    public final NominaService nomina;

    public Aplicacion(Config config) {
        this.config = config;
        this.db = new Db(config.urlJdbc());
        Esquema.inicializar(db, config);
        this.orm = new EbeanOrm(db);
        this.auditoria = new Auditoria(db);
        this.parametros = new Parametros(db);
        this.usuarios = new UsuarioService(orm.db());
        this.cuentas = new CuentaService(db, auditoria);
        this.periodos = new PeriodoService(db, auditoria);
        this.comprobantes = new ComprobanteService(db, auditoria, periodos, cuentas);
        this.mayor = new MayorService(db, cuentas);
        this.reportes = new ReporteService(db, mayor, cuentas, comprobantes);
        this.apertura = new AperturaService(db, auditoria, periodos, comprobantes);
        this.respaldos = new RespaldoService(db, config, auditoria);
        this.cierres = new CierreService(db, auditoria, periodos, comprobantes, respaldos);
        this.estados = new EstadosService(db, config, auditoria, reportes);
        this.caja = new CajaService(db, auditoria, comprobantes, periodos, cuentas, reportes);
        this.inventario = new InventarioService(db, auditoria, comprobantes, periodos, cuentas, reportes);
        this.cobros = new CobrosService(db, auditoria, comprobantes, periodos, cuentas, caja, parametros, reportes);
        this.facturacion = new FacturacionService(db, auditoria, comprobantes, periodos, cobros, inventario,
                reportes);
        this.activos = new ActivosService(db, auditoria, comprobantes, periodos, cuentas, mayor, reportes);
        this.nomina = new NominaService(db, auditoria, comprobantes, periodos, parametros, reportes);
    }

    public Usuario autenticar(String login, String clave) {
        return usuarios.autenticar(login, clave);
    }

    public String entidad() {
        return db.uno("SELECT nombre FROM empresa WHERE id = 1", rs -> rs.getString(1)).orElse("Entidad");
    }

    public Usuario sistema() {
        return new Usuario("sistema", "Procesos del sistema", "ADMIN");
    }

    @Override
    public void close() {
        orm.close();
        db.close();
    }
}
