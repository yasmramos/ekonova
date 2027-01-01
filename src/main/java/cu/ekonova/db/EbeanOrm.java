package cu.ekonova.db;

import cu.ekonova.db.entity.UsuarioEntity;
import io.ebean.Database;

import java.util.List;

/**
 * Contexto de Ebean sobre el mismo pool H2 que usa el acceso SQL existente.
 */
public final class EbeanOrm implements AutoCloseable {

    private final Database database;

    public EbeanOrm(Db db) {
        this.database = Database.builder()
                .name("ekonova")
                .dataSource(db.dataSource())
                .databasePlatformName("h2")
                .classes(List.of(UsuarioEntity.class))
                .ddlGenerate(false)
                .ddlRun(false)
                .register(true)
                .defaultDatabase(false)
                .shutdownHook(false)
                .build();
    }

    public Database db() {
        return database;
    }

    @Override
    public void close() {
        database.shutdown(false, false);
    }
}
