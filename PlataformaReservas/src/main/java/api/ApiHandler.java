package api;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import dao.ConsultaDAO;
import dao.ReservaDAO;
import dao.UsuarioDAO;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import modelo.Reserva;
import modelo.Usuario;
import servicio.AutenticacionServicio;
import servicio.ReservaServicio;

/** Rutas REST bajo /api. */
class ApiHandler implements HttpHandler {

    private static final int MAX_CUERPO = 64 * 1024;
    private static final Pattern ESTADO_ESPACIO =
            Pattern.compile("/api/espacios/(\\d{1,18})/estado");
    private static final Pattern ACCION_RESERVA =
            Pattern.compile("/api/reservas/(\\d{1,18})/(cancelar|estado)");

    private final Gson gson = new Gson();
    private final Token token;
    private final String origenCors;
    private final ConsultaDAO consultas = new ConsultaDAO();
    private final UsuarioDAO usuarios = new UsuarioDAO();
    private final ReservaDAO reservas = new ReservaDAO();
    private final AutenticacionServicio autenticacion =
            new AutenticacionServicio();
    private final ReservaServicio reservaServicio = new ReservaServicio();

    private record Respuesta(int estado, Object cuerpo) {
    }

    ApiHandler(Token token, String origenCors) {
        this.token = token;
        this.origenCors = origenCors;
    }

    @Override
    public void handle(HttpExchange ex) throws IOException {
        try (ex) {
            if (origenCors != null && !origenCors.isBlank()) {
                var h = ex.getResponseHeaders();
                h.set("Access-Control-Allow-Origin", origenCors);
                h.set("Access-Control-Allow-Headers",
                        "Authorization, Content-Type");
                h.set("Access-Control-Allow-Methods",
                        "GET, POST, PUT, OPTIONS");
            }
            if (ex.getRequestMethod().equals("OPTIONS")) {
                ex.sendResponseHeaders(204, -1);
                return;
            }
            Respuesta r;
            try {
                r = enrutar(ex);
            } catch (ApiException e) {
                r = error(e.estado, e.getMessage());
            } catch (IllegalArgumentException e) {
                r = error(400, e.getMessage());
            } catch (SQLException e) {
                if (e.getSQLState() != null && e.getSQLState().startsWith("23")) {
                    r = error(409, "El registro ya existe o hace referencia "
                            + "a un dato que no existe.");
                } else {
                    e.printStackTrace();
                    r = error(500, "Error al acceder a la base de datos.");
                }
            } catch (RuntimeException e) {
                e.printStackTrace();
                r = error(500, "Error interno del servidor.");
            }
            byte[] json = gson.toJson(r.cuerpo())
                    .getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set(
                    "Content-Type", "application/json; charset=utf-8");
            ex.getResponseHeaders().set("Cache-Control", "no-store");
            ex.sendResponseHeaders(r.estado(), json.length);
            ex.getResponseBody().write(json);
        }
    }

    private Respuesta enrutar(HttpExchange ex)
            throws IOException, SQLException {
        String ruta = ex.getRequestURI().getPath();
        String clave = ex.getRequestMethod() + " " + ruta;

        switch (clave) {
            case "GET /api/health" -> {
                consultas.verificarConexion();
                return ok(Map.of("estado", "OK"));
            }
            case "GET /api/sedes" -> {
                return ok(consultas.sedes());
            }
            case "GET /api/horarios" -> {
                return ok(consultas.horarios());
            }
            case "GET /api/espacios" -> {
                return ok(consultas.espacios());
            }
            case "GET /api/estadisticas" -> {
                return ok(Map.of("reservasConfirmadas",
                        consultas.reservasConfirmadas()));
            }
            case "GET /api/disponibilidad" -> {
                return disponibilidad(ex);
            }
            case "POST /api/auth/registro" -> {
                return registrar(cuerpo(ex));
            }
            case "POST /api/auth/login" -> {
                return login(cuerpo(ex));
            }
            case "GET /api/auth/me" -> {
                return ok(publico(usuarioActual(ex)));
            }
            case "GET /api/reservas" -> {
                Usuario u = usuarioActual(ex);
                return ok(consultas.reservas(
                        esAdmin(u) ? null : u.getIdUsuario()));
            }
            case "POST /api/reservas" -> {
                return crearReserva(usuarioActual(ex), cuerpo(ex));
            }
            case "POST /api/espacios" -> {
                exigirAdmin(ex);
                return crearEspacio(cuerpo(ex));
            }
            default -> {
                // Rutas con identificador, más abajo.
            }
        }

        Matcher m = ESTADO_ESPACIO.matcher(ruta);
        if (m.matches() && ex.getRequestMethod().equals("PUT")) {
            exigirAdmin(ex);
            String estado = opcion(cuerpo(ex), "estado",
                    Set.of("DISPONIBLE", "MANTENIMIENTO", "INACTIVO"));
            if (!consultas.cambiarEstadoEspacio(
                    Long.parseLong(m.group(1)), estado)) {
                throw new ApiException(404, "El espacio no existe.");
            }
            return ok(Map.of("mensaje", "Estado actualizado."));
        }

        m = ACCION_RESERVA.matcher(ruta);
        if (m.matches() && ex.getRequestMethod().equals("PUT")) {
            long id = Long.parseLong(m.group(1));
            if (m.group(2).equals("cancelar")) {
                Usuario u = usuarioActual(ex);
                if (!reservas.cancelarReserva(id, u.getIdUsuario())) {
                    throw new ApiException(404,
                            "No tienes una reserva activa con ese código.");
                }
                return ok(Map.of("mensaje", "Reserva cancelada."));
            }
            exigirAdmin(ex);
            String estado = opcion(cuerpo(ex), "estado",
                    Set.of("PENDIENTE", "CONFIRMADA", "CANCELADA"));
            if (!consultas.cambiarEstadoReserva(id, estado)) {
                throw new ApiException(409, "La reserva no existe o el "
                        + "horario ya está ocupado por otra.");
            }
            return ok(Map.of("mensaje", "Estado actualizado."));
        }

        throw new ApiException(404, "Ruta no encontrada.");
    }

    private Respuesta disponibilidad(HttpExchange ex) throws SQLException {
        Map<String, String> q = new HashMap<>();
        String query = ex.getRequestURI().getRawQuery();
        if (query != null) {
            for (String par : query.split("&")) {
                String[] kv = par.split("=", 2);
                if (kv.length == 2) {
                    q.put(kv[0], URLDecoder.decode(
                            kv[1], StandardCharsets.UTF_8));
                }
            }
        }
        long idEspacio = numero(q.get("idEspacio"), "idEspacio");
        return ok(Map.of("ocupados", consultas.horariosOcupados(
                idEspacio, fecha(q.get("fecha")))));
    }

    private Respuesta registrar(JsonObject c) throws SQLException {
        Usuario u = new Usuario();
        u.setNombres(texto(c, "nombres", 100));
        u.setApellidos(texto(c, "apellidos", 100));
        u.setCorreo(texto(c, "correo", 150));
        String clave = texto(c, "clave", 200);
        // BCrypt solo considera los primeros 72 bytes.
        if (clave.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(400, "La contraseña es demasiado larga.");
        }
        u.setClave(clave);
        autenticacion.registrar(u);
        return new Respuesta(201, sesion(
                autenticacion.iniciarSesion(u.getCorreo(), clave)));
    }

    private Respuesta login(JsonObject c) throws SQLException {
        try {
            return ok(sesion(autenticacion.iniciarSesion(
                    texto(c, "correo", 150), texto(c, "clave", 200))));
        } catch (IllegalArgumentException e) {
            throw new ApiException(401, e.getMessage());
        }
    }

    private Respuesta crearReserva(Usuario u, JsonObject c)
            throws SQLException {
        // El usuario sale del token, nunca del cuerpo de la petición.
        Reserva r = new Reserva(
                u.getIdUsuario(),
                numero(texto(c, "idEspacio", 20), "idEspacio"),
                numero(texto(c, "idHorario", 20), "idHorario"),
                fecha(texto(c, "fecha", 10)),
                texto(c, "motivo", 255));
        reservaServicio.crearReserva(r);
        long id = r.getIdReserva();
        return new Respuesta(201, consultas.reservas(u.getIdUsuario())
                .stream()
                .filter(m -> m.get("idReserva").equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Reserva creada pero no encontrada: " + id)));
    }

    private Respuesta crearEspacio(JsonObject c) throws SQLException {
        String nombre = texto(c, "nombre", 100).trim();
        if (nombre.isEmpty()) {
            throw new ApiException(400, "Indica el nombre del espacio.");
        }
        long capacidad = numero(texto(c, "capacidad", 5), "capacidad");
        if (capacidad > 1000) {
            throw new ApiException(400, "La capacidad máxima es 1000.");
        }
        long id = consultas.crearEspacio(
                numero(texto(c, "idSede", 20), "idSede"),
                nombre,
                opcion(c, "tipo", Set.of("LABORATORIO", "AULA", "OTRO")),
                (int) capacidad,
                texto(c, "descripcion", 255).trim(),
                texto(c, "equipamiento", 500).trim());
        return new Respuesta(201, Map.of("idEspacio", id));
    }

    private Usuario usuarioActual(HttpExchange ex) throws SQLException {
        String h = ex.getRequestHeaders().getFirst("Authorization");
        if (h != null && h.startsWith("Bearer ")) {
            Long id = token.validar(h.substring(7));
            if (id != null) {
                // Se consulta la base para respetar bajas y cambios de rol.
                Usuario u = usuarios.buscarActivoPorId(id);
                if (u != null) {
                    return u;
                }
            }
        }
        throw new ApiException(401, "Inicia sesión para continuar.");
    }

    private void exigirAdmin(HttpExchange ex) throws SQLException {
        if (!esAdmin(usuarioActual(ex))) {
            throw new ApiException(403, "Se requiere rol de administrador.");
        }
    }

    private static boolean esAdmin(Usuario u) {
        return "ADMINISTRADOR".equals(u.getRol());
    }

    private Map<String, Object> sesion(Usuario u) {
        return Map.of("token", token.crear(u.getIdUsuario()),
                "usuario", publico(u));
    }

    private static Map<String, Object> publico(Usuario u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("idUsuario", u.getIdUsuario());
        m.put("nombres", u.getNombres());
        m.put("apellidos", u.getApellidos());
        m.put("correo", u.getCorreo());
        m.put("rol", u.getRol());
        return m;
    }

    private static JsonObject cuerpo(HttpExchange ex) throws IOException {
        try (InputStream in = ex.getRequestBody()) {
            byte[] datos = in.readNBytes(MAX_CUERPO + 1);
            if (datos.length > MAX_CUERPO) {
                throw new ApiException(413, "La petición es demasiado grande.");
            }
            JsonElement json = JsonParser.parseString(
                    new String(datos, StandardCharsets.UTF_8));
            if (!json.isJsonObject()) {
                throw new ApiException(400, "Se esperaba un objeto JSON.");
            }
            return json.getAsJsonObject();
        } catch (JsonParseException e) {
            throw new ApiException(400, "JSON inválido.");
        }
    }

    private static String texto(JsonObject c, String campo, int maximo) {
        JsonElement v = c.get(campo);
        if (v == null || v.isJsonNull()) {
            return "";
        }
        if (!v.isJsonPrimitive() || v.getAsString().length() > maximo) {
            throw new ApiException(400, "Valor inválido en: " + campo);
        }
        return v.getAsString();
    }

    private static String opcion(
            JsonObject c, String campo, Set<String> validas) {
        String v = texto(c, campo, 30);
        if (!validas.contains(v)) {
            throw new ApiException(400, "Valor inválido en: " + campo);
        }
        return v;
    }

    private static long numero(String valor, String campo) {
        if (valor == null || !valor.matches("[1-9]\\d{0,17}")) {
            throw new ApiException(400, "Valor inválido en: " + campo);
        }
        return Long.parseLong(valor);
    }

    private static LocalDate fecha(String valor) {
        try {
            LocalDate f = LocalDate.parse(valor == null ? "" : valor);
            if (f.getYear() > 9999 || f.getYear() < 2000) {
                throw new ApiException(400, "Fecha inválida.");
            }
            return f;
        } catch (DateTimeParseException e) {
            throw new ApiException(400, "Fecha inválida (usa AAAA-MM-DD).");
        }
    }

    private static Respuesta ok(Object cuerpo) {
        return new Respuesta(200, cuerpo);
    }

    private static Respuesta error(int estado, String mensaje) {
        return new Respuesta(estado, Map.of("error", mensaje));
    }
}
