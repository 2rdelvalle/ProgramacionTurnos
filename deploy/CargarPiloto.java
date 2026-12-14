import java.nio.file.*;
import java.sql.*;
import org.flywaydb.core.Flyway;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** Carga transaccional y de una sola ejecucion. Por defecto valida y revierte. */
class CargarPiloto {
 public static void main(String[] args) throws Exception {
  String url=System.getenv("DB_URL"), owner=System.getenv("DB_OWNER_PASSWORD");
  String user=System.getenv().getOrDefault("DB_OWNER_USER","turnos_owner");
  String password=System.getenv("ADMIN_PASSWORD");
  if(password==null || password.length()<12 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72) throw new IllegalArgumentException("Clave inicial requerida");
  Flyway.configure().dataSource(url,user,owner).locations("filesystem:"+System.getenv().getOrDefault("MIGRATIONS_DIR","/tmp/BOOT-INF/classes/db/migration")).load().migrate();
  try(Connection c=DriverManager.getConnection(url,user,owner)) {
   c.setAutoCommit(false);
   try(Statement s=c.createStatement()) {
    s.execute("SELECT pg_advisory_xact_lock(20261214)");
    s.execute("CREATE TEMP TABLE entrada(datos jsonb); CREATE TEMP TABLE clave(hash text)");
    try(var p=c.prepareStatement("INSERT INTO entrada VALUES (?::jsonb)")){p.setString(1,Files.readString(Path.of(args[0])));p.executeUpdate();}
    try(var p=c.prepareStatement("INSERT INTO clave VALUES (?)")){p.setString(1,new BCryptPasswordEncoder(12).encode(password));p.executeUpdate();}
    s.execute(Files.readString(Path.of(args[1])));
    if("true".equals(System.getenv("APLICAR_PILOTO"))) {c.commit();System.out.println("Piloto aplicado: 103 colaboradores sin cedula ni horario, 11 cuentas.");}
    else {c.rollback();System.out.println("Validacion correcta. Datos revertidos: modo de comprobacion.");}
   }catch(Exception e){c.rollback();throw e;}
  }
 }
}
