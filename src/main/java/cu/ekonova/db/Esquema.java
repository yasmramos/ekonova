package cu.ekonova.db;

import cu.ekonova.config.Config;
import cu.ekonova.core.Seguridad;

import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Crea el esquema, los datos iniciales y los periodos contables. */
public final class Esquema {

    private Esquema() {
    }

    public static void inicializar(Db db, Config cfg) {
        db.transaccion(() -> {
            db.script("schema.sql");
            if (db.entero("SELECT COUNT(*) FROM moneda") == 0) {
                db.script("seed.sql");
            }
            if (db.entero("SELECT COUNT(*) FROM empresa") == 0) {
                db.ejecutar("INSERT INTO empresa (id, codigo, nombre, direccion, telefono, organismo, representante) "
                                + "VALUES (1, ?, ?, ?, ?, ?, ?)",
                        cfg.empresa(), "Empresa " + cfg.empresa(), "La Habana, Cuba", "", "", "");
            }
            if (db.entero("SELECT COUNT(*) FROM usuario") == 0) {
                db.ejecutar("INSERT INTO usuario (login, nombre, rol, clave_hash, activo) VALUES (?,?,?,?,TRUE)",
                        "admin", "Administrador del sistema", "ADMIN", Seguridad.hash("admin123"));
            }
            if (db.entero("SELECT COUNT(*) FROM periodo") == 0) {
                crearPeriodosIniciales(db);
            }
            if (db.entero("SELECT COUNT(*) FROM modulo_instalado") == 0) {
                for (String modulo : List.of("CONTABILIDAD", "CAJA", "INVENTARIO", "COBROS", "FACTURACION",
                        "ACTIVOS", "NOMINAS")) {
                    db.ejecutar("INSERT INTO modulo_instalado (codigo, fecha, estado) VALUES (?,?,?)",
                            modulo, LocalDateTime.now(), "INSTALADO");
                }
            }
            cargarAyuda(db);
            try {
                Files.createDirectories(cfg.rutaSalvas());
                Files.createDirectories(cfg.rutaReportes());
            } catch (Exception e) {
                throw new IllegalStateException("No se pudieron crear las carpetas de datos", e);
            }
            return null;
        });
    }

    private static void crearPeriodosIniciales(Db db) {
        LocalDate hoy = LocalDate.now();
        int ejercicio = hoy.getYear();
        for (int mes = 1; mes < hoy.getMonthValue(); mes++) {
            db.ejecutar("INSERT INTO periodo (ejercicio, mes, estado, fecha_cierre) VALUES (?,?,?,?)",
                    ejercicio, mes, "CERRADO", LocalDateTime.now());
        }
        db.ejecutar("INSERT INTO periodo (ejercicio, mes, estado) VALUES (?,?,?)",
                ejercicio, hoy.getMonthValue(), "ABIERTO");
    }

    private static void cargarAyuda(Db db) {
        if (db.entero("SELECT COUNT(*) FROM ayuda") > 0) {
            return;
        }
        String[][] ayudas = {
                {"contabilidad.comprobante", "Comprobante de operaciones",
                        "Capture las partidas indicando cuenta, descripcion, debito y credito. El sistema exige que el "
                                + "comprobante cuadre antes de permitir su posteo. El numero de documento primario es "
                                + "obligatorio. Mientras el comprobante no este posteado puede corregirlo o borrarlo."},
                {"contabilidad.posteo", "Posteo al Mayor",
                        "El posteo traslada los comprobantes cuadrados al Mayor con numeracion consecutiva. Solo se "
                                + "permiten comprobantes cuya fecha pertenezca al periodo contable vigente. Antes de "
                                + "postear el sistema muestra el comprobante como registro visual."},
                {"contabilidad.cierre", "Cierre mensual y anual",
                        "El cierre mensual exige que no queden comprobantes sin postear y que todos los modulos "
                                + "instalados hayan cerrado el periodo. El cierre anual exige el cierre del ultimo mes, "
                                + "el cierre de las cuentas nominales y la emision de los estados financieros."},
                {"contabilidad.apertura", "Apertura de saldos",
                        "Registre los saldos iniciales provenientes de un Balance de Comprobacion. El cierre de la "
                                + "apertura solo procede cuando el balance que genera esta cuadrado."},
                {"caja.conciliacion", "Conciliacion bancaria",
                        "Seleccione la cuenta bancaria, registre el saldo del estado de cuenta e indique los "
                                + "movimientos conciliados. El sistema compara el saldo del banco con el saldo en libros."},
                {"inventario.movimiento", "Movimientos de inventario",
                        "Capture entradas, salidas y transferencias. El importe se calcula con el costo promedio. Solo "
                                + "se postean los movimientos sin diferencias entre la existencia del documento y la del "
                                + "submayor."},
                {"cobros.operacion", "Cobros y pagos",
                        "Registre facturas de clientes y proveedores, y aplique cobros o pagos totales o parciales. El "
                                + "analisis por edades usa la fecha de vencimiento (o la de la factura si coinciden)."},
                {"facturacion.emitir", "Emision de facturas",
                        "La factura se numera de forma consecutiva automatica y no puede modificarse despues de "
                                + "emitida: debe cancelarla y emitir una nueva."},
                {"activos.depreciacion", "Depreciacion de activos fijos",
                        "La depreciacion mensual es lineal: (valor inicial - valor residual) / vida util en meses. El "
                                + "cierre mensual del modulo exige ejecutar la depreciacion."},
                {"nomina.calculo", "Calculo de nominas",
                        "El calculo aplica el 9.09 por ciento de vacaciones, la contribucion a la seguridad social y "
                                + "el impuesto por utilizacion de la fuerza de trabajo, con los por cientos "
                                + "configurados en parametros."},
                {"reportes", "Reportes",
                        "Todos los reportes incluyen nombre de la entidad, titulo, periodo, fecha de impresion y "
                                + "numeracion de paginas. Pueden salir por pantalla, imprimirse o guardarse como archivo "
                                + "diferido, y reimprimirse por rango de paginas."}
        };
        for (String[] a : ayudas) {
            db.ejecutar("INSERT INTO ayuda (proceso, titulo, contenido) VALUES (?,?,?)", a[0], a[1], a[2]);
        }
    }
}
