#!/bin/bash
# Gera um backup completo do banco (mysqldump compactado) e apaga os antigos.
#
# Variáveis: MYSQL_HOST, MYSQL_DATABASE, MYSQL_USER, MYSQL_PWD (senha, lida
# pelo próprio cliente mysql), BACKUP_DIR (padrão /backups),
# BACKUP_RETENCAO_DIAS (padrão 14).
#
# Uso manual (servidor com docker compose):
#   docker compose exec backup bash /scripts/backup.sh
set -euo pipefail

: "${MYSQL_HOST:?defina MYSQL_HOST}"
: "${MYSQL_DATABASE:?defina MYSQL_DATABASE}"
: "${MYSQL_USER:?defina MYSQL_USER}"
: "${MYSQL_PWD:?defina MYSQL_PWD}"
BACKUP_DIR="${BACKUP_DIR:-/backups}"
RETENCAO="${BACKUP_RETENCAO_DIAS:-14}"

mkdir -p "$BACKUP_DIR"
arquivo="$BACKUP_DIR/${MYSQL_DATABASE}-$(date +%Y%m%d-%H%M%S).sql.gz"
temporario="$arquivo.parcial"

echo "[backup] $(date -Iseconds) iniciando: $arquivo"

# --single-transaction: cópia consistente sem travar a aplicação (InnoDB)
mysqldump \
  --host="$MYSQL_HOST" --user="$MYSQL_USER" \
  --single-transaction --quick --routines --triggers --no-tablespaces \
  --default-character-set=utf8mb4 \
  "$MYSQL_DATABASE" | gzip -9 > "$temporario"

# Confere o arquivo antes de considerá-lo válido
gzip -t "$temporario"
if ! zcat "$temporario" | tail -n 1 | grep -q "Dump completed"; then
  echo "[backup] ERRO: o dump não terminou corretamente" >&2
  rm -f "$temporario"
  exit 1
fi

mv "$temporario" "$arquivo"
sha256sum "$arquivo" > "$arquivo.sha256"
echo "[backup] concluído: $(du -h "$arquivo" | cut -f1)"

# Retenção: apaga backups com mais de N dias
find "$BACKUP_DIR" -name "${MYSQL_DATABASE}-*.sql.gz*" -type f -mtime "+$RETENCAO" -print -delete \
  | sed 's/^/[backup] removido (retenção): /'
