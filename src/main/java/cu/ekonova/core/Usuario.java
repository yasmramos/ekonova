package cu.ekonova.core;

public record Usuario(String login, String nombre, String rol) {

    public boolean esAdmin() {
        return "ADMIN".equalsIgnoreCase(rol);
    }

    public boolean puedeEscribir() {
        return !"CONSULTA".equalsIgnoreCase(rol);
    }
}
