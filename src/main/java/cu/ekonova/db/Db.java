package cu.ekonova.db;

import org.h2.jdbcx.JdbcConnectionPool;
import org.h2.tools.RunScript;

import java.io.InputStreamReader;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import javax.sql.DataSource;

/**
 * Acceso a datos sobre H2 con transacciones por hilo.
 */
public final class Db implements AutoCloseable {

    @FunctionalInterface
    public interface Fila<T> {

        T mapear(ResultSet rs) throws SQLException;
    }

    private final JdbcConnectionPool pool;
    private final ThreadLocal<Connection> transaccion = new ThreadLocal<>();

    public Db(String url) {
        this.pool = JdbcConnectionPool.create(url, "sa", "");
        this.pool.setMaxConnections(25);
    }

    public DataSource dataSource() {
        return pool;
    }

    public <T> T transaccion(Supplier<T> trabajo) {
        Connection enCurso = transaccion.get();
        if (enCurso != null) {
            return trabajo.get();
        }
        try (Connection c = pool.getConnection()) {
            c.setAutoCommit(false);
            transaccion.set(c);
            try {
                T resultado = trabajo.get();
                c.commit();
                return resultado;
            } catch (RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                transaccion.remove();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Error de base de datos: " + e.getMessage(), e);
        }
    }

    public void ejecutar(String sql, Object... parametros) {
        con(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                enlazar(ps, parametros);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public long insertar(String sql, Object... parametros) {
        return con(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                enlazar(ps, parametros);
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (rs.next()) {
                        return rs.getLong(1);
                    }
                    throw new SQLException("La insercion no devolvio clave");
                }
            }
        });
    }

    public <T> List<T> lista(String sql, Fila<T> mapeador, Object... parametros) {
        return con(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                enlazar(ps, parametros);
                try (ResultSet rs = ps.executeQuery()) {
                    List<T> filas = new ArrayList<>();
                    while (rs.next()) {
                        filas.add(mapeador.mapear(rs));
                    }
                    return filas;
                }
            }
        });
    }

    public <T> Optional<T> uno(String sql, Fila<T> mapeador, Object... parametros) {
        List<T> filas = lista(sql, mapeador, parametros);
        return filas.isEmpty() ? Optional.empty() : Optional.of(filas.get(0));
    }

    public BigDecimal decimal(String sql, Object... parametros) {
        return uno(sql, rs -> rs.getBigDecimal(1), parametros).orElse(BigDecimal.ZERO);
    }

    public int entero(String sql, Object... parametros) {
        return uno(sql, rs -> rs.getInt(1), parametros).orElse(0);
    }

    public long largo(String sql, Object... parametros) {
        return uno(sql, rs -> rs.getLong(1), parametros).orElse(0L);
    }

    public boolean existe(String sql, Object... parametros) {
        return entero(sql, parametros) > 0;
    }

    /**
     * Ejecuta un script SQL del classpath (schema.sql, seed.sql).
     * @param recurso
     */
    public void script(String recurso) {
        con(c -> {
            try (Reader r = new InputStreamReader(
                    Db.class.getClassLoader().getResourceAsStream(recurso), StandardCharsets.UTF_8)) {
                RunScript.execute(c, r);
            } catch (java.io.IOException e) {
                throw new IllegalStateException("No se pudo leer el script " + recurso, e);
            }
            return null;
        });
    }

    public void scriptArchivo(String ruta) {
        con(c -> {
            try (Reader r = java.nio.file.Files.newBufferedReader(java.nio.file.Path.of(ruta),
                    StandardCharsets.UTF_8)) {
                RunScript.execute(c, r);
            } catch (java.io.IOException | SQLException e) {
                throw new IllegalStateException("No se pudo ejecutar el script " + ruta + ": " + e.getMessage(), e);
            }
            return null;
        });
    }

    public void ejecutarSentencia(String sql) {
        con(c -> {
            try (Statement st = c.createStatement()) {
                st.execute(sql);
            }
            return null;
        });
    }

    private <T> T con(FilaConexion<T> trabajo) {
        Connection enCurso = transaccion.get();
        if (enCurso != null) {
            try {
                return trabajo.ejecutar(enCurso);
            } catch (SQLException e) {
                throw new IllegalStateException("Error de base de datos: " + e.getMessage(), e);
            }
        }
        try (Connection c = pool.getConnection()) {
            return trabajo.ejecutar(c);
        } catch (SQLException e) {
            throw new IllegalStateException("Error de base de datos: " + e.getMessage(), e);
        }
    }

    @FunctionalInterface
    private interface FilaConexion<T> {

        T ejecutar(Connection c) throws SQLException;
    }

    private static void enlazar(PreparedStatement ps, Object... parametros) throws SQLException {
        for (int i = 0; i < parametros.length; i++) {
            Object valor = parametros[i];
            if (valor == null) {
                ps.setObject(i + 1, null);
            } else if (valor instanceof LocalDate fecha) {
                ps.setObject(i + 1, fecha);
            } else if (valor instanceof LocalDateTime fechaHora) {
                ps.setTimestamp(i + 1, Timestamp.valueOf(fechaHora));
            } else if (valor instanceof BigDecimal numero) {
                ps.setBigDecimal(i + 1, numero);
            } else {
                ps.setObject(i + 1, valor);
            }
        }
    }

    @Override
    public void close() {
        pool.dispose();
    }
}
