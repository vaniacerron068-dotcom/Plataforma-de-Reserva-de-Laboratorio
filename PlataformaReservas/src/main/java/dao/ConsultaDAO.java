package dao;

import conexion.Conexion;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Consultas que usa la API: catálogo, disponibilidad y administración. */
public class ConsultaDAO {

    private interface Mapeo {
        Map<String, Object> aplicar(ResultSet rs) throws SQLException;
    }

    private List<Map<String, Object>> consultar(
            String sql, Mapeo mapeo, Object... params) throws SQLException {
        try (Connection con = Conexion.conectar();
             PreparedStatement ps = con.prepareStatement(sql)) {
            asignar(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                List<Map<String, Object>> filas = new ArrayList<>();
                while (rs.next()) {
                    filas.add(mapeo.aplicar(rs));
                }
                return filas;
            }
        }
    }

    private static void asignar(PreparedStatement ps, Object... params)
            throws SQLException {
        for (int i = 0; i < params.length; i++) {
            ps.setObject(i + 1, params[i]);
        }
    }

    public void verificarConexion() throws SQLException {
        consultar("SELECT 1", rs -> Map.of());
    }

    public List<Map<String, Object>> sedes() throws SQLException {
        return consultar("""
            SELECT id_sede, nombre, direccion, estado
            FROM sede WHERE estado = 'ACTIVA' ORDER BY id_sede
            """, rs -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("idSede", rs.getLong("id_sede"));
            m.put("nombre", rs.getString("nombre"));
            m.put("direccion", texto(rs.getString("direccion")));
            m.put("estado", rs.getString("estado"));
            return m;
        });
    }

    public List<Map<String, Object>> horarios() throws SQLException {
        return consultar("""
            SELECT id_horario, hora_inicio, hora_fin, estado
            FROM horario WHERE estado = 'ACTIVO' ORDER BY hora_inicio
            """, rs -> {
            Map<String, Object> m = new LinkedHashMap<>();
            String inicio = rs.getString("hora_inicio");
            String fin = rs.getString("hora_fin");
            m.put("idHorario", rs.getLong("id_horario"));
            m.put("horaInicio", inicio);
            m.put("horaFin", fin);
            m.put("etiqueta", etiqueta(inicio, fin));
            m.put("estado", rs.getString("estado"));
            return m;
        });
    }

    public List<Map<String, Object>> espacios() throws SQLException {
        return consultar("""
            SELECT id_espacio, id_sede, nombre, tipo, capacidad,
                   descripcion, equipamiento, imagen, estado
            FROM espacio ORDER BY id_espacio
            """, rs -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("idEspacio", rs.getLong("id_espacio"));
            m.put("idSede", rs.getLong("id_sede"));
            m.put("nombre", rs.getString("nombre"));
            m.put("tipo", rs.getString("tipo"));
            m.put("capacidad", rs.getInt("capacidad"));
            m.put("descripcion", texto(rs.getString("descripcion")));
            List<String> equipos = new ArrayList<>();
            for (String e : texto(rs.getString("equipamiento")).split(",")) {
                if (!e.isBlank()) {
                    equipos.add(e.trim());
                }
            }
            m.put("equipamiento", equipos);
            m.put("imagen", rs.getString("imagen"));
            m.put("estado", rs.getString("estado"));
            return m;
        });
    }

    public long crearEspacio(long idSede, String nombre, String tipo,
            int capacidad, String descripcion, String equipamiento)
            throws SQLException {
        String sql = """
            INSERT INTO espacio
                (id_sede, nombre, tipo, capacidad, descripcion, equipamiento)
            VALUES (?, ?, ?, ?, ?, ?)
            """;
        try (Connection con = Conexion.conectar();
             PreparedStatement ps = con.prepareStatement(
                 sql, Statement.RETURN_GENERATED_KEYS)) {
            asignar(ps, idSede, nombre, tipo, capacidad,
                    descripcion, equipamiento);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        }
    }

    public boolean cambiarEstadoEspacio(long id, String estado)
            throws SQLException {
        try (Connection con = Conexion.conectar();
             PreparedStatement ps = con.prepareStatement(
                 "UPDATE espacio SET estado = ? WHERE id_espacio = ?")) {
            asignar(ps, estado, id);
            return ps.executeUpdate() > 0;
        }
    }

    /** Bloques que se cruzan con alguna reserva vigente. */
    public List<Long> horariosOcupados(long idEspacio, LocalDate fecha)
            throws SQLException {
        return consultar("""
            SELECT DISTINCT h.id_horario
            FROM horario h
            INNER JOIN horario o
                ON o.hora_inicio < h.hora_fin AND o.hora_fin > h.hora_inicio
            INNER JOIN reserva r ON r.id_horario = o.id_horario
            WHERE r.id_espacio = ? AND r.fecha = ?
              AND r.estado <> 'CANCELADA'
            """, rs -> Map.of("id", rs.getLong(1)),
            idEspacio, java.sql.Date.valueOf(fecha))
            .stream().map(m -> (Long) m.get("id")).toList();
    }

    public long reservasConfirmadas() throws SQLException {
        return (Long) consultar(
            "SELECT COUNT(*) FROM reserva WHERE estado = 'CONFIRMADA'",
            rs -> Map.of("n", rs.getLong(1))).get(0).get("n");
    }

    /** Si idUsuario es null devuelve todas las reservas (administrador). */
    public List<Map<String, Object>> reservas(Long idUsuario)
            throws SQLException {
        String sql = """
            SELECT r.id_reserva, r.id_usuario, r.id_espacio, r.id_horario,
                   r.fecha, r.motivo, r.estado, r.fecha_registro,
                   u.nombres, u.apellidos,
                   e.nombre AS espacio_nombre, e.id_sede,
                   s.nombre AS sede_nombre,
                   h.hora_inicio, h.hora_fin
            FROM reserva r
            INNER JOIN usuario u ON u.id_usuario = r.id_usuario
            INNER JOIN espacio e ON e.id_espacio = r.id_espacio
            INNER JOIN sede s ON s.id_sede = e.id_sede
            INNER JOIN horario h ON h.id_horario = r.id_horario
            """
            + (idUsuario == null ? "" : " WHERE r.id_usuario = ?")
            + " ORDER BY r.fecha DESC, r.id_reserva DESC";
        Object[] params = idUsuario == null
                ? new Object[0] : new Object[] {idUsuario};
        return consultar(sql, rs -> {
            Map<String, Object> m = new LinkedHashMap<>();
            long id = rs.getLong("id_reserva");
            String fecha = rs.getString("fecha");
            m.put("idReserva", id);
            m.put("idUsuario", rs.getLong("id_usuario"));
            m.put("usuarioNombre",
                    rs.getString("nombres") + " " + rs.getString("apellidos"));
            m.put("idEspacio", rs.getLong("id_espacio"));
            m.put("espacioNombre", rs.getString("espacio_nombre"));
            m.put("idSede", rs.getLong("id_sede"));
            m.put("sedeNombre", rs.getString("sede_nombre"));
            m.put("idHorario", rs.getLong("id_horario"));
            m.put("horarioEtiqueta", etiqueta(
                    rs.getString("hora_inicio"), rs.getString("hora_fin")));
            m.put("fecha", fecha);
            m.put("motivo", texto(rs.getString("motivo")));
            m.put("estado", rs.getString("estado"));
            m.put("codigoVerificacion", String.format(
                    "LAB-%s-%04d", fecha.substring(0, 4), id));
            m.put("fechaRegistro", rs.getString("fecha_registro"));
            return m;
        }, params);
    }

    /**
     * Cambio de estado por el administrador. Devuelve false si la reserva no
     * existe o si reactivarla chocaría con otra.
     */
    public boolean cambiarEstadoReserva(long idReserva, String estado)
            throws SQLException {
        try (Connection con = Conexion.conectar()) {
            con.setAutoCommit(false);
            try {
                long idEspacio;
                java.sql.Date fecha;
                java.sql.Time inicio;
                java.sql.Time fin;
                // Bloquea la reserva y su espacio mientras se valida.
                try (PreparedStatement ps = con.prepareStatement("""
                        SELECT r.id_espacio, r.fecha,
                               h.hora_inicio, h.hora_fin
                        FROM reserva r
                        INNER JOIN espacio e ON e.id_espacio = r.id_espacio
                        INNER JOIN horario h ON h.id_horario = r.id_horario
                        WHERE r.id_reserva = ?
                        FOR UPDATE
                        """)) {
                    ps.setLong(1, idReserva);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            con.rollback();
                            return false;
                        }
                        idEspacio = rs.getLong("id_espacio");
                        fecha = rs.getDate("fecha");
                        inicio = rs.getTime("hora_inicio");
                        fin = rs.getTime("hora_fin");
                    }
                }
                if (!"CANCELADA".equals(estado)) {
                    try (PreparedStatement ps = con.prepareStatement("""
                            SELECT COUNT(*)
                            FROM reserva r
                            INNER JOIN horario h ON h.id_horario = r.id_horario
                            WHERE r.id_espacio = ? AND r.fecha = ?
                              AND r.estado <> 'CANCELADA'
                              AND r.id_reserva <> ?
                              AND h.hora_inicio < ? AND h.hora_fin > ?
                            """)) {
                        asignar(ps, idEspacio, fecha, idReserva, fin, inicio);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next() && rs.getInt(1) > 0) {
                                con.rollback();
                                return false;
                            }
                        }
                    }
                }
                try (PreparedStatement ps = con.prepareStatement(
                        "UPDATE reserva SET estado = ? WHERE id_reserva = ?")) {
                    asignar(ps, estado, idReserva);
                    ps.executeUpdate();
                }
                con.commit();
                return true;
            } catch (SQLException e) {
                con.rollback();
                throw e;
            }
        }
    }

    private static String texto(String s) {
        return s == null ? "" : s;
    }

    private static String etiqueta(String inicio, String fin) {
        return inicio.substring(0, 5) + " - " + fin.substring(0, 5);
    }
}
