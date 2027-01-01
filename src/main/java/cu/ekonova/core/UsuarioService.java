package cu.ekonova.core;

import cu.ekonova.db.entity.UsuarioEntity;
import io.ebean.Database;

import java.util.List;

/**
 * Autenticacion y administracion de usuarios usando Ebean ORM.
 */
public final class UsuarioService {

    private final Database db;

    public UsuarioService(Database db) {
        this.db = db;
    }

    public Usuario autenticar(String login, String clave) {
        if (login == null || clave == null) {
            throw new ReglaNegocioException("Debe indicar usuario y clave");
        }
        UsuarioEntity fila = buscar(login);
        if (fila == null || !fila.isActivo() || !Seguridad.verificar(clave, fila.getClaveHash())) {
            throw new ReglaNegocioException("Usuario o clave incorrectos");
        }
        return aUsuario(fila);
    }

    public List<Usuario> listar() {
        return db.find(UsuarioEntity.class)
                .orderBy("login")
                .findList()
                .stream()
                .map(UsuarioService::aUsuario)
                .toList();
    }

    public void crear(Usuario actor, String login, String nombre, String rol, String clave) {
        if (!actor.esAdmin()) {
            throw new ReglaNegocioException("Solo un administrador puede crear usuarios");
        }
        if (login == null || !login.matches("[a-zA-Z0-9._-]{3,40}")) {
            throw new ReglaNegocioException("El usuario debe tener entre 3 y 40 caracteres validos");
        }
        if (clave == null || clave.length() < 6) {
            throw new ReglaNegocioException("La clave debe tener al menos 6 caracteres");
        }
        if (!List.of("ADMIN", "CONTADOR", "CONSULTA").contains(rol)) {
            throw new ReglaNegocioException("Rol no valido: use ADMIN, CONTADOR o CONSULTA");
        }
        if (buscar(login) != null) {
            throw new ReglaNegocioException("Ya existe el usuario " + login);
        }
        db.save(new UsuarioEntity(login, nombre, rol, Seguridad.hash(clave), true));
    }

    public void cambiarClave(Usuario actor, String login, String claveNueva) {
        if (!actor.esAdmin() && !actor.login().equals(login)) {
            throw new ReglaNegocioException("No puede cambiar la clave de otro usuario");
        }
        if (claveNueva == null || claveNueva.length() < 6) {
            throw new ReglaNegocioException("La clave debe tener al menos 6 caracteres");
        }
        UsuarioEntity fila = buscar(login);
        if (fila == null) {
            throw new ReglaNegocioException("No existe el usuario " + login);
        }
        fila.setClaveHash(Seguridad.hash(claveNueva));
        db.update(fila);
    }

    private UsuarioEntity buscar(String login) {
        return db.find(UsuarioEntity.class)
                .where()
                .eq("login", login.trim())
                .findOne();
    }

    private static Usuario aUsuario(UsuarioEntity fila) {
        return new Usuario(fila.getLogin(), fila.getNombre(), fila.getRol());
    }
}
