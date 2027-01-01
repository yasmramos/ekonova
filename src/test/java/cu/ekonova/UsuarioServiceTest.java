package cu.ekonova;

import cu.ekonova.config.Config;
import cu.ekonova.core.ReglaNegocioException;
import cu.ekonova.core.Usuario;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UsuarioServiceTest {

    @TempDir
    Path temp;

    private Aplicacion app;

    @BeforeEach
    void abrir() {
        app = new Aplicacion(new Config(temp, "Empresa de prueba", 0, false));
    }

    @AfterEach
    void cerrar() {
        app.close();
    }

    @Test
    void creaYAutenticaUsuarioConEbean() {
        Usuario admin = app.autenticar("admin", "admin123");
        app.usuarios.crear(admin, "contador1", "Contador Uno", "CONTADOR", "clave123");

        Usuario creado = app.autenticar("contador1", "clave123");
        assertEquals("Contador Uno", creado.nombre());
        assertEquals("CONTADOR", creado.rol());
        assertTrue(app.usuarios.listar().stream().anyMatch(u -> u.login().equals("contador1")));
    }

    @Test
    void cambiaClaveYRechazaCredencialesAnteriores() {
        Usuario admin = app.autenticar("admin", "admin123");
        app.usuarios.cambiarClave(admin, "admin", "nueva123");

        assertThrows(ReglaNegocioException.class, () -> app.autenticar("admin", "admin123"));
        assertEquals("admin", app.autenticar("admin", "nueva123").login());
    }
}
