# Backend y despliegue

Un solo contenedor sirve la API (`/api`) y el frontend en el puerto 8080.
La base de datos MySQL va aparte.

## 1. Probar en tu computadora (requiere Docker Desktop)

```bash
cp .env.example .env      # edita .env y cambia las claves
docker compose up -d --build
```

Abre http://localhost:8080 e inicia sesión con `ADMIN_EMAIL` / `ADMIN_PASSWORD`.
Los estudiantes se registran desde la web.

- Ver registros: `docker compose logs -f app`
- Detener: `docker compose down`
- Borrar también los datos (y volver a ejecutar el SQL): `docker compose down -v`

## 2. Publicar en Docker Hub

1. En Docker Hub crea el repositorio `reservas-laboratorio`.
2. En Account settings crea un *access token* con permiso de lectura y escritura.
3. En GitHub: Settings → Secrets and variables → Actions, crea
   `DOCKERHUB_USERNAME` y `DOCKERHUB_TOKEN`.
4. Al hacer push a `main`, el flujo *Publicar imagen en Docker Hub* sube la imagen.

A mano:

```bash
docker login
docker build -t TUUSUARIO/reservas-laboratorio:latest .
docker push TUUSUARIO/reservas-laboratorio:latest
```

## 3. Desplegar en Azure (opcional; puede generar costos)

Primero publica la imagen (paso 2). Luego abre Azure Cloud Shell (Bash):

```bash
git clone URL_DE_TU_REPOSITORIO app && cd app
export IMAGEN=docker.io/TUUSUARIO/reservas-laboratorio:latest
read -rsp "Clave MySQL: " DB_PASSWORD; echo; export DB_PASSWORD
export ADMIN_EMAIL=admin@universidad.edu.pe
read -rsp "Clave admin: " ADMIN_PASSWORD; echo; export ADMIN_PASSWORD
bash scripts/desplegar_azure.sh
```

Si tu suscripción no permite la región, usa otra: `export REGION=brazilsouth`.

## Desarrollo sin Docker

Necesitas Java 17, Maven, Node 22 y MySQL 8.

```bash
mysql -u root -p < reservas_academicas.sql   # ¡borra la base si ya existe!
export DB_PASSWORD='tu-clave'
cd PlataformaReservas && mvn clean package && java -jar target/app.jar
# en otra terminal
cd frontend && npm install && npm run dev
```

## API

| Método y ruta | Acceso |
|---|---|
| `GET /api/health`, `/sedes`, `/horarios`, `/espacios`, `/estadisticas` | público |
| `GET /api/disponibilidad?idEspacio=1&fecha=2026-12-10` | público |
| `POST /api/auth/registro`, `POST /api/auth/login` | público |
| `GET /api/auth/me` | sesión |
| `GET /api/reservas` (propias; todas si es admin), `POST /api/reservas` | sesión |
| `PUT /api/reservas/{id}/cancelar` | dueño de la reserva |
| `PUT /api/reservas/{id}/estado` | administrador |
| `POST /api/espacios`, `PUT /api/espacios/{id}/estado` | administrador |

La sesión se envía como `Authorization: Bearer <token>` y dura 8 horas.

## Variables de entorno

`DB_URL`, `DB_USER`, `DB_PASSWORD`, `TOKEN_SECRET` (32+ caracteres),
`ADMIN_EMAIL`, `ADMIN_PASSWORD`, `PORT` (8080), `APP_TZ` (America/Lima),
`CORS_ORIGIN` (solo si el frontend está en otro dominio, p. ej. GitHub Pages:
`https://tuusuario.github.io`, y define la variable `API_URL` en GitHub).

## Pendiente antes de un uso real

- Servir siempre por HTTPS (Azure Container Apps ya lo hace).
- Limitar los intentos de inicio de sesión.
