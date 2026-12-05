// Cliente de la API REST. En producción el backend sirve el frontend, así que
// las rutas son relativas. Para otro dominio, define VITE_API_URL al compilar.
const BASE = (import.meta.env.VITE_API_URL || '').replace(/\/$/, '');
const CLAVE_TOKEN = 'edulab_token';

const leerToken = () => {
  try { return sessionStorage.getItem(CLAVE_TOKEN); } catch { return null; }
};

export const guardarToken = (token) => {
  try {
    if (token) sessionStorage.setItem(CLAVE_TOKEN, token);
    else sessionStorage.removeItem(CLAVE_TOKEN);
  } catch { /* almacenamiento no disponible */ }
};

async function pedir(ruta, { method = 'GET', body } = {}) {
  const headers = {};
  const token = leerToken();
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body) headers['Content-Type'] = 'application/json';

  let respuesta;
  try {
    respuesta = await fetch(`${BASE}/api${ruta}`, {
      method,
      headers,
      body: body ? JSON.stringify(body) : undefined
    });
  } catch {
    throw new Error('No se pudo conectar con el servidor.');
  }

  const datos = await respuesta.json().catch(() => null);
  if (!respuesta.ok || datos === null) {
    const error = new Error(datos?.error || 'El servidor no respondió correctamente.');
    error.status = respuesta.status;
    throw error;
  }
  return datos;
}

export const api = {
  haySesion: () => Boolean(leerToken()),
  yo: () => pedir('/auth/me'),
  login: (correo, clave) => pedir('/auth/login', { method: 'POST', body: { correo, clave } }),
  registro: (datos) => pedir('/auth/registro', { method: 'POST', body: datos }),
  sedes: () => pedir('/sedes'),
  horarios: () => pedir('/horarios'),
  espacios: () => pedir('/espacios'),
  estadisticas: () => pedir('/estadisticas'),
  disponibilidad: (idEspacio, fecha) =>
    pedir(`/disponibilidad?idEspacio=${idEspacio}&fecha=${encodeURIComponent(fecha)}`),
  reservas: () => pedir('/reservas'),
  crearReserva: (datos) => pedir('/reservas', { method: 'POST', body: datos }),
  cancelarReserva: (id) => pedir(`/reservas/${id}/cancelar`, { method: 'PUT' }),
  estadoReserva: (id, estado) => pedir(`/reservas/${id}/estado`, { method: 'PUT', body: { estado } }),
  crearEspacio: (datos) => pedir('/espacios', { method: 'POST', body: datos }),
  estadoEspacio: (id, estado) => pedir(`/espacios/${id}/estado`, { method: 'PUT', body: { estado } })
};
