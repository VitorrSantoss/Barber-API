-- ─────────────────────────────────────────────────────────────────────────
-- Carga manual dos serviços da barbearia (tb_servicos)
-- Banco: MySQL (schema "barbearia")
--
-- Como rodar:
--   mysql -u root -p barbearia < scripts/seed_servicos.sql
-- ou abra no MySQL Workbench e execute.
--
-- É idempotente: o nome é único (uk_servico_nome), então rodar de novo
-- atualiza preço/descrição/duração em vez de duplicar.
-- Ajuste os valores abaixo à vontade antes de executar.
-- ─────────────────────────────────────────────────────────────────────────
USE barbearia;

INSERT INTO tb_servicos (nome, descricao, preco, duracao_minutos, ativo) VALUES
    ('Corte Masculino',      'Corte na tesoura ou máquina',              40.00, 30, 1),
    ('Barba',                'Barba completa com toalha quente',         30.00, 20, 1),
    ('Corte + Barba',        'Combo de corte masculino e barba',         65.00, 50, 1),
    ('Sobrancelha',          'Design de sobrancelha na navalha',         15.00, 10, 1),
    ('Pezinho',              'Acabamento do contorno do corte',          15.00, 10, 1),
    ('Degradê',              'Corte degradê (fade) com acabamento',      45.00, 40, 1),
    ('Corte Infantil',       'Corte para crianças até 10 anos',          35.00, 30, 1),
    ('Hidratação',           'Hidratação capilar',                       30.00, 20, 1),
    ('Pigmentação de Barba', 'Pigmentação para realçar falhas na barba', 40.00, 30, 1),
    ('Platinado',            'Descoloração e tonalização dos cabelos',  120.00, 120, 1)
ON DUPLICATE KEY UPDATE
    descricao       = VALUES(descricao),
    preco           = VALUES(preco),
    duracao_minutos = VALUES(duracao_minutos),
    ativo           = VALUES(ativo);

-- Conferir o resultado
SELECT id, nome, preco, duracao_minutos, ativo FROM tb_servicos ORDER BY nome;

-- ─────────────────────────────────────────────────────────────────────────
-- Operações avulsas úteis (descomente e ajuste):
-- ─────────────────────────────────────────────────────────────────────────
-- Alterar preço:
--   UPDATE tb_servicos SET preco = 45.00 WHERE nome = 'Corte Masculino';
-- Desativar (some das novas escolhas, mas mantém o histórico):
--   UPDATE tb_servicos SET ativo = 0 WHERE nome = 'Platinado';
-- Reativar:
--   UPDATE tb_servicos SET ativo = 1 WHERE nome = 'Platinado';
-- Excluir (só funciona se nenhum agendamento usa o serviço, por causa da FK):
--   DELETE FROM tb_servicos WHERE nome = 'Pezinho';
