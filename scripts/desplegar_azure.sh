#!/usr/bin/env bash
# Despliega en Azure Container Apps + Azure Database for MySQL.
# Ejecútalo en Azure Cloud Shell (Bash), desde la raíz del repositorio.
# ATENCIÓN: crea recursos que pueden generar costos y (re)crea la base de datos.
set -euo pipefail

: "${IMAGEN:?ej. IMAGEN=docker.io/tuusuario/reservas-laboratorio:latest}"
: "${DB_PASSWORD:?clave de MySQL (mayúsculas, minúsculas y números)}"
: "${ADMIN_EMAIL:?correo del administrador}"
: "${ADMIN_PASSWORD:?clave del administrador (mínimo 8)}"

GRUPO="${GRUPO:-rg-reservas}"
REGION="${REGION:-eastus2}"
MYSQL="${MYSQL:-mysql-reservas-$RANDOM$RANDOM}"
TOKEN_SECRET="${TOKEN_SECRET:-$(openssl rand -hex 32)}"

az extension add --name containerapp --upgrade --yes
az provider register --namespace Microsoft.App --wait
az provider register --namespace Microsoft.OperationalInsights --wait
az provider register --namespace Microsoft.DBforMySQL --wait

az group create --name "$GRUPO" --location "$REGION"

# 0.0.0.0 = solo recursos de Azure (incluye Cloud Shell)
az mysql flexible-server create \
  --resource-group "$GRUPO" --name "$MYSQL" --location "$REGION" \
  --admin-user reservasadmin --admin-password "$DB_PASSWORD" \
  --tier Burstable --sku-name Standard_B1ms --storage-size 20 \
  --public-access 0.0.0.0 --yes

HOST="$MYSQL.mysql.database.azure.com"
MYSQL_PWD="$DB_PASSWORD" mysql -h "$HOST" -u reservasadmin \
  --ssl-mode=REQUIRED < reservas_academicas.sql

az containerapp env create --name env-reservas \
  --resource-group "$GRUPO" --location "$REGION"

az containerapp create \
  --name reservas-laboratorio --resource-group "$GRUPO" \
  --environment env-reservas --image "$IMAGEN" \
  --target-port 8080 --ingress external \
  --min-replicas 1 --max-replicas 1 \
  --secrets "db-password=$DB_PASSWORD" "token-secret=$TOKEN_SECRET" \
            "admin-password=$ADMIN_PASSWORD" \
  --env-vars \
    "DB_URL=jdbc:mysql://$HOST:3306/reservas_academicas?serverTimezone=America/Lima&sslMode=REQUIRED" \
    "DB_USER=reservasadmin" \
    "DB_PASSWORD=secretref:db-password" \
    "TOKEN_SECRET=secretref:token-secret" \
    "ADMIN_EMAIL=$ADMIN_EMAIL" \
    "ADMIN_PASSWORD=secretref:admin-password"

echo "Aplicación publicada en: https://$(az containerapp show \
  --name reservas-laboratorio --resource-group "$GRUPO" \
  --query properties.configuration.ingress.fqdn -o tsv)"
echo "Para borrar todo y dejar de pagar: az group delete --name $GRUPO"
