#!/usr/bin/env bash
# Prueba de punta a punta contra una instancia en marcha.
# Uso: ADMIN_EMAIL=... ADMIN_PASSWORD=... scripts/prueba_api.sh [URL]
set -euo pipefail
URL="${1:-http://localhost:8080}"
FECHA="2099-01-15"

codigo() { curl -s -o /tmp/resp.json -w '%{http_code}' "$@"; }
esperar() {
  local esperado="$1" nombre="$2"; shift 2
  local real; real=$(codigo "$@")
  if [ "$real" != "$esperado" ]; then
    echo "FALLO $nombre: esperado $esperado, recibido $real"; cat /tmp/resp.json; echo; exit 1
  fi
  echo "OK    $nombre"
}
campo() { python3 -c "import json;print(json.load(open('/tmp/resp.json'))$1)"; }
json=(-H 'Content-Type: application/json')

for _ in $(seq 1 30); do [ "$(codigo "$URL/api/health" || true)" = 200 ] && break; sleep 2; done
esperar 200 "salud" "$URL/api/health"
esperar 200 "frontend" "$URL/"
for r in sedes horarios espacios estadisticas; do esperar 200 "$r" "$URL/api/$r"; done

CORREO="prueba$(date +%s)@universidad.edu.pe"
esperar 201 "registro" "${json[@]}" -d "{\"nombres\":\"Ana\",\"apellidos\":\"Prueba\",\"correo\":\"$CORREO\",\"clave\":\"clave-segura-1\"}" "$URL/api/auth/registro"
T=$(campo "['token']")
AUTH=(-H "Authorization: Bearer $T")
esperar 401 "clave incorrecta" "${json[@]}" -d "{\"correo\":\"$CORREO\",\"clave\":\"incorrecta1\"}" "$URL/api/auth/login"
esperar 401 "sin sesión" "$URL/api/reservas"
esperar 200 "perfil" "${AUTH[@]}" "$URL/api/auth/me"

# Espacio y horario libres para la fecha de prueba
HORARIO=""
esperar 200 "espacios disponibles" "$URL/api/espacios"
LIBRES=$(python3 -c "import json;print(*[e['idEspacio'] for e in json.load(open('/tmp/resp.json')) if e['estado']=='DISPONIBLE'])")
for E in $LIBRES; do
  esperar 200 "disponibilidad espacio $E" "$URL/api/disponibilidad?idEspacio=$E&fecha=$FECHA"
  HORARIO=$(python3 -c "import json;o=json.load(open('/tmp/resp.json'))['ocupados'];print(next((h for h in range(1,7) if h not in o),''))")
  [ -n "$HORARIO" ] && break
done
DATOS="{\"idEspacio\":$E,\"idHorario\":$HORARIO,\"fecha\":\"$FECHA\",\"motivo\":\"Prueba\"}"
esperar 201 "crear reserva" "${AUTH[@]}" "${json[@]}" -d "$DATOS" "$URL/api/reservas"
ID=$(campo "['idReserva']")
esperar 400 "rechaza choque de horario" "${AUTH[@]}" "${json[@]}" -d "$DATOS" "$URL/api/reservas"
esperar 403 "estudiante no administra" -X PUT "${AUTH[@]}" "${json[@]}" -d '{"estado":"INACTIVO"}' "$URL/api/espacios/1/estado"
esperar 200 "cancelar reserva" -X PUT "${AUTH[@]}" "$URL/api/reservas/$ID/cancelar"

if [ -n "${ADMIN_EMAIL:-}" ]; then
  esperar 200 "login admin" "${json[@]}" -d "{\"correo\":\"$ADMIN_EMAIL\",\"clave\":\"$ADMIN_PASSWORD\"}" "$URL/api/auth/login"
  ADM=(-H "Authorization: Bearer $(campo "['token']")")
  esperar 200 "admin lista reservas" "${ADM[@]}" "$URL/api/reservas"
  esperar 200 "admin reactiva reserva" -X PUT "${ADM[@]}" "${json[@]}" -d '{"estado":"CONFIRMADA"}' "$URL/api/reservas/$ID/estado"
  esperar 200 "admin cancela reserva" -X PUT "${ADM[@]}" "${json[@]}" -d '{"estado":"CANCELADA"}' "$URL/api/reservas/$ID/estado"
  esperar 201 "admin crea espacio" "${ADM[@]}" "${json[@]}" -d "{\"idSede\":1,\"nombre\":\"Espacio prueba $(date +%s)\",\"tipo\":\"OTRO\",\"capacidad\":5,\"descripcion\":\"Prueba\"}" "$URL/api/espacios"
  NUEVO=$(campo "['idEspacio']")
  esperar 200 "admin cambia estado" -X PUT "${ADM[@]}" "${json[@]}" -d '{"estado":"INACTIVO"}' "$URL/api/espacios/$NUEVO/estado"
fi
echo "Todas las pruebas pasaron."
