#!/usr/bin/env bash
# Despliega (o actualiza) Duoc Connect en el servidor. Ejecutar desde la raíz del repo:
#   ./deploy/deploy.sh
set -euo pipefail
cd "$(dirname "$0")/.."

if [[ ! -f .env.local ]]; then
  echo "Falta .env.local. Cópialo desde deploy/env.local.example y completa los valores." >&2
  exit 1
fi

# Revisa que estén las variables obligatorias y que no se usen los valores públicos del repo.
faltan=0
for var in DOMAIN CORS_ALLOWED_ORIGINS FRONTEND_URL JWT_SECRET POSTGRES_PASSWORD ADMIN_PASSWORD; do
  valor=$(grep -E "^${var}=" .env.local | tail -n1 | cut -d= -f2- || true)
  if [[ -z "$valor" || "$valor" == *"CAMBIAR"* ]]; then
    echo "  - Completa ${var} en .env.local" >&2
    faltan=1
  fi
done
[[ $faltan -eq 0 ]] || exit 1

git pull --ff-only
docker compose --env-file .env --env-file .env.local \
  -f docker-compose.yml -f docker-compose.prod.yml up -d --build --remove-orphans
docker image prune -f >/dev/null

echo
docker compose --env-file .env --env-file .env.local -f docker-compose.yml -f docker-compose.prod.yml ps
echo
echo "Listo: https://$(grep -E '^DOMAIN=' .env.local | tail -n1 | cut -d= -f2-)"
