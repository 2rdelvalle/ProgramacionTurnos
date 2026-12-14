import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** Exclusivamente para una base NUEVA: rechaza cualquier esquema ya existente. */
class Inicializar {
    public static void main(String[] args) throws Exception {
        String url = System.getenv("DB_URL");
        String owner = System.getenv("DB_OWNER_PASSWORD");
        String password = System.getenv("ADMIN_PASSWORD");
        if (password == null || password.length() < 12 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw new IllegalArgumentException("La clave inicial requiere entre 12 caracteres y 72 bytes");
        try (Connection c = DriverManager.getConnection(url, "turnos_owner", owner);
             Statement s = c.createStatement()) {
            var r = s.executeQuery("SELECT count(*) FROM information_schema.tables WHERE table_schema='public'");
            r.next();
            if (r.getInt(1) != 0) throw new IllegalStateException("La inicializacion solo admite una base vacia; no se modificaron datos");
        }
        Flyway.configure().dataSource(url, "turnos_owner", owner)
            .locations("filesystem:/tmp/BOOT-INF/classes/db/migration").load().migrate();
        try (Connection c = DriverManager.getConnection(url, "turnos_owner", owner)) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                // Conservar exclusivamente catalogos organizacionales y parametros, no operaciones ni personas.
                Set<String> conservar = Set.of("flyway_schema_history", "area", "cargo", "cargo_area",
                    "habilitacion", "tipo_operacion", "operacion_habilitacion", "novedad",
                    "parametro_laboral", "parametro_texto", "configuracion_alimentacion", "horario_frecuente");
                List<String> vaciar = new ArrayList<>();
                var r = s.executeQuery("SELECT tablename FROM pg_tables WHERE schemaname='public'");
                while (r.next()) if (!conservar.contains(r.getString(1))) vaciar.add('"' + r.getString(1).replace("\"", "\"\"") + '"');
                s.execute("TRUNCATE " + String.join(",", vaciar) + " RESTART IDENTITY CASCADE");
                try (PreparedStatement p = c.prepareStatement("INSERT INTO usuario(username,nombre_completo,password_hash) VALUES ('sistemas','Sistemas',?)")) {
                    p.setString(1, new BCryptPasswordEncoder(12).encode(password)); p.executeUpdate();
                }
                s.execute("INSERT INTO usuario_rol SELECT id,'ADMIN' FROM usuario WHERE username='sistemas'");
                String runtime = System.getenv("DB_APP_PASSWORD");
                if (runtime == null || !runtime.matches("[a-f0-9]{64}")) throw new IllegalArgumentException("Clave de servicio no valida");
                s.execute("CREATE ROLE programacion_app LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION PASSWORD '" + runtime + "'");
                s.execute("REVOKE CREATE ON SCHEMA public FROM PUBLIC");
                s.execute("REVOKE ALL ON DATABASE turnos FROM PUBLIC");
                s.execute("GRANT CONNECT ON DATABASE turnos TO programacion_app");
                s.execute("GRANT USAGE ON SCHEMA public TO programacion_app");
                s.execute("GRANT SELECT,INSERT,UPDATE,DELETE ON ALL TABLES IN SCHEMA public TO programacion_app");
                s.execute("REVOKE ALL ON flyway_schema_history FROM programacion_app");
                s.execute("GRANT USAGE,SELECT ON ALL SEQUENCES IN SCHEMA public TO programacion_app");
                s.execute("CREATE TABLE inicializacion_produccion(fecha timestamptz NOT NULL DEFAULT now(), origen text NOT NULL)");
                s.execute("INSERT INTO inicializacion_produccion(origen) VALUES ('Base nueva: solo sistemas. Planta pendiente de documentos reales.')");
                c.commit();
                System.out.println("Inicializacion completada: una cuenta sistemas, sin colaboradores ni actividad de prueba.");
            } catch (Exception e) { c.rollback(); throw e; }
        }
    }
}
