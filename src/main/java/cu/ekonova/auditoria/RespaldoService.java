package cu.ekonova.auditoria;

import cu.ekonova.config.Config;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import cu.ekonova.db.Db;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Salvas, restauraciones e intercambio de datos en CSV (requisitos 4 y 5 generales). */
public final class RespaldoService {

    public record RegistroSalva(long id, LocalDateTime fecha, String usuario, String tipo,
                                String ruta, String detalle) {
    }

    private static final DateTimeFormatter MARCA = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final Db db;
    private final Config config;
    private final Auditoria auditoria;

    public RespaldoService(Db db, Config config, Auditoria auditoria) {
        this.db = db;
        this.config = config;
        this.auditoria = auditoria;
    }

    public Path salvar(Usuario usuario, String tipo) {
        try {
            Files.createDirectories(config.rutaSalvas());
            Path destino = config.rutaSalvas().resolve(config.empresa() + "-"
                    + LocalDateTime.now().format(MARCA) + ".sql");
            db.ejecutarSentencia("SCRIPT TO '" + destino.toString().replace("\\", "/").replace("'", "''") + "'");
            registrar(usuario, tipo, destino.toString(), "Salva completa de la base de datos");
            auditoria.registrar(usuario, "SALVA.CREAR", "salva", destino.getFileName(),
                    "Salva generada en " + destino);
            return destino;
        } catch (IOException e) {
            throw new ReglaNegocioException("No se pudo crear la carpeta de salvas: " + e.getMessage(), e);
        }
    }

    public void restaurar(Usuario usuario, Path archivo) {
        if (!usuario.esAdmin()) {
            throw new ReglaNegocioException("Solo un administrador puede restaurar una salva");
        }
        if (!Files.isRegularFile(archivo)) {
            throw new ReglaNegocioException("No existe el archivo de salva: " + archivo);
        }
        db.ejecutarSentencia("DROP ALL OBJECTS");
        db.scriptArchivo(archivo.toString());
        registrar(usuario, "RESTAURACION", archivo.toString(), "Restauracion de la base de datos");
        try {
            Files.writeString(config.datos().resolve("restauraciones.log"),
                    LocalDateTime.now() + " usuario=" + usuario.login() + " archivo=" + archivo + System.lineSeparator(),
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new ReglaNegocioException("La base se restauro, pero no se pudo escribir el log de restauraciones", e);
        }
        auditoria.registrar(usuario, "SALVA.RESTAURAR", "salva", archivo.getFileName(),
                "Base de datos restaurada desde " + archivo);
    }

    public List<Path> exportarCsv(Path directorio) {
        try {
            Files.createDirectories(directorio);
            List<Path> generados = new ArrayList<>();
            for (String tabla : tablas()) {
                Path archivo = directorio.resolve(tabla.toLowerCase() + ".csv");
                List<String> columnas = columnas(tabla);
                try (BufferedWriter w = Files.newBufferedWriter(archivo, StandardCharsets.UTF_8)) {
                    w.write(String.join(",", columnas));
                    w.newLine();
                    List<String[]> filas = db.lista("SELECT * FROM " + tabla, rs -> {
                        String[] valores = new String[columnas.size()];
                        for (int i = 0; i < columnas.size(); i++) {
                            Object valor = rs.getObject(i + 1);
                            valores[i] = valor == null ? null : valor.toString();
                        }
                        return valores;
                    });
                    for (String[] fila : filas) {
                        StringBuilder linea = new StringBuilder();
                        for (int i = 0; i < fila.length; i++) {
                            if (i > 0) {
                                linea.append(',');
                            }
                            linea.append(csv(fila[i]));
                        }
                        w.write(linea.toString());
                        w.newLine();
                    }
                }
                generados.add(archivo);
            }
            return generados;
        } catch (IOException e) {
            throw new ReglaNegocioException("No se pudo exportar la base de datos: " + e.getMessage(), e);
        }
    }

    public void importarCsv(Usuario usuario, Path directorio) {
        if (!usuario.esAdmin()) {
            throw new ReglaNegocioException("Solo un administrador puede importar datos");
        }
        if (!Files.isDirectory(directorio)) {
            throw new ReglaNegocioException("No existe la carpeta de importacion: " + directorio);
        }
        db.ejecutarSentencia("DROP ALL OBJECTS");
        db.script("schema.sql");
        db.ejecutarSentencia("SET REFERENTIAL_INTEGRITY FALSE");
        try {
            for (String tabla : tablas()) {
                Path archivo = directorio.resolve(tabla.toLowerCase() + ".csv");
                if (!Files.isRegularFile(archivo)) {
                    continue;
                }
                importarTabla(tabla, archivo);
            }
        } finally {
            db.ejecutarSentencia("SET REFERENTIAL_INTEGRITY TRUE");
        }
        auditoria.registrar(usuario, "BASE.IMPORTAR", "base", directorio,
                "Importacion de datos desde " + directorio);
    }

    private void importarTabla(String tabla, Path archivo) {
        try (BufferedReader r = Files.newBufferedReader(archivo, StandardCharsets.UTF_8)) {
            String cabecera = r.readLine();
            if (cabecera == null || cabecera.isBlank()) {
                return;
            }
            List<String> columnas = List.of(cabecera.split(","));
            String sql = "INSERT INTO " + tabla + " (" + String.join(",", columnas) + ") VALUES ("
                    + String.join(",", java.util.Collections.nCopies(columnas.size(), "?")) + ")";
            String linea;
            int numero = 1;
            while ((linea = r.readLine()) != null) {
                numero++;
                if (linea.isBlank()) {
                    continue;
                }
                List<String> valores = parsear(linea);
                if (valores.size() != columnas.size()) {
                    throw new ReglaNegocioException("Error en " + archivo.getFileName() + " linea " + numero
                            + ": se esperaban " + columnas.size() + " valores y hay " + valores.size());
                }
                db.ejecutar(sql, valores.toArray());
            }
        } catch (IOException e) {
            throw new ReglaNegocioException("No se pudo leer " + archivo + ": " + e.getMessage(), e);
        }
    }

    public List<RegistroSalva> historial() {
        return db.lista("SELECT id, fecha, usuario, tipo, ruta, detalle FROM salva ORDER BY id DESC",
                rs -> new RegistroSalva(rs.getLong(1), rs.getTimestamp(2).toLocalDateTime(),
                        rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6)));
    }

    public List<Path> salvasDisponibles() {
        try {
            if (!Files.isDirectory(config.rutaSalvas())) {
                return List.of();
            }
            try (var stream = Files.list(config.rutaSalvas())) {
                return stream.filter(p -> p.toString().endsWith(".sql")).sorted().toList();
            }
        } catch (IOException e) {
            throw new ReglaNegocioException("No se pudo listar la carpeta de salvas", e);
        }
    }

    private List<String> tablas() {
        return db.lista("SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = 'PUBLIC' "
                + "ORDER BY TABLE_NAME", rs -> rs.getString(1));
    }

    private List<String> columnas(String tabla) {
        return db.lista("SELECT COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = 'PUBLIC' "
                + "AND TABLE_NAME = ? ORDER BY ORDINAL_POSITION", rs -> rs.getString(1), tabla);
    }

    private void registrar(Usuario usuario, String tipo, String ruta, String detalle) {
        db.ejecutar("INSERT INTO salva (fecha, usuario, tipo, ruta, detalle) VALUES (?,?,?,?,?)",
                LocalDateTime.now(), usuario == null ? "sistema" : usuario.login(), tipo, ruta, detalle);
    }

    private static String csv(String valor) {
        if (valor == null) {
            return "";
        }
        return "\"" + valor.replace("\"", "\"\"") + "\"";
    }

    private static List<String> parsear(String linea) {
        List<String> valores = new ArrayList<>();
        StringBuilder actual = new StringBuilder();
        boolean entreComillas = false;
        for (int i = 0; i < linea.length(); i++) {
            char c = linea.charAt(i);
            if (entreComillas) {
                if (c == '"') {
                    if (i + 1 < linea.length() && linea.charAt(i + 1) == '"') {
                        actual.append('"');
                        i++;
                    } else {
                        entreComillas = false;
                    }
                } else {
                    actual.append(c);
                }
            } else if (c == '"') {
                entreComillas = true;
            } else if (c == ',') {
                valores.add(actual.isEmpty() ? null : actual.toString());
                actual.setLength(0);
            } else {
                actual.append(c);
            }
        }
        valores.add(actual.isEmpty() ? null : actual.toString());
        return valores;
    }
}
