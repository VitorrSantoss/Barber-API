#!/bin/bash
# RESTAURA um backup POR CIMA do banco de produção. Só use em caso de
# desastre, com a API parada:
#
#   docker compose stop api
#   docker compose exec -e CONFIRMAR=sim backup bash /scripts/restaurar.sh /backups/ARQUIVO.sql.gz
#   docker compose start api
#
# Antes de restaurar, ele faz um backup de segurança do estado atual.
set -euo pipefail

: "${MYSQL_HOST:?defina MYSQL_HOST}"
: "${MYSQL_DATABASE:?defina MYSQL_DATABASE}"
: "${MYSQL_USER:?defina MYSQL_USER}"
: "${MYSQL_PWD:?defina MYSQL_PWD}"

arquivo="${1:?informe o arquivo de backup}"
[ -f "$arquivo" ] || { echo "Arquivo não encontrado: $arquivo" >&2; exit 1; }

if [ "${CONFIRMAR:-}" != "sim" ]; then
  echo "Isto SUBSTITUI o banco '$MYSQL_DATABASE' pelo conteúdo de $arquivo." >&2
  echo "Pare a API e rode de novo com CONFIRMAR=sim." >&2
  exit 1
fi

if [ -f "$arquivo.sha256" ]; then
  sha256sum -c "$arquivo.sha256" > /dev/null
fi
gzip -t "$arquivo"

echo "[restaurar] backup de segurança do estado atual"
BACKUP_RETENCAO_DIAS=36500 bash "$(dirname "$0")/backup.sh"

echo "[restaurar] restaurando $arquivo em $MYSQL_DATABASE"
zcat "$arquivo" | mysql --host="$MYSQL_HOST" --user="$MYSQL_USER" "$MYSQL_DATABASE"
echo "[restaurar] concluído. Suba a API: docker compose start api"
