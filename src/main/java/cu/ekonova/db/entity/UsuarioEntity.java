package cu.ekonova.db.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Mapeo ORM de la tabla usuario. La entidad se limita a persistencia; el
 * dominio expone el record {@link cu.ekonova.core.Usuario}.
 */
@Entity
@Table(name = "usuario")
public class UsuarioEntity {

    @Id
    @Column(name = "login", length = 40)
    private String login;

    @Column(name = "nombre", nullable = false, length = 120)
    private String nombre;

    @Column(name = "rol", nullable = false, length = 20)
    private String rol;

    @Column(name = "clave_hash", nullable = false, length = 128)
    private String claveHash;

    @Column(name = "activo", nullable = false)
    private boolean activo;

    public UsuarioEntity() {
    }

    public UsuarioEntity(String login, String nombre, String rol, String claveHash, boolean activo) {
        this.login = login;
        this.nombre = nombre;
        this.rol = rol;
        this.claveHash = claveHash;
        this.activo = activo;
    }

    public String getLogin() {
        return login;
    }

    public void setLogin(String login) {
        this.login = login;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getRol() {
        return rol;
    }

    public void setRol(String rol) {
        this.rol = rol;
    }

    public String getClaveHash() {
        return claveHash;
    }

    public void setClaveHash(String claveHash) {
        this.claveHash = claveHash;
    }

    public boolean isActivo() {
        return activo;
    }

    public void setActivo(boolean activo) {
        this.activo = activo;
    }
}
