#!/bin/bash
# Processo do container "backup": dorme até BACKUP_HORA (HH:MM, padrão
# 03:30, no fuso TZ) e roda o backup.sh, todo dia. Uma falha é registrada no
# log e não derruba o agendamento.
set -uo pipefail

HORA="${BACKUP_HORA:-03:30}"
echo "[agendador] backups diários às $HORA ($(date +%Z)), retenção de ${BACKUP_RETENCAO_DIAS:-14} dias"

while true; do
  agora=$(date +%s)
  alvo=$(date -d "today $HORA" +%s)
  if [ "$alvo" -le "$agora" ]; then
    alvo=$(date -d "tomorrow $HORA" +%s)
  fi
  echo "[agendador] próximo backup: $(date -d "@$alvo" -Iseconds)"
  sleep $((alvo - agora))

  if ! bash "$(dirname "$0")/backup.sh"; then
    echo "[agendador] ERRO: o backup falhou; verifique o log acima" >&2
  fi
done
