-- =====================================================================
-- 07 - ABRIGOS CANDIDATOS, HISTÓRICO DE DESASTRES E FIM DO GPS (fase 3)
-- ---------------------------------------------------------------------
-- O SafeZone deixa de usar a localização em tempo real: as distâncias
-- partem do centro (sede) da cidade do usuário. Este script:
--   1. prepara ABRIGO para receber candidatos (escolas, faculdades e
--      ginásios públicos) que um agente confirma antes de virarem abrigo;
--   2. dá a LOCALIDADE um raio máximo para os abrigos (São Paulo: 10 km
--      da Praça da Sé);
--   3. cria DESASTRE_HISTORICO (Atlas Digital de Desastres, 1991-2025);
--   4. carrega os candidatos do OpenStreetMap;
--   5. carrega o histórico das 6 cidades;
--   6. apaga os pontos de GPS guardados no endereço dos usuários.
--
-- Rode UMA vez, depois de Gestão_risco.sql, 03, 04, 05 e 06.
-- Faça backup antes:
--   mysqldump -u <usuario> -p gestao_riscos > backup_antes_07.sql
--
-- Resultado esperado: 163 abrigos candidatos, 183 registros de histórico
-- e nenhum endereço de usuário com coordenada.
-- =====================================================================
USE gestao_riscos;
SET NAMES utf8mb4; -- o arquivo é UTF-8 (acentos nos nomes)

-- ---------------------------------------------------------------------
-- 1. ABRIGO: situação, tipo e fonte
-- ---------------------------------------------------------------------
-- DDL fica fora de transação: no MySQL, ALTER TABLE confirma sozinho.
-- Candidato ainda não tem capacidade, vagas nem telefone, e o OpenStreetMap
-- nem sempre traz rua, bairro e CEP: as colunas passam a aceitar NULL.
-- Os CHECKs de formato continuam valendo quando há valor.
ALTER TABLE abrigo
    MODIFY capacidade_total INT NULL COMMENT 'Capacidade máxima de pessoas (NULL enquanto candidato)',
    MODIFY vagas_disponiveis INT NULL COMMENT 'Vagas livres no momento (NULL enquanto candidato)',
    MODIFY telefone VARCHAR(15) NULL COMMENT 'Telefone de contato (somente dígitos, com DDD)',
    MODIFY logradouro VARCHAR(150) NULL COMMENT 'Rua/avenida e número',
    MODIFY bairro VARCHAR(100) NULL COMMENT 'Bairro',
    MODIFY cep CHAR(8) NULL COMMENT 'CEP somente com dígitos (8)',
    ADD COLUMN situacao VARCHAR(10) NOT NULL DEFAULT 'ATIVO'
        COMMENT 'CANDIDATO (ainda não confirmado) ou ATIVO (confirmado por agente)' AFTER fk_id_localidade,
    ADD COLUMN tipo VARCHAR(10) NOT NULL DEFAULT 'ABRIGO'
        COMMENT 'ABRIGO, ESCOLA, FACULDADE ou GINASIO' AFTER situacao,
    ADD COLUMN fonte VARCHAR(60) NULL COMMENT 'Origem do registro (NULL = cadastro do SafeZone)' AFTER tipo,
    ADD COLUMN codigo_fonte VARCHAR(30) NULL COMMENT 'Identificador na fonte (ex.: osm:w123)' AFTER fonte,
    ADD CONSTRAINT uq_abrigo_codigo_fonte UNIQUE (codigo_fonte),
    ADD CONSTRAINT ck_abrigo_situacao CHECK (situacao IN ('CANDIDATO', 'ATIVO')),
    ADD CONSTRAINT ck_abrigo_tipo CHECK (tipo IN ('ABRIGO', 'ESCOLA', 'FACULDADE', 'GINASIO')),
    ADD CONSTRAINT ck_abrigo_ativo_completo CHECK (situacao = 'CANDIDATO' OR
        (capacidade_total IS NOT NULL AND vagas_disponiveis IS NOT NULL AND telefone IS NOT NULL));

-- ---------------------------------------------------------------------
-- 2. LOCALIDADE: raio dos abrigos
-- ---------------------------------------------------------------------
ALTER TABLE localidade
    ADD COLUMN raio_abrigos_km DECIMAL(5,1) NULL
        COMMENT 'Só abrigos até esta distância do centro (km); NULL = a cidade inteira' AFTER atendida,
    ADD CONSTRAINT ck_localidade_raio CHECK (raio_abrigos_km IS NULL OR raio_abrigos_km > 0);

-- São Paulo: 10 km da Praça da Sé (decisão de 29/11). Mude aqui se quiser outro raio.
UPDATE localidade SET raio_abrigos_km = 10.0 WHERE codigo_ibge = '3550308';

-- ---------------------------------------------------------------------
-- 3. DESASTRE_HISTORICO (LOCALIDADE 1 : N DESASTRE_HISTORICO)
-- ---------------------------------------------------------------------
CREATE TABLE desastre_historico (
    id_desastre INT NOT NULL AUTO_INCREMENT COMMENT 'Identificador único do registro',
    fk_id_localidade INT NOT NULL COMMENT 'Cidade atingida',
    data_evento DATE NOT NULL COMMENT 'Data do desastre',
    tipo VARCHAR(60) NOT NULL COMMENT 'Tipologia do Atlas (Enxurradas, Movimento de Massa...)',
    mortos INT NOT NULL DEFAULT 0 COMMENT 'Óbitos',
    desabrigados INT NOT NULL DEFAULT 0 COMMENT 'Pessoas que perderam a casa',
    desalojados INT NOT NULL DEFAULT 0 COMMENT 'Pessoas que saíram de casa temporariamente',
    fonte VARCHAR(60) NOT NULL COMMENT 'Origem do registro',
    CONSTRAINT pk_desastre_historico PRIMARY KEY (id_desastre),
    CONSTRAINT ck_desastre_numeros CHECK (mortos >= 0 AND desabrigados >= 0 AND desalojados >= 0),
    CONSTRAINT fk_desastre_localidade FOREIGN KEY (fk_id_localidade)
        REFERENCES localidade (id_localidade) ON UPDATE CASCADE ON DELETE CASCADE,
    INDEX ix_desastre_localidade_data (fk_id_localidade, data_evento)
) ENGINE = InnoDB COMMENT = 'Desastres já registrados nas cidades (Atlas Digital de Desastres)';

START TRANSACTION;


-- ---------------------------------------------------------------------
-- 4. ABRIGOS CANDIDATOS (OpenStreetMap)
-- ---------------------------------------------------------------------
-- Escolas, faculdades e ginásios públicos das 6 cidades. São Paulo: só até
-- 10 km da Praça da Sé, os mais próximos do centro. Entram sem capacidade,
-- vagas e telefone: o agente informa ao confirmar.
CREATE TEMPORARY TABLE candidato_osm (
    codigo_ibge CHAR(7) NOT NULL,
    tipo VARCHAR(10) NOT NULL,
    nome VARCHAR(150) NOT NULL,
    latitude DECIMAL(9,6) NOT NULL,
    longitude DECIMAL(9,6) NOT NULL,
    logradouro VARCHAR(150) NULL,
    bairro VARCHAR(100) NULL,
    cep CHAR(8) NULL,
    codigo_fonte VARCHAR(30) NOT NULL
);
INSERT INTO candidato_osm (codigo_ibge, tipo, nome, latitude, longitude, logradouro, bairro, cep, codigo_fonte) VALUES
    -- São Paulo
    ('3550308', 'GINASIO', 'CE Rubens Pecce Lordello', -23.570263, -46.622847, 'Avenida Lins de Vasconcelos, 804', 'Cambuci', '01515000', 'osm:n5300923526'),
    ('3550308', 'GINASIO', 'Centro Esportivo Ipiranga', -23.580232, -46.605375, NULL, NULL, '04205050', 'osm:w230969957'),
    ('3550308', 'GINASIO', 'Centro Esportivo Tietê', -23.520663, -46.631300, 'Avenida Santos Dumont, 843', 'Bom Retiro', NULL, 'osm:n5257501089'),
    ('3550308', 'GINASIO', 'Clube da Cidade Ibirapuera', -23.598297, -46.653052, 'Rua Pedro de Toledo, 1651', NULL, NULL, 'osm:w125450913'),
    ('3550308', 'ESCOLA', 'E.E. Alexandre de Gusmão', -23.588529, -46.604602, 'Rua Cisplatina, 298', 'Ipiranga', '04211040', 'osm:w437522056'),
    ('3550308', 'ESCOLA', 'E.E. Amadeu Amaral', -23.541453, -46.595156, 'Largo São José do Belém, 66', 'Belém', '03057040', 'osm:w986921628'),
    ('3550308', 'ESCOLA', 'E.E. Brasílio Machado', -23.594108, -46.634367, 'Rua Afonso Celso, 311', 'Vila Mariana', NULL, 'osm:w277083168'),
    ('3550308', 'ESCOLA', 'E.E. Eduardo Prado', -23.537588, -46.612761, 'Rua Almirante Barroso, 225', NULL, '03025000', 'osm:n4890170423'),
    ('3550308', 'ESCOLA', 'E.E. Frei Paulo Luig', -23.525240, -46.610800, 'Avenida Carlos de Campos, 841', 'Pari', '03028001', 'osm:r15922444'),
    ('3550308', 'ESCOLA', 'E.E. Godofredo Furtado', -23.559378, -46.678590, 'Rua João Moura, 727', NULL, '05412001', 'osm:n4855837148'),
    ('3550308', 'ESCOLA', 'E.E. Gomes Cardim', -23.577319, -46.625047, NULL, NULL, NULL, 'osm:n9885218646'),
    ('3550308', 'ESCOLA', 'E.E. Lazar Segall', -23.595369, -46.634186, 'Rua Doutor Tirso Martins, 211', 'Vila Mariana', '04120050', 'osm:w1207297822'),
    ('3550308', 'ESCOLA', 'E.E. Maestro Fabiano Lozano', -23.585585, -46.641182, 'Rua Humberto I, 633', NULL, NULL, 'osm:w274859598'),
    ('3550308', 'ESCOLA', 'E.E. Orestes Guimarães', -23.532756, -46.624194, 'Rua Canindé, 153', 'Canindé', '03033000', 'osm:w391656617'),
    ('3550308', 'ESCOLA', 'E.E. Presidente Roosevelt', -23.561881, -46.635504, 'Rua São Joaquim, 320', 'Liberdade', '01508000', 'osm:w1150554872'),
    ('3550308', 'ESCOLA', 'E.E. Professor Fidelino de Figueiredo', -23.539273, -46.653225, 'Rua Imaculada Conceição, 71', NULL, '01226020', 'osm:w1304329611'),
    ('3550308', 'ESCOLA', 'E.E. Professora Anésia Sincora', -23.516107, -46.604998, 'Rua José Bernardo Pinto, 758', 'Vila Guilherme', '02055001', 'osm:w451191239'),
    ('3550308', 'ESCOLA', 'EMEF Brigadeiro Faria Lima', -23.576805, -46.629821, 'Rua Ametista, 50', 'Aclimação', '04109010', 'osm:w431417048'),
    ('3550308', 'ESCOLA', 'EMEF Celso Leite Ribeiro Filho', -23.557259, -46.641720, 'Rua Humaitá', 'Bela Vista', '01321010', 'osm:w366258125'),
    ('3550308', 'ESCOLA', 'EMEF Doutor Fábio da Silva Prado', -23.551154, -46.598810, 'Rua Taquari, 459', NULL, '03166000', 'osm:n12512436464'),
    ('3550308', 'ESCOLA', 'EMEF Duque de Caxias', -23.554802, -46.628939, 'Praça Doutor Mário Margarido, 35', 'Liberdade', '01514020', 'osm:w1197883964'),
    ('3550308', 'ESCOLA', 'EMEF Infante Dom Henrique', -23.523698, -46.620691, 'Rua Comendador Nestor Pereira, 285', 'Canindé', '03034070', 'osm:w929957851'),
    ('3550308', 'ESCOLA', 'EMEF Marechal Deodoro', -23.526294, -46.643432, 'Rua dos Italianos, 405', 'Bom Retiro', '01131000', 'osm:r20433387'),
    ('3550308', 'ESCOLA', 'EMEF Padre Manoel de Paiva', -23.588237, -46.621216, 'Rua Professor Serafim Orlandi, 254', 'Jardim Vila Mariana', '04115090', 'osm:w427403733'),
    ('3550308', 'ESCOLA', 'EMEF Paulo Nogueira Filho', -23.512463, -46.650442, 'Rua Brazeliza Alves de Carvalho, 356', 'Vila Baruel', '02510030', 'osm:w1154898109'),
    ('3550308', 'ESCOLA', 'EMEFM Professora Derville Allegretti', -23.514016, -46.627366, 'Rua Voluntários da Pátria, 777', NULL, '02011000', 'osm:w881400649'),
    ('3550308', 'ESCOLA', 'EMEFM Vereador Antônio Sampaio', -23.514166, -46.626773, 'Rua Voluntários da Pátria, 663', NULL, '02011000', 'osm:w618151921'),
    ('3550308', 'FACULDADE', 'ETEC Getúlio Vargas', -23.589268, -46.612296, 'Rua Moreira e Costa, 243', 'Ipiranga', '04266010', 'osm:w245617429'),
    ('3550308', 'FACULDADE', 'ETEC Parque Belém', -23.534849, -46.585612, 'Rua Ulisses Cruz, 85', 'Belém', NULL, 'osm:w464389064'),
    ('3550308', 'FACULDADE', 'ETEC Parque da Juventude', -23.508731, -46.623378, 'Avenida Cruzeiro do Sul, 2630', 'Santana', '02030100', 'osm:w719092110'),
    ('3550308', 'FACULDADE', 'ETEC Santa Ifigênia', -23.538211, -46.637030, 'Rua General Couto de Magalhães, 145', 'Santa Ifigênia', '01208030', 'osm:n5221741617'),
    ('3550308', 'ESCOLA', 'Escola Estadual Armando Araújo', -23.556460, -46.597427, 'Rua Juvenal Parada, 264', 'Mooca', '03167060', 'osm:w434953238'),
    ('3550308', 'ESCOLA', 'Escola Estadual Caetano de Campos', -23.549580, -46.647341, NULL, NULL, NULL, 'osm:w1236937518'),
    ('3550308', 'ESCOLA', 'Escola Estadual Canuto do Val', -23.520270, -46.656893, 'Avenida Doutor Abraão Ribeiro, 526', 'Barra Funda', '01133020', 'osm:w683797638'),
    ('3550308', 'ESCOLA', 'Escola Estadual Conselheiro Antônio Prado', -23.531790, -46.652712, 'Rua Vitorino Carmilo, 621', 'Barra Funda', '01153000', 'osm:w722014596'),
    ('3550308', 'ESCOLA', 'Escola Estadual Domingos Faustino Sarmiento', -23.542464, -46.605584, 'Rua 21 de Abril, 970', 'Brás', '03047000', 'osm:r13194984'),
    ('3550308', 'ESCOLA', 'Escola Estadual Doutor Alarico Silveira', -23.528134, -46.655441, 'Rua Conselheiro Brotero, 100', 'Barra Funda', '01154000', 'osm:w721776247'),
    ('3550308', 'ESCOLA', 'Escola Estadual Doutor Antônio de Queiroz Telles', -23.551282, -46.584585, 'Rua Itaqueri, 372', 'Alto da Mooca', '03178000', 'osm:w489898102'),
    ('3550308', 'ESCOLA', 'Escola Estadual Doutor Murtinho Nobre', -23.573646, -46.611880, 'Rua Ouvidor Portugal, 789', 'Vila Monumento', '01551000', 'osm:w929818817'),
    ('3550308', 'ESCOLA', 'Escola Estadual Guerino Raso', -23.547135, -46.590184, 'Rua Serra da Bocaina, 126', NULL, '03174000', 'osm:w986459655'),
    ('3550308', 'ESCOLA', 'Escola Estadual João Kopke', -23.532418, -46.641987, 'Alameda Cleveland, 321', 'Campos Elíseos', '01218000', 'osm:w421359478'),
    ('3550308', 'ESCOLA', 'Escola Estadual Júlio de Mesquita Filho', -23.575124, -46.604658, 'Rua Agostinho Gomes, 601', NULL, '04206000', 'osm:w245875844'),
    ('3550308', 'ESCOLA', 'Escola Estadual Major Arcy', -23.578521, -46.635867, 'Rua Doutor José de Queirós Aranha, 451', 'Vila Mariana', '04106060', 'osm:w469262799'),
    ('3550308', 'ESCOLA', 'Escola Estadual Martins, Miragaia, Drausio e Camargo', -23.560134, -46.590373, 'Rua Cuiabá, 667', NULL, '03183001', 'osm:w434952851'),
    ('3550308', 'ESCOLA', 'Escola Estadual Oswaldo Cruz', -23.554843, -46.603925, 'Rua da Mooca, 2183', 'Mooca', '03103003', 'osm:w434952517'),
    ('3550308', 'ESCOLA', 'Escola Estadual Pandiá Calógeras', -23.563728, -46.596402, 'Avenida Paes de Barros, 1025', 'Mooca', '03115020', 'osm:w170987464'),
    ('3550308', 'ESCOLA', 'Escola Estadual Pedro II', -23.530543, -46.663202, 'Rua Marta, 33', 'Barra Funda', '01155010', 'osm:w745502148'),
    ('3550308', 'ESCOLA', 'Escola Estadual Professora Marina Cintra', -23.549918, -46.653198, 'Rua da Consolação, 1289', NULL, '01301100', 'osm:w420434868'),
    ('3550308', 'ESCOLA', 'Escola Estadual Rodrigues Alves', -23.570181, -46.646531, 'Avenida Paulista, 227', NULL, '01311000', 'osm:w1453919971'),
    ('3550308', 'ESCOLA', 'Escola Estadual Romão Puiggari', -23.545498, -46.620003, 'Avenida Rangel Pestana, 1482', 'Brás', '03002000', 'osm:r12918230'),
    ('3550308', 'ESCOLA', 'Escola Estadual São Paulo', -23.547291, -46.627664, 'Rua da Figueira, 500', 'Brás', '03003000', 'osm:r5850564'),
    ('3550308', 'FACULDADE', 'Escola Técnica Carlos de Campos', -23.538384, -46.621787, 'Rua Monsenhor de Andrade, 798', 'Brás', '03009100', 'osm:w484261365'),
    ('3550308', 'FACULDADE', 'Escola Técnica Estadual Professor Camargo Aranha', -23.553258, -46.597958, 'Rua Marcial, 25', 'Mooca', '03169040', 'osm:w170986654'),
    ('3550308', 'FACULDADE', 'Etec Doutora Maria Augusta Saraiva', -23.530980, -46.648139, 'Rua Guaianases, 1385', 'Campos Elíseos', '01202000', 'osm:r15060775'),
    ('3550308', 'GINASIO', 'Ginásio Estadual Geraldo José de Almeida', -23.577940, -46.656134, 'Rua Manuel da Nóbrega, 1361', 'Ibirapuera', '04001140', 'osm:w33798359'),
    ('3550308', 'GINASIO', 'Ginásio Medice - Coronel Nilson Toledo', -23.581276, -46.654875, 'Rua Abílio Soares, 1589', NULL, NULL, 'osm:w521409329'),
    ('3550308', 'GINASIO', 'Ginásio Poliesportivo Adhemar Ferreira da Silva', -23.523243, -46.623897, NULL, NULL, NULL, 'osm:w1057879078'),
    ('3550308', 'FACULDADE', 'Instituto Federal de São Paulo - Câmpus São Paulo', -23.524148, -46.623066, 'Rua Pedro Vicente, 625', 'Canindé', '01109010', 'osm:w40717137'),
    ('3550308', 'FACULDADE', 'Universidade Estadual Paulista Júlio de Mesquita Filho', -23.547887, -46.640925, 'Rua Quirino de Andrade, 215', 'Centro', '01049010', 'osm:n4211032428'),
    -- Guarujá
    ('3518701', 'GINASIO', 'Centro Esportivo Don Domênico', -23.970154, -46.190467, NULL, NULL, NULL, 'osm:n11820209815'),
    ('3518701', 'ESCOLA', 'E. E. Dr. Hugo Santos Silva', -24.006942, -46.271752, NULL, NULL, NULL, 'osm:w371982130'),
    ('3518701', 'ESCOLA', 'E. E. Ignacio Miguel Estefno', -23.978079, -46.213514, 'Rua Desembargador Plinio de Carvalho Pinto, 695', 'João Batista Julião', NULL, 'osm:n8714135315'),
    ('3518701', 'ESCOLA', 'E. E. Professora Raquel de Castro Ferreira', -23.994094, -46.254960, 'Avenida Leomil, 131', 'Centro', '11410160', 'osm:w940912601'),
    ('3518701', 'ESCOLA', 'E. E. Ver. Francisco Alfredo', -23.975081, -46.255282, NULL, NULL, NULL, 'osm:w646137891'),
    ('3518701', 'ESCOLA', 'E. M. Angelina Daige', -23.941794, -46.282593, NULL, NULL, NULL, 'osm:n6533252183'),
    ('3518701', 'ESCOLA', 'E.E. Vicente de Carvalho', -23.994819, -46.256341, 'Avenida Puglisi, 188', NULL, NULL, 'osm:r21254199'),
    ('3518701', 'ESCOLA', 'E.M. Giusfredo Santini', -23.962425, -46.251694, NULL, 'Morrinhos', NULL, 'osm:w569144696'),
    ('3518701', 'ESCOLA', 'E.M. Herbert Henry Dow', -23.976976, -46.223777, 'Rua Uruguai, 950', 'Balneário Guarujá', '11442020', 'osm:w1116143882'),
    ('3518701', 'ESCOLA', 'E.M. Prof. Guilherme Furlani Junior', -23.962685, -46.251498, 'Travessa Duzentos e Cinquenta e Três', 'Morrinhos', '11495135', 'osm:w569144323'),
    ('3518701', 'ESCOLA', 'E.M. Profª Jacirema dos Santos Fontes', -23.965812, -46.257055, 'Travessa Daniel Matos da Silva, 63', 'Morrinhos', '11495040', 'osm:n5474356453'),
    ('3518701', 'ESCOLA', 'E.M. Profª Maria Aparecida de Araújo', -23.962590, -46.252071, 'Rua São João Batista, 330', 'Morrinhos', '11495025', 'osm:w567137621'),
    ('3518701', 'ESCOLA', 'E.M. Sérgio Pereira Rodrigues', -23.971342, -46.223424, 'Avenida Atlântica', 'Balneário Cidade Atlântica', '11442070', 'osm:w934445674'),
    ('3518701', 'ESCOLA', 'EM Augusto Antunes Correa', -23.958657, -46.279581, NULL, NULL, NULL, 'osm:w1290352848'),
    ('3518701', 'ESCOLA', 'Escola Estadual Doutor Roberto Amaury Galliera', -23.964521, -46.256893, 'Rua Antônio Domingues de Oliviera', 'Morrinhos', '11436010', 'osm:w564470222'),
    ('3518701', 'ESCOLA', 'Escola Estadual Prefeito Domingos de Souza', -23.988719, -46.276994, 'Rua Luiz Vaz de Camões, 190', NULL, NULL, 'osm:n13234894916'),
    ('3518701', 'ESCOLA', 'Escola Municipal Maria Aparecida Ramos Camargo', -23.962755, -46.243906, NULL, 'Morrinhos', NULL, 'osm:w566209980'),
    ('3518701', 'ESCOLA', 'Escola Municipal Prof. Guilherme Furlani Junior 2', -23.961158, -46.252022, 'Rua Antônio Barracal', 'Morrinhos', NULL, 'osm:w636371602'),
    ('3518701', 'FACULDADE', 'Etec Alberto Santos Dumont', -23.993731, -46.273602, 'Rua Doutor Carlos Nehryng, 165', 'Jardim Helena Maria', '11431090', 'osm:w686162603'),
    ('3518701', 'GINASIO', 'Ginasio Tejereba', -23.990246, -46.246873, NULL, NULL, NULL, 'osm:w969845494'),
    ('3518701', 'GINASIO', 'Ginásio Municipal Guaibê', -23.986846, -46.264255, 'Avenida Santos Dumont', NULL, NULL, 'osm:w51834621'),
    -- São Sebastião
    ('3550704', 'ESCOLA', 'Escola Estadual Plínio Gonçalves de Oliveira Santos', -23.760976, -45.730734, 'Rua Pedro Esboriol, 620', 'Juquehy', '11623271', 'osm:w1116532420'),
    ('3550704', 'ESCOLA', 'Escola Estadual Professora Josepha de Sant''Ana Neves', -23.808511, -45.413038, 'Avenida Professor Doutor José Machado Rosa, 120', 'Topolândia', '11610175', 'osm:w1117686797'),
    ('3550704', 'ESCOLA', 'Escola Estadual Professora Maria José da Penha Frugoli', -23.725657, -45.422350, 'Avenida Emílio Granato, 5513', 'Enseada', '11602170', 'osm:w1117713857'),
    ('3550704', 'ESCOLA', 'Escola Estadual Professora Nair Ferreira Neves', -23.759549, -45.411859, 'Avenida Manoel Teixeira, 766', 'São Francisco da Praia', '11629520', 'osm:w1057430234'),
    ('3550704', 'ESCOLA', 'Escola Estadual Walkir Vergani', -23.785958, -45.623730, 'Praça Elpídio Romão Teixeira, 202', 'Boiçucanga', '11618077', 'osm:w733632316'),
    ('3550704', 'ESCOLA', 'Escola Municipal Henrique Botelho', -23.798664, -45.408945, 'Rua Rita Orselli, 161', 'Vila Amélia', '11601009', 'osm:w888766749'),
    ('3550704', 'ESCOLA', 'Escola Municipal Henrique Tavares de Jesus', -23.771998, -45.691317, 'Avenida Adelino Tavares, 301', 'Barra do Sahy', '11622100', 'osm:w888934504'),
    ('3550704', 'ESCOLA', 'Escola Municipal Maria Alice Rangel', -23.733141, -45.451847, 'Rua Valdomiro Peixoto de Oliveira, 53', 'Jaraguá', '11600227', 'osm:w1121476086'),
    ('3550704', 'ESCOLA', 'Escola Municipal Professor Antônio Luiz Monteiro', -23.777382, -45.612932, 'Estrada do Cascalho, 1408', 'Boiçucanga', '11612779', 'osm:w891384732'),
    ('3550704', 'ESCOLA', 'Escola Municipal Professora Cynthia Cliquet Luciano', -23.722422, -45.429121, 'Rua Castro Alves, 377', 'Enseada', '11601009', 'osm:w1017915435'),
    ('3550704', 'ESCOLA', 'Escola Municipal Professora Dulce César Tavares', -23.790159, -45.566070, 'Avenida Doutor Francisco Loup, 1140', 'Maresias', '11628115', 'osm:w1122419022'),
    ('3550704', 'ESCOLA', 'Escola Municipal Professora Edileusa Brasil Soares de Souza', -23.782629, -45.564828, 'Rua Projetada, 33', 'Maresias', '11628569', 'osm:w313830451'),
    ('3550704', 'ESCOLA', 'Escola Municipal Professora Guiomar Aparecida da Conceição', -23.776751, -45.613029, 'Rua Tropicanga, 99', 'Boiçucanga', '11612779', 'osm:w891394860'),
    ('3550704', 'ESCOLA', 'Escola Municipal Professora Iraydes Lobo Vianna do Rego', -23.812625, -45.414930, 'Avenida Professor José Machado Rosa, 1001', 'Itaitinga', '11611139', 'osm:w888625236'),
    ('3550704', 'ESCOLA', 'Escola Municipal Professora Joana Alves dos Reis', -23.717360, -45.436107, 'Rua do Parque, 30', 'Canto do Mar', '11612779', 'osm:w891395468'),
    ('3550704', 'ESCOLA', 'Escola Municipal Professora Nair Ribeiro de Almeida', -23.760751, -45.729792, 'Rua Maria Madalena Faustino, 870', 'Juquehy', '11623268', 'osm:w1116533547'),
    ('3550704', 'ESCOLA', 'Escola Municipal Professora Verena de Oliveira Dória', -23.807724, -45.416964, 'Rua Onofre Santos, 720', 'Topolândia', '11601009', 'osm:w888694452'),
    ('3550704', 'ESCOLA', 'Escola Municipal de Camburi', -23.775417, -45.652667, 'Rua Olímpio Faustino, 155', 'Camburi', '11619428', 'osm:w888734887'),
    ('3550704', 'ESCOLA', 'Escola Municipal de Educação Infantil Adriana Vasques Fernandes', -23.811025, -45.413349, 'Rua Antônio Pereira da Silva', NULL, NULL, 'osm:w891392840'),
    ('3550704', 'ESCOLA', 'Escola Municipal de Educação Infantil Baraqueçaba', -23.825909, -45.429282, 'Alameda dos Eucalptos', 'Barequeçaba', '11612773', 'osm:w889038764'),
    ('3550704', 'ESCOLA', 'Escola Municipal de Educação Infantil Cavalinho de Paú', -23.763031, -45.628352, 'Rua das Tijucas, 1001', 'Sertão do Camburi', '11619100', 'osm:w891393794'),
    ('3550704', 'ESCOLA', 'Escola Municipal de Educação Infantil Iraydes Lobo Viana do Rego', -23.777383, -45.405098, 'Alameda Santana, 360', 'Pontal da Cruz', '11601009', 'osm:w888621993'),
    ('3550704', 'ESCOLA', 'Escola Municipal de Educação Infantil Professor Manoel Ferreira Matos', -23.766335, -45.729312, 'Rua Benedito Izidoro de Moraes, 671', 'Juquehy', '11612779', 'osm:w551718654'),
    ('3550704', 'ESCOLA', 'Escola Municipal de Ensino Infantil Canto do Mar', -23.716712, -45.434155, 'Rua Nais, 201', 'Canto do Mar', '11601069', 'osm:w891391465'),
    ('3550704', 'GINASIO', 'Ginásio José de Souza - Gringão', -23.818213, -45.409161, 'Rua Vereador Antônio Borges', 'Varadouro', NULL, 'osm:w1117492016'),
    ('3550704', 'GINASIO', 'Ginásio de Esportes Álvaro Sebastião Moura - Neno', -23.799342, -45.399865, 'Rua Auta Pinder', NULL, NULL, 'osm:w1117612406'),
    -- Petrópolis
    ('3303906', 'FACULDADE', 'CEFET/RJ Campus Petrópolis', -22.511736, -43.178361, 'Rua do Imperador, 971', 'Centro', '25620003', 'osm:n2796384352'),
    ('3303906', 'ESCOLA', 'CIEP 038 - Santos Dumont', -22.548310, -43.209411, NULL, NULL, NULL, 'osm:w1008685204'),
    ('3303906', 'ESCOLA', 'CIEP 474 - Maestro Guerra-Peixe', -22.482237, -43.153808, NULL, NULL, NULL, 'osm:w1000916905'),
    ('3303906', 'ESCOLA', 'Colégio Estadual Dom Pedro II', -22.508516, -43.173820, NULL, NULL, NULL, 'osm:w577841913'),
    ('3303906', 'ESCOLA', 'Colégio Estadual Princesa Isabel', -22.532538, -43.210982, 'Rua General Rondon', 'Quitandinha', '25650027', 'osm:w624278098'),
    ('3303906', 'ESCOLA', 'Escola Municipal Abelardo de Lamare', -22.507186, -43.136654, NULL, 'Caxambu', NULL, 'osm:w1032088838'),
    ('3303906', 'ESCOLA', 'Escola Municipal Bataillard', -22.489940, -43.198256, NULL, NULL, NULL, 'osm:w1002135866'),
    ('3303906', 'ESCOLA', 'Escola Municipal Doutor Rubens de Castro Bomtempo', -22.532588, -43.178291, 'Rua Permínio Schmid', 'Vila Felipe', '25635370', 'osm:w1011844864'),
    ('3303906', 'ESCOLA', 'Escola Municipal Geraldo Ventura Dias', -22.539533, -43.179843, 'Estrada Velha da Estrela', 'Alto da Serra', '25635114', 'osm:w955453068'),
    ('3303906', 'ESCOLA', 'Escola Municipal Germano Valente', -22.515180, -43.171616, 'Rua Vereador Arnaldo de Azevedo', 'Alto da Serra', '25625040', 'osm:w998006540'),
    ('3303906', 'ESCOLA', 'Escola Municipal Johann Noel', -22.511478, -43.200483, 'Rua Bingen', NULL, NULL, 'osm:w624154149'),
    ('3303906', 'ESCOLA', 'Escola Municipal Nossa Senhora da Glória', -22.525813, -43.161261, NULL, NULL, NULL, 'osm:w1006767247'),
    ('3303906', 'ESCOLA', 'Escola Municipal Paulo Freire', -22.513237, -43.172338, 'Rua Buarque de Macedo, 53', 'Morin', '25625073', 'osm:w1032080830'),
    ('3303906', 'ESCOLA', 'Escola Municipal Pedro Amado', -22.553080, -43.184534, 'Estrada Velha da Estrela', NULL, NULL, 'osm:w955453073'),
    ('3303906', 'ESCOLA', 'Escola Municipal Prefeito Jamil Sabrá', -22.527656, -43.195827, 'Rua Coronel Veiga, 1130', 'Valparaíso', '25655154', 'osm:w997817673'),
    ('3303906', 'ESCOLA', 'Escola Municipal Professor Flávio Maciel', -22.525243, -43.221493, NULL, NULL, NULL, 'osm:w1008756252'),
    ('3303906', 'ESCOLA', 'Escola Municipal Professor Josemar Contage', -22.442110, -43.138429, NULL, NULL, NULL, 'osm:n10911699789'),
    ('3303906', 'ESCOLA', 'Escola Municipal Professor Nilton São Thiago', -22.418495, -43.131865, NULL, 'Nogueira', NULL, 'osm:w1032350857'),
    ('3303906', 'ESCOLA', 'Escola Municipal Professora Maria Campos da Silva', -22.509033, -43.166768, 'Rua Buenos Aires, 108', 'Centro', '25610141', 'osm:w999046757'),
    ('3303906', 'ESCOLA', 'Escola Municipal Professora Maria da Glória Queiroz de Vasconcellos', -22.550039, -43.217682, 'Rua Ângelo João Brand', 'Independência', '25645240', 'osm:w1008692623'),
    ('3303906', 'ESCOLA', 'Escola Municipal Robert Kennedy', -22.527661, -43.188431, NULL, NULL, NULL, 'osm:w1034012910'),
    ('3303906', 'ESCOLA', 'Escola Municipal Rosemira de Oliveira Cavalcanti', -22.486040, -43.150289, NULL, NULL, NULL, 'osm:w996500389'),
    ('3303906', 'ESCOLA', 'Escola Municipal Salvador Kling', -22.499362, -43.199583, 'Rua Mosela', NULL, NULL, 'osm:w681413477'),
    ('3303906', 'ESCOLA', 'Escola Municipal Senador Mário Martins', -22.505338, -43.154126, NULL, NULL, NULL, 'osm:w830817760'),
    ('3303906', 'ESCOLA', 'Escola Municipal Vereador José Fernandes da Silva', -22.526996, -43.171852, 'Rua Teresa', NULL, NULL, 'osm:w996896348'),
    ('3303906', 'ESCOLA', 'Escola Municipalizada Hercília Henriques Moret', -22.443835, -43.142006, NULL, NULL, NULL, 'osm:w1001864896'),
    ('3303906', 'FACULDADE', 'Universidade Federal Fluminense', -22.532338, -43.207673, 'Rua Domingos Silvério', NULL, NULL, 'osm:w995946093'),
    -- Nova Friburgo
    ('3303401', 'ESCOLA', 'C.E. Dr Feliciano Costa', -22.229821, -42.520761, 'Rua Adriano Afonso Neto, 30', 'Conselheiro Paulino', '28635470', 'osm:w549216227'),
    ('3303401', 'ESCOLA', 'CE Professor Carlos Cortes', -22.292336, -42.517659, NULL, NULL, NULL, 'osm:n14265716386'),
    ('3303401', 'ESCOLA', 'CE Raphael Luiz de Siqueira Jaccoud', -22.296971, -42.398667, NULL, NULL, NULL, 'osm:n13831531234'),
    ('3303401', 'FACULDADE', 'CEFET', -22.245998, -42.523283, NULL, NULL, NULL, 'osm:w473677030'),
    ('3303401', 'ESCOLA', 'CIEP', -22.307258, -42.543129, NULL, 'Olaria', NULL, 'osm:w555570519'),
    ('3303401', 'ESCOLA', 'Colégio Estadual Canadá', -22.301371, -42.542034, 'Rua Jardel Hottz', 'Parque São Clemente', '28625180', 'osm:w691553786'),
    ('3303401', 'ESCOLA', 'Colégio Estadual Carlos Maria Marchon', -22.348572, -42.325938, NULL, NULL, NULL, 'osm:w560590853'),
    ('3303401', 'ESCOLA', 'Colégio Estadual Emilia Roschemant', -22.194054, -42.512626, NULL, NULL, NULL, 'osm:w683463924'),
    ('3303401', 'ESCOLA', 'E.M Claudir Antônio de Lima', -22.292025, -42.516363, NULL, NULL, NULL, 'osm:w1566687528'),
    ('3303401', 'ESCOLA', 'Escola Estadual Júlio Salusse', -22.262411, -42.525833, 'Rua Izelino Maduro', 'Chácara do Paraiso', NULL, 'osm:n3761828538'),
    ('3303401', 'ESCOLA', 'Escola Municipal Cipriano Mendes da Veiga', -22.282616, -42.687138, NULL, NULL, NULL, 'osm:n11870011552'),
    ('3303401', 'ESCOLA', 'Escola Municipal Décio Moneiro Soares', -22.231685, -42.519012, 'Avenida Nossa Senhora do Amparo, 4714', 'Conselheiro Paulino', '28600000', 'osm:w569137547'),
    ('3303401', 'ESCOLA', 'Escola Municipal JINDEL', -22.234833, -42.518654, 'Rua Concórdia, 60', 'Prado', NULL, 'osm:w569137551'),
    ('3303401', 'ESCOLA', 'Escola Municipal Miguel Bitencourt', -22.320242, -42.547202, 'Rua Barão de Lucena', 'Cônego', NULL, 'osm:w1280216210'),
    ('3303401', 'ESCOLA', 'Escola Municipal Rui Barbosa', -22.234675, -42.519806, 'Rodovia Presidente João Goulart, 3650', 'Prado', '28635000', 'osm:w569123886'),
    ('3303401', 'ESCOLA', 'Escola Municipal São Pedro da Serra', -22.317900, -42.330659, 'Rua Rodrigues Alves', NULL, NULL, 'osm:n5464825225'),
    -- Teresópolis
    ('3305802', 'ESCOLA', 'Colégio Estadual Edmundo Bittencourt', -22.411720, -42.969307, 'Avenida Lúcio Meira', NULL, NULL, 'osm:w547643639'),
    ('3305802', 'ESCOLA', 'Colégio Estadual Euclydes da Cunha', -22.441459, -42.978694, NULL, NULL, NULL, 'osm:w547643638'),
    ('3305802', 'ESCOLA', 'Colégio Estadual Lions Club', -22.433280, -42.945206, 'Rua General Augusto Sevilha', NULL, NULL, 'osm:w1156843645'),
    ('3305802', 'ESCOLA', 'Escola Municipal Acliméa', -22.426316, -42.966242, NULL, NULL, NULL, 'osm:n5349098274'),
    ('3305802', 'ESCOLA', 'Escola Municipal Cel Antônio Santiago', -22.421697, -42.979974, 'Rua Coronel Antônio Santiago', NULL, NULL, 'osm:n5766501200'),
    ('3305802', 'ESCOLA', 'Escola Municipal Elza de Oliverira Tricano', -22.406846, -42.973167, 'Travessa Arlindo Carreiro', 'Paineiras', '25953730', 'osm:n6617906021'),
    ('3305802', 'ESCOLA', 'Escola Municipal Estado de Israel', -22.371717, -42.979437, 'Rua Gustavo Perret', 'Jardim Salaco', NULL, 'osm:w822279258'),
    ('3305802', 'ESCOLA', 'Escola Municipal Ginda Bloch', -22.434797, -42.979278, 'Praça Nilo Peçanha', NULL, NULL, 'osm:w208791324'),
    ('3305802', 'ESCOLA', 'Escola Municipal Hermínia Josetti', -22.419991, -42.954696, NULL, NULL, NULL, 'osm:w547629676'),
    ('3305802', 'ESCOLA', 'Escola Municipal Mariazinha Jannotti', -22.433763, -42.970772, NULL, NULL, NULL, 'osm:n2334794577'),
    ('3305802', 'ESCOLA', 'Escola Municipal Paulino Custódio de Rezende', -22.403527, -42.880467, NULL, NULL, NULL, 'osm:w1056707544'),
    ('3305802', 'ESCOLA', 'Escola Municipal Professor Paes de Barros', -22.408520, -42.970559, 'Rua Fernando Martins', NULL, NULL, 'osm:n6617914568'),
    ('3305802', 'ESCOLA', 'Escola Municipal Sakurá', -22.412355, -42.955653, 'Praça José Augusto Vieira', NULL, NULL, 'osm:w547628597'),
    ('3305802', 'GINASIO', 'Ginásio Poliesportivo Pedro Jahara (Pedrão)', -22.416165, -42.971285, NULL, NULL, NULL, 'osm:w167703832');

INSERT INTO abrigo (nome, logradouro, bairro, cep, latitude, longitude,
                    fk_id_localidade, situacao, tipo, fonte, codigo_fonte)
SELECT c.nome, c.logradouro, c.bairro, c.cep, c.latitude, c.longitude,
       l.id_localidade, 'CANDIDATO', c.tipo, 'OpenStreetMap', c.codigo_fonte
FROM candidato_osm c
JOIN localidade l ON l.codigo_ibge = c.codigo_ibge
WHERE NOT EXISTS (SELECT 1 FROM abrigo a WHERE a.codigo_fonte = c.codigo_fonte);

DROP TEMPORARY TABLE candidato_osm;

-- ---------------------------------------------------------------------
-- 5. HISTÓRICO DE DESASTRES (Atlas Digital de Desastres no Brasil)
-- ---------------------------------------------------------------------
-- Registros de 1991 a 2025 das 6 cidades, sem estiagem, seca, incêndio,
-- doenças e infestações. Fonte: BD_Atlas_1991_2025_v1.1 (MIDR).
CREATE TEMPORARY TABLE desastre_atlas (
    codigo_ibge CHAR(7) NOT NULL,
    data_evento DATE NOT NULL,
    tipo VARCHAR(60) NOT NULL,
    mortos INT NOT NULL,
    desabrigados INT NOT NULL,
    desalojados INT NOT NULL
);
INSERT INTO desastre_atlas (codigo_ibge, data_evento, tipo, mortos, desabrigados, desalojados) VALUES
    -- São Paulo
    ('3550308', '1993-02-20', 'Enxurradas', 0, 0, 12),
    ('3550308', '1994-02-07', 'Enxurradas', 4, 200, 0),
    ('3550308', '1994-12-08', 'Enxurradas', 0, 260, 0),
    ('3550308', '1995-02-01', 'Enxurradas', 0, 400, 30),
    ('3550308', '1996-01-09', 'Enxurradas', 4, 334, 0),
    ('3550308', '1998-10-10', 'Enxurradas', 0, 1500, 700),
    ('3550308', '1999-02-06', 'Enxurradas', 0, 1100, 0),
    ('3550308', '2000-01-02', 'Enxurradas', 1, 0, 0),
    ('3550308', '2000-02-29', 'Movimento de Massa', 0, 0, 10),
    ('3550308', '2001-01-30', 'Enxurradas', 1, 0, 0),
    ('3550308', '2002-02-13', 'Enxurradas', 0, 0, 0),
    ('3550308', '2003-02-06', 'Inundações', 0, 0, 2),
    ('3550308', '2003-03-03', 'Enxurradas', 0, 0, 2),
    ('3550308', '2004-12-05', 'Inundações', 0, 0, 1),
    ('3550308', '2005-01-20', 'Movimento de Massa', 0, 0, 1),
    ('3550308', '2005-12-02', 'Alagamentos', 0, 0, 0),
    ('3550308', '2005-12-18', 'Movimento de Massa', 0, 0, 19),
    ('3550308', '2005-12-22', 'Enxurradas', 0, 0, 251),
    ('3550308', '2006-01-02', 'Alagamentos', 0, 0, 0),
    ('3550308', '2006-01-29', 'Enxurradas', 0, 0, 8),
    ('3550308', '2006-02-07', 'Inundações', 0, 0, 0),
    ('3550308', '2006-03-01', 'Alagamentos', 0, 0, 0),
    ('3550308', '2006-03-29', 'Alagamentos', 0, 0, 1),
    ('3550308', '2006-04-09', 'Movimento de Massa', 4, 0, 0),
    ('3550308', '2006-12-04', 'Alagamentos', 0, 0, 0),
    ('3550308', '2006-12-23', 'Inundações', 5, 0, 0),
    ('3550308', '2007-02-07', 'Inundações', 0, 0, 1),
    ('3550308', '2007-02-26', 'Inundações', 0, 0, 1),
    ('3550308', '2007-03-14', 'Vendavais e Ciclones', 0, 0, 0),
    ('3550308', '2007-03-18', 'Movimento de Massa', 0, 0, 150),
    ('3550308', '2007-03-31', 'Alagamentos', 0, 0, 1),
    ('3550308', '2008-01-20', 'Movimento de Massa', 0, 0, 3),
    ('3550308', '2008-02-13', 'Movimento de Massa', 0, 0, 12),
    ('3550308', '2008-02-17', 'Alagamentos', 0, 0, 0),
    ('3550308', '2008-02-24', 'Movimento de Massa', 0, 0, 16),
    ('3550308', '2008-03-13', 'Alagamentos', 0, 0, 38),
    ('3550308', '2008-12-02', 'Alagamentos', 0, 0, 0),
    ('3550308', '2008-12-23', 'Inundações', 0, 1, 0),
    ('3550308', '2009-01-01', 'Alagamentos', 8, 0, 10),
    ('3550308', '2009-01-14', 'Alagamentos', 0, 0, 0),
    ('3550308', '2009-02-07', 'Enxurradas', 4, 0, 0),
    ('3550308', '2009-02-15', 'Movimento de Massa', 4, 0, 0),
    ('3550308', '2009-02-23', 'Enxurradas', 0, 0, 8),
    ('3550308', '2009-03-06', 'Alagamentos', 0, 0, 0),
    ('3550308', '2009-12-03', 'Enxurradas', 1, 73, 1500),
    ('3550308', '2009-12-08', 'Movimento de Massa', 0, 167, 1000),
    ('3550308', '2009-12-17', 'Movimento de Massa', 4, 0, 0),
    ('3550308', '2009-12-27', 'Alagamentos', 0, 0, 0),
    ('3550308', '2010-01-05', 'Enxurradas', 0, 0, 0),
    ('3550308', '2010-01-26', 'Inundações', 4, 584, 7455),
    ('3550308', '2010-02-02', 'Alagamentos', 0, 0, 0),
    ('3550308', '2010-03-14', 'Alagamentos', 0, 0, 0),
    ('3550308', '2010-12-16', 'Alagamentos', 4, 0, 16),
    ('3550308', '2011-01-23', 'Alagamentos', 0, 0, 0),
    ('3550308', '2011-09-23', 'Vendavais e Ciclones', 0, 0, 0),
    ('3550308', '2012-02-08', 'Vendavais e Ciclones', 1, 0, 0),
    ('3550308', '2012-02-12', 'Movimento de Massa', 0, 0, 16),
    ('3550308', '2012-11-08', 'Movimento de Massa', 1, 0, 0),
    ('3550308', '2013-01-09', 'Erosão', 0, 1, 0),
    ('3550308', '2013-01-11', 'Movimento de Massa', 0, 0, 96),
    ('3550308', '2013-01-13', 'Inundações', 3, 0, 14),
    ('3550308', '2013-01-16', 'Movimento de Massa', 0, 0, 0),
    ('3550308', '2013-02-13', 'Enxurradas', 0, 0, 90),
    ('3550308', '2013-03-08', 'Alagamentos', 0, 0, 0),
    ('3550308', '2018-04-16', 'Chuvas Intensas', 0, 0, 2),
    ('3550308', '2018-04-26', 'Chuvas Intensas', 0, 0, 0),
    ('3550308', '2019-03-10', 'Chuvas Intensas', 1, 0, 12220),
    ('3550308', '2020-02-20', 'Chuvas Intensas', 0, 0, 0),
    -- Guarujá
    ('3518701', '2003-03-24', 'Movimento de Massa', 0, 0, 2),
    ('3518701', '2005-01-16', 'Movimento de Massa', 0, 0, 0),
    ('3518701', '2006-01-29', 'Movimento de Massa', 0, 0, 20),
    ('3518701', '2006-03-25', 'Vendavais e Ciclones', 0, 0, 10),
    ('3518701', '2007-03-07', 'Movimento de Massa', 0, 0, 15),
    ('3518701', '2007-12-12', 'Movimento de Massa', 4, 0, 0),
    ('3518701', '2007-12-17', 'Movimento de Massa', 0, 0, 0),
    ('3518701', '2007-12-22', 'Movimento de Massa', 3, 0, 0),
    ('3518701', '2009-02-24', 'Movimento de Massa', 0, 0, 38),
    ('3518701', '2010-02-17', 'Movimento de Massa', 0, 44, 0),
    ('3518701', '2010-02-25', 'Alagamentos', 0, 0, 62),
    ('3518701', '2010-12-12', 'Movimento de Massa', 0, 0, 61),
    ('3518701', '2011-01-02', 'Movimento de Massa', 0, 0, 28),
    ('3518701', '2011-02-02', 'Movimento de Massa', 0, 0, 28),
    ('3518701', '2012-01-06', 'Vendavais e Ciclones', 1, 0, 0),
    ('3518701', '2020-03-03', 'Chuvas Intensas', 33, 169, 954),
    ('3518701', '2023-02-18', 'Chuvas Intensas', 0, 0, 0),
    -- São Sebastião
    ('3550704', '2004-09-13', 'Vendavais e Ciclones', 0, 0, 0),
    ('3550704', '2005-03-24', 'Alagamentos', 0, 61, 0),
    ('3550704', '2006-04-08', 'Inundações', 6, 0, 0),
    ('3550704', '2006-12-26', 'Alagamentos', 0, 0, 1),
    ('3550704', '2007-01-12', 'Alagamentos', 0, 0, 1),
    ('3550704', '2007-04-26', 'Vendavais e Ciclones', 0, 0, 0),
    ('3550704', '2009-02-12', 'Movimento de Massa', 0, 0, 9),
    ('3550704', '2010-01-14', 'Movimento de Massa', 1, 0, 0),
    ('3550704', '2010-02-25', 'Alagamentos', 0, 0, 8),
    ('3550704', '2011-01-02', 'Movimento de Massa', 0, 0, 14),
    ('3550704', '2011-02-02', 'Movimento de Massa', 0, 0, 14),
    ('3550704', '2013-02-22', 'Enxurradas', 2, 110, 201),
    ('3550704', '2013-03-23', 'Enxurradas', 0, 11, 0),
    ('3550704', '2013-04-15', 'Inundações', 1, 37, 2340),
    ('3550704', '2013-05-06', 'Enxurradas', 0, 0, 16),
    ('3550704', '2018-02-14', 'Alagamentos', 0, 74, 287),
    ('3550704', '2019-05-15', 'Chuvas Intensas', 0, 124, 27),
    ('3550704', '2023-02-18', 'Chuvas Intensas', 56, 0, 0),
    ('3550704', '2023-08-19', 'Chuvas Intensas', 0, 1357, 3948),
    -- Petrópolis
    ('3303906', '2001-01-02', 'Enxurradas', 0, 35, 375),
    ('3303906', '2001-12-24', 'Movimento de Massa', 38, 777, 4000),
    ('3303906', '2003-01-11', 'Movimento de Massa', 17, 88, 20),
    ('3303906', '2004-01-02', 'Alagamentos', 0, 0, 8),
    ('3303906', '2004-01-02', 'Movimento de Massa', 0, 12, 147),
    ('3303906', '2004-02-04', 'Movimento de Massa', 0, 0, 5),
    ('3303906', '2004-11-29', 'Inundações', 0, 0, 19),
    ('3303906', '2004-12-21', 'Movimento de Massa', 0, 77, 365),
    ('3303906', '2005-11-30', 'Movimento de Massa', 0, 0, 37),
    ('3303906', '2005-12-13', 'Movimento de Massa', 0, 0, 19),
    ('3303906', '2007-01-04', 'Movimento de Massa', 3, 185, 317),
    ('3303906', '2007-12-16', 'Movimento de Massa', 2, 38, 18),
    ('3303906', '2008-02-03', 'Enxurradas', 9, 81, 1800),
    ('3303906', '2009-01-19', 'Movimento de Massa', 2, 23, 9),
    ('3303906', '2009-10-10', 'Movimento de Massa', 4, 2, 19),
    ('3303906', '2009-12-04', 'Movimento de Massa', 1, 4, 62),
    ('3303906', '2009-12-07', 'Inundações', 0, 0, 0),
    ('3303906', '2010-01-04', 'Movimento de Massa', 3, 0, 0),
    ('3303906', '2010-04-05', 'Movimento de Massa', 0, 7, 20),
    ('3303906', '2010-12-07', 'Movimento de Massa', 0, 0, 5),
    ('3303906', '2010-12-23', 'Movimento de Massa', 0, 0, 8),
    ('3303906', '2011-01-04', 'Enxurradas', 3, 0, 0),
    ('3303906', '2011-01-12', 'Enxurradas', 68, 2800, 6341),
    ('3303906', '2011-03-01', 'Enxurradas', 0, 5, 22),
    ('3303906', '2013-02-02', 'Movimento de Massa', 0, 0, 15),
    ('3303906', '2013-04-08', 'Movimento de Massa', 34, 1074, 1120),
    ('3303906', '2015-02-09', 'Enxurradas', 0, 0, 0),
    ('3303906', '2016-01-15', 'Enxurradas', 0, 0, 0),
    ('3303906', '2016-11-14', 'Chuvas Intensas', 0, 0, 0),
    ('3303906', '2018-03-03', 'Chuvas Intensas', 2, 0, 193),
    ('3303906', '2018-03-03', 'Enxurradas', 1, 0, 67),
    ('3303906', '2022-01-07', 'Chuvas Intensas', 0, 12, 227),
    ('3303906', '2022-02-15', 'Chuvas Intensas', 235, 2542, 9225),
    ('3303906', '2022-03-20', 'Chuvas Intensas', 7, 1167, 240),
    ('3303906', '2024-01-22', 'Movimento de Massa', 0, 0, 250),
    ('3303906', '2024-02-06', 'Movimento de Massa', 0, 0, 0),
    ('3303906', '2024-03-22', 'Movimento de Massa', 4, 188, 445),
    ('3303906', '2025-03-10', 'Movimento de Massa', 0, 0, 240),
    ('3303906', '2025-04-05', 'Onda de Frio', 0, 30, 128),
    -- Nova Friburgo
    ('3303401', '2004-11-27', 'Enxurradas', 0, 0, 8),
    ('3303401', '2005-01-18', 'Enxurradas', 1, 15, 154),
    ('3303401', '2005-02-04', 'Enxurradas', 0, 5, 108),
    ('3303401', '2007-01-04', 'Inundações', 11, 464, 585),
    ('3303401', '2011-01-13', 'Enxurradas', 420, 3800, 4500),
    ('3303401', '2012-11-13', 'Movimento de Massa', 0, 54, 0),
    ('3303401', '2018-03-12', 'Chuvas Intensas', 0, 0, 0),
    ('3303401', '2019-12-22', 'Chuvas Intensas', 0, 0, 28),
    ('3303401', '2020-10-29', 'Granizo', 0, 0, 4),
    ('3303401', '2020-11-24', 'Chuvas Intensas', 0, 0, 104),
    ('3303401', '2020-12-09', 'Chuvas Intensas', 0, 0, 0),
    ('3303401', '2021-03-23', 'Movimento de Massa', 0, 0, 9),
    ('3303401', '2021-03-23', 'Chuvas Intensas', 0, 0, 6),
    ('3303401', '2022-02-12', 'Movimento de Massa', 0, 0, 0),
    ('3303401', '2022-02-27', 'Movimento de Massa', 0, 0, 0),
    ('3303401', '2022-03-21', 'Movimento de Massa', 0, 0, 5),
    ('3303401', '2022-12-11', 'Granizo', 0, 0, 0),
    ('3303401', '2022-12-31', 'Movimento de Massa', 0, 0, 0),
    ('3303401', '2023-02-07', 'Chuvas Intensas', 0, 0, 12),
    ('3303401', '2023-02-18', 'Movimento de Massa', 0, 0, 0),
    ('3303401', '2024-03-22', 'Chuvas Intensas', 0, 12, 5),
    ('3303401', '2025-08-08', 'Granizo', 0, 0, 0),
    -- Teresópolis
    ('3305802', '1991-01-30', 'Enxurradas', 0, 0, 0),
    ('3305802', '2001-12-23', 'Inundações', 1, 0, 228),
    ('3305802', '2002-12-18', 'Enxurradas', 14, 81, 172),
    ('3305802', '2002-12-21', 'Movimento de Massa', 0, 0, 12),
    ('3305802', '2006-11-29', 'Movimento de Massa', 3, 12, 246),
    ('3305802', '2006-12-01', 'Movimento de Massa', 0, 0, 26),
    ('3305802', '2007-01-04', 'Movimento de Massa', 2, 39, 190),
    ('3305802', '2009-01-23', 'Movimento de Massa', 0, 0, 112),
    ('3305802', '2010-02-25', 'Inundações', 0, 0, 146),
    ('3305802', '2010-12-27', 'Inundações', 0, 48, 139),
    ('3305802', '2011-01-12', 'Enxurradas', 355, 6727, 9110),
    ('3305802', '2012-04-06', 'Enxurradas', 5, 179, 2192),
    ('3305802', '2013-01-04', 'Chuvas Intensas', 0, 0, 0),
    ('3305802', '2016-01-15', 'Chuvas Intensas', 0, 0, 0),
    ('3305802', '2020-02-21', 'Chuvas Intensas', 0, 12, 0),
    ('3305802', '2023-10-31', 'Chuvas Intensas', 0, 0, 0),
    ('3305802', '2024-03-23', 'Chuvas Intensas', 2, 36, 600),
    ('3305802', '2025-04-05', 'Chuvas Intensas', 0, 0, 36);

INSERT INTO desastre_historico (fk_id_localidade, data_evento, tipo, mortos, desabrigados, desalojados, fonte)
SELECT l.id_localidade, d.data_evento, d.tipo, d.mortos, d.desabrigados, d.desalojados, 'Atlas Digital de Desastres'
FROM desastre_atlas d
JOIN localidade l ON l.codigo_ibge = d.codigo_ibge;

DROP TEMPORARY TABLE desastre_atlas;

-- ---------------------------------------------------------------------
-- 6. ENDEREÇO DO USUÁRIO SEM GPS
-- ---------------------------------------------------------------------
-- O app não usa mais o ponto do aparelho: apaga os que já foram guardados
-- (menos dado pessoal no banco). Cidade, CEP e rua ficam.
UPDATE endereco_usuario
SET latitude = NULL, longitude = NULL, origem_coordenada = NULL
WHERE latitude IS NOT NULL;

COMMIT;

-- ---------------------------------------------------------------------
-- 7. CONFERÊNCIA
-- ---------------------------------------------------------------------
SELECT l.nome AS cidade, l.uf, l.raio_abrigos_km,
    (SELECT COUNT(*) FROM abrigo a WHERE a.fk_id_localidade = l.id_localidade AND a.situacao = 'ATIVO')     AS abrigos_ativos,
    (SELECT COUNT(*) FROM abrigo a WHERE a.fk_id_localidade = l.id_localidade AND a.situacao = 'CANDIDATO') AS candidatos,
    (SELECT COUNT(*) FROM desastre_historico d WHERE d.fk_id_localidade = l.id_localidade)                  AS desastres
FROM localidade l
ORDER BY l.uf, l.nome;

SELECT COUNT(*) AS enderecos_com_gps FROM endereco_usuario WHERE latitude IS NOT NULL;
