#!/bin/bash
# Roda uma vez, na criação do volume do MySQL (docker-entrypoint-initdb.d).
#
# O MYSQL_USER da aplicação já recebe todas as permissões no schema
# "barbearia" (e só nele). Aqui ele ganha também o schema descartável que o
# teste de restauração de backup usa, para esse teste não precisar de root.
set -euo pipefail

mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" <<SQL
GRANT ALL PRIVILEGES ON \`barbearia_teste_restauracao\`.* TO '${MYSQL_USER}'@'%';
FLUSH PRIVILEGES;
SQL
