# LibWiki — Backend API

API REST do **LibWiki**, desenvolvida em Java 21 e Spring Boot, para centralizar o conhecimento de sistemas legados a partir do histórico de repositórios Git e de anotações manuais.

O projeto foi desenvolvido durante a **Hack Week**, com arquitetura serverless na AWS (Lambda + SnapStart) e repositórios open-source para demonstração.

## Como funciona

```text
 Repositório Git ──► git-collector ──► POST /ingest ──┐
                                                      ▼
                          Front-end ◄──► LibWiki API ◄──► PostgreSQL
                                     (busca, histórico,
                                      co-alteração, notas)
```

1. O **git-collector** lê o histórico de um repositório (commits, autores, arquivos alterados, linhas adicionadas/removidas) e envia em lotes para `POST /ingest`.
2. A API guarda tudo no PostgreSQL e permite consultar o conhecimento acumulado.
3. Qualquer pessoa pode complementar o histórico com **anotações manuais** (regras de negócio, decisões técnicas), vinculadas a arquivos e tags.

## Funcionalidades

| Funcionalidade | Endpoint | Descrição |
|---|---|---|
| Busca unificada | `GET /search?q=` | Pesquisa (sem diferenciar maiúsculas/minúsculas) em mensagens e tickets de commits, caminhos de arquivos e título/corpo das anotações. Os trechos encontrados vêm marcados com `<mark>`. |
| Histórico e especialistas | `GET /history?path=` | Commits e anotações de um arquivo, do mais recente ao mais antigo, e ranking dos autores que mais o alteraram. |
| Co-alteração | `GET /related?path=` | Arquivos frequentemente modificados junto com o arquivo informado, com a contagem de vezes. |
| Criar anotação | `POST /notes` | Registra regras de negócio e informações técnicas. |
| Editar anotação | `PUT /notes/{id}` | Substitui o conteúdo de uma anotação existente. |
| Ingestão de commits | `POST /ingest` | Recebe uma lista de commits com seus arquivos. Commits já existentes (mesmo hash) são ignorados. |

> O parâmetro `path` deve ser o caminho **exato** do arquivo, como foi ingerido (ex.: `src/main/java/org/app/Owner.java`).

A documentação interativa dos endpoints está disponível via **Swagger UI** (SpringDoc OpenAPI), em `/swagger-ui.html` quando a aplicação está rodando.

## Tecnologias

- Java 21
- Spring Boot 4 (Web MVC, Data JPA, Validation)
- PostgreSQL + Flyway (migrations)
- SpringDoc OpenAPI (Swagger UI)
- AWS Lambda com SnapStart (`aws-serverless-java-container`)
- GitHub Actions (CI/CD)
- Maven

## Estrutura do projeto

```text
.
├── src/main/java/com/libwiki/libwiki_backend/
│   ├── config/          # CORS
│   ├── controller/      # Endpoints REST (search, file, notes, ingest)
│   ├── dto/             # Requests e responses (records)
│   │   └── ingestion/   # Payload de ingestão de commits
│   ├── entity/          # Entidades JPA (CommitRecord, CommitFile, ManualNote)
│   ├── exception/       # Tratamento global de erros
│   ├── repository/      # Spring Data JPA
│   ├── service/         # Regras de negócio
│   └── StreamLambdaHandler.java   # Entrada da AWS Lambda
├── src/main/resources/
│   ├── application.properties
│   └── db/migration/    # Flyway (V1__create_tables.sql)
├── git-collector/       # Ferramenta que lê um repo Git e envia para /ingest
└── .github/workflows/   # Deploy automático na AWS
```

## Como executar localmente

### Pré-requisitos

- Java 21
- Maven (ou use o `./mvnw` do projeto)
- Docker (para o PostgreSQL) ou um PostgreSQL 16 local

### 1. Subir o banco

```bash
docker run --name libwiki-db \
  -e POSTGRES_DB=libwiki \
  -e POSTGRES_USER=postgres \
  -e POSTGRES_PASSWORD=12345 \
  -p 5432:5432 -d postgres:16
```

Esses valores são os padrões do `application.properties`. As tabelas são criadas automaticamente pelo Flyway na primeira execução.

### 2. Rodar a API

```bash
./mvnw spring-boot:run
```

A API sobe em `http://localhost:8080` e o Swagger em `http://localhost:8080/swagger-ui.html`.

Para usar outro banco, sobrescreva as propriedades por variáveis de ambiente:

```bash
SPRING_DATASOURCE_URL=jdbc:postgresql://host:5432/libwiki \
SPRING_DATASOURCE_USERNAME=usuario \
SPRING_DATASOURCE_PASSWORD=senha \
./mvnw spring-boot:run
```

### 3. Build e testes

```bash
./mvnw package                 # compila, roda os testes e gera target/lwb-app.jar
./mvnw package -DskipTests     # sem testes (não exige PostgreSQL rodando)
```

> O teste `@SpringBootTest` sobe o contexto completo e **precisa do PostgreSQL** acessível (passo 1). O `lwb-app.jar` é um uber-JAR (Maven Shade) pensado para a AWS Lambda; para desenvolvimento local use `spring-boot:run`.

## Exemplos de uso

### Ingerir commits

```bash
curl -X POST http://localhost:8080/ingest \
  -H "Content-Type: application/json" \
  -d '[{
    "hash": "a1b2c3d4e5f6",
    "repository": "spring-petclinic/spring-petclinic-rest",
    "author": "Maria Silva",
    "date": "2026-12-01T14:30:00Z",
    "message": "PET-42 Corrige cálculo de visitas",
    "ticket": "PET-42",
    "files": [
      { "path": "src/main/java/Visit.java", "changeType": "MODIFY", "additions": 12, "deletions": 3 }
    ]
  }]'
```

### Buscar

```bash
curl "http://localhost:8080/search?q=visitas"
```

Cada resultado tem `type` (`commit`, `file` ou `note`), `title`, `snippet`, `path`, `author`, `date` e, para commits, a `url` do commit no GitHub.

### Histórico, especialistas e arquivos relacionados

```bash
curl "http://localhost:8080/history?path=src/main/java/Visit.java"
curl "http://localhost:8080/related?path=src/main/java/Visit.java"
```

### Criar anotação

```bash
curl -X POST http://localhost:8080/notes \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Regra de cálculo de visitas",
    "body": "Visitas canceladas com menos de 24h não entram no relatório mensal.",
    "files": ["src/main/java/Visit.java"],
    "tags": ["regra-de-negocio", "relatorios"],
    "author": "Maria Silva",
    "reviewDate": "2027-03-01"
  }'
```

Campos obrigatórios: `title`, `body` e `author`. `files`, `tags` e `reviewDate` são opcionais.

### Formato de erro

Todos os erros seguem o mesmo formato:

```json
{
  "timestamp": "2026-12-10T22:00:00Z",
  "status": 400,
  "erro": "Bad Request",
  "mensagem": "Dados inválidos",
  "campos": [{ "campo": "title", "mensagem": "O título é obrigatório" }]
}
```

## git-collector

Projeto Maven separado (`git-collector/`) que usa JGit para ler o histórico de um repositório local e enviá-lo à API em lotes de 50 commits.

Antes de executar, ajuste as constantes em `CollectorApplication.java`:

- `repositoryPath`: caminho do repositório Git local a ser analisado;
- `API_URL`: endereço do endpoint de ingestão (ex.: `http://localhost:8080/ingest`).

Em seguida, execute a classe `CollectorApplication` pela IDE.

> **Atenção:** o campo `repository` enviado é o nome da pasta do repositório. Para que os links de commit funcionem, ele deve estar no formato `dono/repositorio` (ex.: `spring-petclinic/spring-petclinic-rest`) ou ser uma URL completa.

## Modelo de dados

| Tabela | Conteúdo |
|---|---|
| `commits` | Hash (PK), repositório, autor, data, mensagem e ticket |
| `commit_files` | Arquivos alterados por commit: caminho, tipo de mudança, linhas adicionadas e removidas |
| `notes` | Anotações manuais: título, corpo, autor, data de criação e data de revisão |
| `note_files` | Arquivos associados a cada anotação |
| `note_tags` | Tags de cada anotação |

## Deploy (AWS Lambda)

A cada push na branch `main`, o workflow `.github/workflows/lwb-deploy.yml`:

1. compila e roda os testes (com um PostgreSQL 16 como serviço do GitHub Actions);
2. envia o `lwb-app.jar` para um bucket S3;
3. atualiza o código da função Lambda e publica uma nova versão;
4. aguarda a versão ficar ativa (SnapStart);
5. aponta o alias `live` para a nova versão.

A autenticação com a AWS usa OIDC, sem chaves guardadas no repositório. O handler da Lambda é `com.libwiki.libwiki_backend.StreamLambdaHandler::handleRequest`, e a conexão com o banco deve ser configurada por variáveis de ambiente (`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`).

## Limitações conhecidas e próximos passos

- Autenticação e autorização (hoje os endpoints são abertos e o CORS aceita qualquer origem).
- Busca com full-text search do PostgreSQL (os índices GIN já existem na migration), paginação e relevância.
- Extração automática do ticket a partir da mensagem do commit.
- Endpoints de consulta e remoção de anotações e alerta de anotações com revisão vencida (`reviewDate`).
- Acompanhar o histórico de arquivos renomeados.
- Testes automatizados de serviços e controllers.

---

**LibWiki** — Preservando o conhecimento e facilitando a manutenção de sistemas legados.
