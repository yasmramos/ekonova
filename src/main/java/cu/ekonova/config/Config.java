package cu.ekonova.config;

import java.nio.file.Path;

/**
 * Configuracion de la instalacion: empresa, carpeta de datos y puerto HTTP.
 */
public record Config(Path datos, String empresa, int puerto, boolean demo) {

    public static Config desde(String[] args) {
        Path datos = Path.of(System.getProperty("user.home"), "ekonova");
        String empresa = "demo";
        int puerto = 12000;
        boolean demo = false;
        for (String a : args) {
            if (a.startsWith("--datos=")) {
                datos = Path.of(a.substring("--datos=".length()));
            } else if (a.startsWith("--empresa=")) {
                empresa = a.substring("--empresa=".length());
            } else if (a.startsWith("--puerto=")) {
                puerto = Integer.parseInt(a.substring("--puerto=".length()));
            } else if (a.equals("--demo")) {
                demo = true;
            }
        }
        String envDatos = System.getenv("EKONOVA_DATOS");
        if (envDatos != null && !envDatos.isBlank() && !contiene(args, "--datos=")) {
            datos = Path.of(envDatos);
        }
        String envPuerto = System.getenv("EKONOVA_PUERTO");
        if (envPuerto != null && !envPuerto.isBlank() && !contiene(args, "--puerto=")) {
            puerto = Integer.parseInt(envPuerto);
        }
        return new Config(datos.toAbsolutePath(), empresa, puerto, demo);
    }

    private static boolean contiene(String[] args, String prefijo) {
        for (String a : args) {
            if (a.startsWith(prefijo)) {
                return true;
            }
        }
        return false;
    }

    public Path archivoEmpresa() {
        return datos.resolve(empresa + ".mv.db");
    }

    public Path rutaSalvas() {
        return datos.resolve("salvas");
    }

    public Path rutaReportes() {
        return datos.resolve("reportes");
    }

    public String urlJdbc() {
        return "jdbc:h2:file:" + datos.resolve(empresa).toAbsolutePath()
                + ";DB_CLOSE_DELAY=-1;AUTO_SERVER=TRUE";
    }
}
