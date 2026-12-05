package api;

import com.sun.net.httpserver.HttpServer;
import dao.UsuarioDAO;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.TimeZone;
import java.util.concurrent.Executors;

/** Punto de entrada del servidor. */
public class Main {

    public static void main(String[] args)
            throws IOException, InterruptedException {
        // "Hoy" y la hora actual se calculan en la zona de la institución.
        TimeZone.setDefault(TimeZone.getTimeZone(
                env("APP_TZ", "America/Lima")));

        int puerto = Integer.parseInt(env("PORT", "8080"));
        HttpServer servidor =
                HttpServer.create(new InetSocketAddress(puerto), 0);
        servidor.createContext("/api/", new ApiHandler(
                new Token(System.getenv("TOKEN_SECRET")),
                System.getenv("CORS_ORIGIN")));
        servidor.createContext("/", new StaticHandler(
                Path.of(env("STATIC_DIR", "public"))));
        servidor.setExecutor(Executors.newFixedThreadPool(16));

        crearAdministradorInicial();
        servidor.start();
        System.out.println("Servidor escuchando en el puerto " + puerto);
    }

    /** Crea el administrador definido por ADMIN_EMAIL y ADMIN_PASSWORD. */
    private static void crearAdministradorInicial()
            throws InterruptedException {
        String correo = env("ADMIN_EMAIL", "").trim().toLowerCase();
        String clave = env("ADMIN_PASSWORD", "");
        if (correo.isEmpty() || clave.isEmpty()) {
            return;
        }
        if (clave.length() < 8) {
            throw new IllegalStateException(
                    "ADMIN_PASSWORD debe tener al menos 8 caracteres.");
        }
        UsuarioDAO usuarios = new UsuarioDAO();
        // La base de datos puede tardar en estar lista.
        for (int intento = 1; intento <= 10; intento++) {
            try {
                if (!usuarios.correoExiste(correo)) {
                    usuarios.crearAdministrador(correo, clave);
                    System.out.println("Administrador inicial creado.");
                }
                return;
            } catch (SQLException e) {
                System.err.println("Base de datos no disponible (intento "
                        + intento + "): " + e.getMessage());
                Thread.sleep(3000);
            }
        }
        System.err.println("No se pudo crear el administrador inicial.");
    }

    private static String env(String nombre, String porDefecto) {
        String valor = System.getenv(nombre);
        return valor == null || valor.isBlank() ? porDefecto : valor;
    }
}
