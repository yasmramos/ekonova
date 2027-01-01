package cu.ekonova.contabilidad;

import com.fasterxml.jackson.annotation.JsonProperty;

import cu.ekonova.core.Dinero;
import cu.ekonova.db.Db;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Mayor, balance de comprobacion y fichero historico de operaciones posteadas. */
public final class MayorService {

    public record MesMayor(int mes, BigDecimal debe, BigDecimal haber, BigDecimal saldo) {
    }

    public record MayorCuenta(String cuenta, String nombre, BigDecimal saldoInicial,
                              List<MesMayor> meses, BigDecimal saldoHastaFecha) {
    }

    public record FilaBalance(String cuenta, String nombre, BigDecimal saldoInicial,
                              BigDecimal debe, BigDecimal haber, BigDecimal saldoFinal) {
    }

    public record BalanceComprobacion(int ejercicio, int mesDesde, int mesHasta, List<FilaBalance> filas,
                                      BigDecimal totalSaldoInicial, BigDecimal totalDebe, BigDecimal totalHaber,
                                      BigDecimal totalSaldoFinal) {
        @JsonProperty("cuadrado")
        public boolean cuadrado() {
            return Dinero.iguales(totalDebe, totalHaber)
                    && Dinero.iguales(totalSaldoInicial.add(totalDebe).subtract(totalHaber), totalSaldoFinal);
        }
    }

    public record MovimientoHistorico(Integer numero, LocalDate fecha, String origen, String documento,
                                      String detalle, BigDecimal debe, BigDecimal haber, BigDecimal saldo) {
    }

    public record FicheroCuenta(String cuenta, String nombre, BigDecimal saldoInicial,
                                List<MovimientoHistorico> movimientos, BigDecimal totalDebe,
                                BigDecimal totalHaber, BigDecimal saldoFinal) {
    }

    private final Db db;
    private final CuentaService cuentas;

    public MayorService(Db db, CuentaService cuentas) {
        this.db = db;
        this.cuentas = cuentas;
    }

    public BigDecimal saldoInicial(String cuenta, int ejercicio) {
        LocalDate inicio = LocalDate.of(ejercicio, 1, 1);
        BigDecimal anterior = db.decimal("SELECT COALESCE(SUM(p.debe_cup - p.haber_cup), 0) FROM partida p "
                + "JOIN comprobante c ON c.id = p.comprobante_id "
                + "WHERE p.cuenta = ? AND c.estado = 'POSTEADO' AND c.tipo <> 'APERTURA' AND c.fecha < ?",
                cuenta, inicio);
        BigDecimal apertura = db.decimal("SELECT COALESCE(SUM(p.debe_cup - p.haber_cup), 0) FROM partida p "
                + "JOIN comprobante c ON c.id = p.comprobante_id "
                + "WHERE p.cuenta = ? AND c.estado = 'POSTEADO' AND c.tipo = 'APERTURA' AND c.ejercicio = ?",
                cuenta, ejercicio);
        return Dinero.de(anterior.add(apertura));
    }

    public MayorCuenta mayor(String cuenta, int ejercicio, int hastaMes) {
        Cuenta datos = cuentas.obtener(cuenta);
        BigDecimal saldoInicial = saldoInicial(cuenta, ejercicio);
        Map<Integer, BigDecimal[]> porMes = new LinkedHashMap<>();
        for (int mes = 1; mes <= hastaMes; mes++) {
            porMes.put(mes, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
        }
        db.lista("SELECT c.mes, SUM(p.debe_cup) AS debe, SUM(p.haber_cup) AS haber FROM partida p "
                        + "JOIN comprobante c ON c.id = p.comprobante_id "
                        + "WHERE p.cuenta = ? AND c.estado = 'POSTEADO' AND c.tipo <> 'APERTURA' "
                        + "AND c.ejercicio = ? AND c.mes <= ? GROUP BY c.mes ORDER BY c.mes",
                rs -> new Object[]{rs.getInt(1), rs.getBigDecimal(2), rs.getBigDecimal(3)},
                cuenta, ejercicio, hastaMes).forEach(fila -> {
            int mes = (Integer) fila[0];
            porMes.put(mes, new BigDecimal[]{(BigDecimal) fila[1], (BigDecimal) fila[2]});
        });
        List<MesMayor> meses = new ArrayList<>();
        BigDecimal saldo = saldoInicial;
        for (Map.Entry<Integer, BigDecimal[]> e : porMes.entrySet()) {
            saldo = saldo.add(e.getValue()[0]).subtract(e.getValue()[1]);
            meses.add(new MesMayor(e.getKey(), Dinero.de(e.getValue()[0]), Dinero.de(e.getValue()[1]),
                    Dinero.de(saldo)));
        }
        return new MayorCuenta(cuenta, datos.nombre(), Dinero.de(saldoInicial), meses, Dinero.de(saldo));
    }

    public BalanceComprobacion balanceComprobacion(int ejercicio, int mesDesde, int mesHasta) {
        List<Cuenta> afectables = cuentas.afectables();
        List<FilaBalance> filas = new ArrayList<>();
        BigDecimal totalInicial = BigDecimal.ZERO;
        BigDecimal totalDebe = BigDecimal.ZERO;
        BigDecimal totalHaber = BigDecimal.ZERO;
        BigDecimal totalFinal = BigDecimal.ZERO;
        for (Cuenta cuenta : afectables) {
            BigDecimal inicial = saldoInicial(cuenta.codigo(), ejercicio);
            BigDecimal debe = db.decimal("SELECT COALESCE(SUM(p.debe_cup),0) FROM partida p "
                            + "JOIN comprobante c ON c.id = p.comprobante_id WHERE p.cuenta = ? "
                            + "AND c.estado = 'POSTEADO' AND c.tipo <> 'APERTURA' "
                            + "AND c.ejercicio = ? AND c.mes BETWEEN ? AND ?",
                    cuenta.codigo(), ejercicio, mesDesde, mesHasta);
            BigDecimal haber = db.decimal("SELECT COALESCE(SUM(p.haber_cup),0) FROM partida p "
                            + "JOIN comprobante c ON c.id = p.comprobante_id WHERE p.cuenta = ? "
                            + "AND c.estado = 'POSTEADO' AND c.tipo <> 'APERTURA' "
                            + "AND c.ejercicio = ? AND c.mes BETWEEN ? AND ?",
                    cuenta.codigo(), ejercicio, mesDesde, mesHasta);
            BigDecimal saldoFinal = inicial.add(debe).subtract(haber);
            if (inicial.signum() == 0 && debe.signum() == 0 && haber.signum() == 0) {
                continue;
            }
            filas.add(new FilaBalance(cuenta.codigo(), cuenta.nombre(), Dinero.de(inicial),
                    Dinero.de(debe), Dinero.de(haber), Dinero.de(saldoFinal)));
            totalInicial = totalInicial.add(inicial);
            totalDebe = totalDebe.add(debe);
            totalHaber = totalHaber.add(haber);
            totalFinal = totalFinal.add(saldoFinal);
        }
        return new BalanceComprobacion(ejercicio, mesDesde, mesHasta, filas, Dinero.de(totalInicial),
                Dinero.de(totalDebe), Dinero.de(totalHaber), Dinero.de(totalFinal));
    }

    public BalanceComprobacion balanceComprobacion(int ejercicio, int mesHasta) {
        return balanceComprobacion(ejercicio, 1, mesHasta);
    }

    public List<FicheroCuenta> ficheroHistorico(String cuentaDesde, String cuentaHasta,
                                                int ejercicio, int mesDesde, int mesHasta) {
        List<FicheroCuenta> resultado = new ArrayList<>();
        List<Cuenta> cuentas = db.lista("SELECT codigo, nombre, tipo, naturaleza, padre, nivel, es_nominal, activa "
                        + "FROM cuenta WHERE codigo BETWEEN ? AND ? ORDER BY codigo",
                rs -> new Cuenta(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getInt(6), rs.getBoolean(7), rs.getBoolean(8)),
                cuentaDesde, cuentaHasta);
        for (Cuenta cuenta : cuentas) {
            List<MovimientoHistorico> movimientos = new ArrayList<>();
            BigDecimal saldo = saldoInicial(cuenta.codigo(), ejercicio);
            BigDecimal totalDebe = BigDecimal.ZERO;
            BigDecimal totalHaber = BigDecimal.ZERO;
            List<Object[]> filas = db.lista("SELECT c.numero, c.fecha, c.origen, c.documento, "
                            + "COALESCE(NULLIF(p.descripcion,''), c.descripcion) AS descripcion, p.debe_cup, p.haber_cup "
                            + "FROM partida p JOIN comprobante c ON c.id = p.comprobante_id "
                            + "WHERE p.cuenta = ? AND c.estado = 'POSTEADO' AND c.tipo <> 'APERTURA' "
                            + "AND c.ejercicio = ? AND c.mes BETWEEN ? AND ? "
                            + "ORDER BY c.fecha, c.numero, p.linea",
                    rs -> new Object[]{rs.getInt("numero"), rs.getDate("fecha").toLocalDate(),
                            rs.getString("origen"), rs.getString("documento"), rs.getString("descripcion"),
                            rs.getBigDecimal("debe_cup"), rs.getBigDecimal("haber_cup")},
                    cuenta.codigo(), ejercicio, mesDesde, mesHasta);
            for (Object[] fila : filas) {
                BigDecimal debe = (BigDecimal) fila[5];
                BigDecimal haber = (BigDecimal) fila[6];
                saldo = saldo.add(debe).subtract(haber);
                totalDebe = totalDebe.add(debe);
                totalHaber = totalHaber.add(haber);
                movimientos.add(new MovimientoHistorico((Integer) fila[0], (LocalDate) fila[1],
                        (String) fila[2], (String) fila[3], (String) fila[4], Dinero.de(debe), Dinero.de(haber),
                        Dinero.de(saldo)));
            }
            if (movimientos.isEmpty()) {
                continue;
            }
            resultado.add(new FicheroCuenta(cuenta.codigo(), cuenta.nombre(),
                    saldoInicial(cuenta.codigo(), ejercicio), movimientos, Dinero.de(totalDebe),
                    Dinero.de(totalHaber), Dinero.de(saldo)));
        }
        return resultado;
    }

    /** Saldos por cuenta a una fecha, usado por los estados financieros y la consolidacion. */
    public Map<String, BigDecimal> saldos(int ejercicio, int mes) {
        Map<String, BigDecimal> saldos = new LinkedHashMap<>();
        List<Object[]> movimientos = db.lista("SELECT p.cuenta, COALESCE(SUM(p.debe_cup - p.haber_cup),0) "
                        + "FROM partida p JOIN comprobante c ON c.id = p.comprobante_id "
                        + "WHERE c.estado = 'POSTEADO' AND c.tipo <> 'APERTURA' "
                        + "AND (c.ejercicio < ? OR (c.ejercicio = ? AND c.mes <= ?)) "
                        + "GROUP BY p.cuenta ORDER BY p.cuenta",
                rs -> new Object[]{rs.getString(1), rs.getBigDecimal(2)}, ejercicio, ejercicio, mes);
        for (Object[] fila : movimientos) {
            saldos.put((String) fila[0], (BigDecimal) fila[1]);
        }
        List<Object[]> aperturas = db.lista("SELECT p.cuenta, COALESCE(SUM(p.debe_cup - p.haber_cup),0) "
                        + "FROM partida p JOIN comprobante c ON c.id = p.comprobante_id "
                        + "WHERE c.estado = 'POSTEADO' AND c.tipo = 'APERTURA' AND c.ejercicio = ? "
                        + "GROUP BY p.cuenta ORDER BY p.cuenta",
                rs -> new Object[]{rs.getString(1), rs.getBigDecimal(2)}, ejercicio);
        for (Object[] fila : aperturas) {
            saldos.merge((String) fila[0], (BigDecimal) fila[1], BigDecimal::add);
        }
        return saldos;
    }

    public BigDecimal saldoCuenta(String cuenta, int ejercicio, int mes) {
        BigDecimal inicial = saldoInicial(cuenta, ejercicio);
        BigDecimal movimiento = db.decimal("SELECT COALESCE(SUM(p.debe_cup - p.haber_cup),0) FROM partida p "
                        + "JOIN comprobante c ON c.id = p.comprobante_id WHERE p.cuenta = ? "
                        + "AND c.estado = 'POSTEADO' AND c.tipo <> 'APERTURA' AND c.ejercicio = ? AND c.mes <= ?",
                cuenta, ejercicio, mes);
        return Dinero.de(inicial.add(movimiento));
    }
}
