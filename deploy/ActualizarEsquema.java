import org.flywaydb.core.Flyway;

/** Aplica las migraciones del JAR sobre una instalación existente. */
class ActualizarEsquema {
    public static void main(String[] args) {
        String url = System.getenv("DB_URL");
        String clave = System.getenv("DB_OWNER_PASSWORD");
        if (url == null || clave == null || clave.isBlank()) {
            throw new IllegalStateException("Falta la configuración de la base de datos.");
        }
        Flyway.configure()
                .dataSource(url, "turnos_owner", clave)
                .locations("filesystem:/tmp/BOOT-INF/classes/db/migration")
                .load().migrate();
    }
}
