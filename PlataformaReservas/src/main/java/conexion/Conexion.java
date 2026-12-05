package conexion;


/**
 *
 * @author Giuss
 */

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class Conexion {

    // Las credenciales se leen de variables de entorno.
    // Nunca las escribas en el código fuente.
    private static final String URL = env("DB_URL",
            "jdbc:mysql://localhost:3306/reservas_academicas"
            + "?serverTimezone=America/Lima"
            + "&sslMode=PREFERRED&allowPublicKeyRetrieval=true");

    private static final String USUARIO = env("DB_USER", "root");
    private static final String CLAVE = env("DB_PASSWORD", "");

    private static String env(String nombre, String porDefecto) {
        String valor = System.getenv(nombre);
        return valor == null || valor.isBlank() ? porDefecto : valor;
    }

    public static Connection conectar() throws SQLException {
        return DriverManager.getConnection(
                URL,
                USUARIO,
                CLAVE
        );
    }
}
