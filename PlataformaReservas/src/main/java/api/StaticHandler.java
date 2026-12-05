package api;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** Sirve el frontend compilado (carpeta dist de Vite). */
class StaticHandler implements HttpHandler {

    private static final Map<String, String> TIPOS = Map.of(
            "html", "text/html; charset=utf-8",
            "js", "text/javascript; charset=utf-8",
            "css", "text/css; charset=utf-8",
            "svg", "image/svg+xml",
            "png", "image/png",
            "ico", "image/x-icon",
            "json", "application/json");

    private final Path raiz;

    StaticHandler(Path raiz) {
        this.raiz = raiz.toAbsolutePath().normalize();
    }

    @Override
    public void handle(HttpExchange ex) throws IOException {
        try (ex) {
            String ruta = ex.getRequestURI().getPath();
            Path archivo = raiz.resolve(ruta.replaceFirst("^/+", ""))
                    .normalize();
            // Impide salir de la carpeta pública con "..".
            if (!archivo.startsWith(raiz) || !Files.isRegularFile(archivo)) {
                archivo = raiz.resolve("index.html");
            }
            if (!ex.getRequestMethod().equals("GET")
                    || !Files.isRegularFile(archivo)) {
                ex.sendResponseHeaders(404, -1);
                return;
            }
            String nombre = archivo.getFileName().toString();
            String ext = nombre.substring(nombre.lastIndexOf('.') + 1);
            ex.getResponseHeaders().set("Content-Type",
                    TIPOS.getOrDefault(ext, "application/octet-stream"));
            ex.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
            ex.sendResponseHeaders(200, Files.size(archivo));
            Files.copy(archivo, ex.getResponseBody());
        }
    }
}
