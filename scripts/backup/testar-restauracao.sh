#!/bin/bash
# Prova que o backup funciona: restaura um arquivo (padrão: o mais recente)
# num schema DESCARTÁVEL, confere o conteúdo e apaga o schema. Não toca no
# banco de produção. Rode depois do primeiro backup e uma vez por mês.
#
# Uso (servidor com docker compose):
#   docker compose exec backup bash /scripts/testar-restauracao.sh [arquivo]
set -euo pipefail

: "${MYSQL_HOST:?defina MYSQL_HOST}"
: "${MYSQL_DATABASE:?defina MYSQL_DATABASE}"
: "${MYSQL_USER:?defina MYSQL_USER}"
: "${MYSQL_PWD:?defina MYSQL_PWD}"
BACKUP_DIR="${BACKUP_DIR:-/backups}"
TESTE="barbearia_teste_restauracao"

arquivo="${1:-$(ls -1t "$BACKUP_DIR"/"$MYSQL_DATABASE"-*.sql.gz 2>/dev/null | head -n 1)}"
if [ -z "$arquivo" ] || [ ! -f "$arquivo" ]; then
  echo "Nenhum backup encontrado em $BACKUP_DIR" >&2
  exit 1
fi

if [ -f "$arquivo.sha256" ]; then
  sha256sum -c "$arquivo.sha256" > /dev/null
  echo "[teste] checksum ok"
fi

mysql_() { mysql --host="$MYSQL_HOST" --user="$MYSQL_USER" "$@"; }
contar() { mysql_ -N -e "SELECT COUNT(*) FROM \`$1\`.$2"; }

echo "[teste] restaurando $arquivo em $TESTE"
mysql_ -e "DROP DATABASE IF EXISTS $TESTE; CREATE DATABASE $TESTE CHARACTER SET utf8mb4;"
trap 'mysql_ -e "DROP DATABASE IF EXISTS $TESTE;" || true' EXIT
zcat "$arquivo" | mysql_ "$TESTE"

falhou=0
for tabela in tb_clientes tb_barbeiros tb_servicos tb_agendamentos tb_historico_agendamento flyway_schema_history; do
  restaurado=$(contar "$TESTE" "$tabela")
  atual=$(contar "$MYSQL_DATABASE" "$tabela")
  echo "[teste] $tabela: backup=$restaurado, produção agora=$atual"
done

versao=$(mysql_ -N -e "SELECT MAX(CAST(version AS UNSIGNED)) FROM $TESTE.flyway_schema_history WHERE success = 1")
if [ -z "$versao" ] || [ "$versao" = "NULL" ]; then
  echo "[teste] ERRO: o backup não tem o histórico do Flyway" >&2
  falhou=1
else
  echo "[teste] versão do schema no backup: V$versao"
fi

if [ "$falhou" -ne 0 ]; then
  echo "[teste] FALHOU" >&2
  exit 1
fi
echo "[teste] OK: o backup restaura corretamente (schema de teste apagado)"
