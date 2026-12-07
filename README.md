# TASTY

Backend de recomendação de filmes e séries a partir do gosto musical. A pessoa cadastra gêneros e artistas
favoritos; os gêneros de cada artista vêm do MusicBrainz; regras de harmonização ligam gêneros musicais a
gêneros de filme e série; e o sistema sugere títulos do TMDB ordenados por afinidade, cada um com uma
justificativa ("Porque você ouve Radiohead (Rock) → Terror").

Trabalho de Programação para Web II. A especificação completa, com as fórmulas, está em
[docs/proposta.md](docs/proposta.md).

## Arquitetura

```
                 JWT (Bearer)                              JWT do usuário + X-Correlation-ID
 Cliente ───────────────────────►  recomendacao :8082  ───────────────────────────►  perfil-musical :8081
 (Swagger)                          │  catálogo, harmonização,                         │  usuários, login (emite o JWT),
                                    │  score, avaliações, lista                        │  gêneros e artistas favoritos
                                    ▼                                                  ▼
                               PostgreSQL                                         PostgreSQL
                                    │                                                  │
                                    ▼ REST (Bearer TMDB_TOKEN)                         ▼ REST (User-Agent com contato, 1 req/s)
                                  TMDB                                            MusicBrainz
```

| Serviço | Responsabilidade | Integração externa |
|---|---|---|
| `perfil-musical` (8081) | Cadastro, login e emissão do JWT (papéis USER e ADMIN), perfil musical: gêneros e artistas | MusicBrainz: busca o artista e atribui os gêneros dele |
| `recomendacao` (8082) | Cache local de títulos, regras de harmonização, cálculo do score, recomendações, avaliações e lista "quero assistir" | TMDB: busca e descoberta de filmes e séries (em pt-BR) |

- Cada serviço tem o próprio PostgreSQL. O `recomendacao` lê o perfil chamando o `perfil-musical` com o JWT do usuário.
- **Tolerância a falhas** (SmallRye Fault Tolerance): `@Timeout` e `@Retry` em todas as chamadas externas, `@CircuitBreaker` no TMDB e no perfil-musical, e `@Fallback`:
  - perfil-musical indisponível → títulos populares;
  - TMDB indisponível → cache local de títulos;
  - MusicBrainz indisponível → o artista é salvo sem gêneros e uma tarefa agendada o enriquece depois.
- **Observabilidade:**
  - health checks em `/q/health/live` e `/q/health/ready` (banco nos dois serviços, TMDB no `recomendacao`);
  - logs em JSON com o correlation ID (`X-Correlation-ID`), propagado do `recomendacao` para o `perfil-musical`.
- **Stack:** Quarkus 4, Java 21, Quarkus REST + Jackson, Hibernate ORM com Panache, MicroProfile Rest Client, SmallRye JWT, OpenAPI e Swagger UI.

## Como rodar

Pré-requisitos: Docker com Docker Compose, Git Bash (ou outro shell com `openssl`) e uma conta no TMDB.

### 1. Gerar o `.env`

O `.env` guarda os segredos e **nunca vai para o Git** (está no `.gitignore`). Na raiz do projeto:

```bash
cp .env.example .env
```

Preencha no `.env`:

| Variável | O que é | Como obter |
|---|---|---|
| `TMDB_TOKEN` | Token de leitura da API do TMDB | themoviedb.org → Configurações → API → "API Read Access Token" |
| `MUSICBRAINZ_CONTATO` | E-mail ou URL de contato, enviado no User-Agent (exigência do MusicBrainz) | O seu contato |
| `ADMIN_SENHA` | Senha do usuário ADMIN criado no primeiro start (`admin@tasty.local`) | Qualquer senha forte, ex.: `openssl rand -hex 16` |
| `JWT_PRIVATE_KEY` / `JWT_PUBLIC_KEY` | Par RSA do JWT, cada chave em uma linha | Comandos abaixo |

Gerar o par de chaves (Git Bash ou Linux), já anexando ao `.env`:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out priv.pem
openssl pkey -in priv.pem -pubout -out pub.pem
echo "JWT_PRIVATE_KEY=$(grep -v -- ----- priv.pem | tr -d '\r\n')" >> .env
echo "JWT_PUBLIC_KEY=$(grep -v -- ----- pub.pem | tr -d '\r\n')" >> .env
rm priv.pem pub.pem
```

Apague as linhas vazias `JWT_PRIVATE_KEY=` e `JWT_PUBLIC_KEY=` que vieram do `.env.example`. A chave privada só é
entregue ao `perfil-musical`, que assina os tokens; a pública vai para os dois serviços, que validam.

### 2. Subir

```bash
docker compose up --build -d
```

O primeiro build baixa as dependências Maven e leva alguns minutos. No primeiro start cada serviço cria o
próprio seed:
- `perfil-musical`: os 25 gêneros musicais e o usuário ADMIN;
- `recomendacao`: as 147 regras de harmonização.

| | perfil-musical | recomendacao |
|---|---|---|
| Swagger UI | http://localhost:8081/q/swagger-ui | http://localhost:8082/q/swagger-ui |
| Saúde | http://localhost:8081/q/health/ready | http://localhost:8082/q/health/ready |

Comandos úteis:
- `docker compose logs -f`: logs em JSON;
- `docker compose down`: para tudo e mantém os dados;
- `docker compose down -v`: para tudo e apaga os bancos (o seed roda de novo no próximo start).

### Testes

Cada serviço tem seus testes (`@QuarkusTest`, banco via Dev Services, que precisam do Docker rodando). O TMDB, o
MusicBrainz e o perfil-musical são simulados nos testes; nenhum teste chama as APIs reais.

```bash
cd perfil-musical && ./mvnw test
cd recomendacao && ./mvnw test
```

## Roteiro de demonstração (Swagger)

1. **Registrar e entrar** (Swagger do perfil-musical, porta 8081)
   - `POST /auth/registro` com `{"nome": "Ana", "email": "ana@exemplo.com", "senha": "segredo1"}`. Anote o `id` devolvido.
   - `POST /auth/login` com o mesmo e-mail e senha. Copie o `token`.
   - Clique em **Authorize** e cole o token. Ele vale por 1 hora.
2. **Montar o perfil musical**
   - `GET /generos` lista os 25 gêneros com seus ids.
   - `POST /perfis/{id}/generos` com `{"generoIds": [<id do Rock>, <id do Pop>]}`. Gênero já no perfil é ignorado; um id inexistente devolve 404 e nenhum é adicionado.
   - `POST /perfis/{id}/artistas` com `{"nomes": ["Radiohead", "Arctic Monkeys", "Anitta"]}` (no máximo 10). A resposta mostra, para cada artista, o nome digitado, o nome encontrado no MusicBrainz e os gêneros atribuídos (o funk de artista brasileiro vira Funk brasileiro).
   - Artista repetido na lista ou já no perfil devolve 409 e nenhum é adicionado.
   - Cada artista leva cerca de 2 s, por causa do limite de 1 requisição por segundo do MusicBrainz.
   - `GET /perfis/{id}` mostra o perfil completo.
3. **Gerar recomendações** (Swagger do recomendacao, porta 8082: clique em **Authorize** com o mesmo token)
   - `POST /recomendacoes/gerar` devolve duas listas, `filmes` e `series`, com até 10 títulos cada.
   - Cada título vem com o score (0–100, normalizado em cada lista), o nível, a mensagem e a justificativa.
4. **Avaliar e gerar de novo**
   - Pegue o `titulo.id` de um filme de Terror da lista.
   - `POST /avaliacoes` com `{"tituloId": <id>, "curtiu": false}`.
   - `POST /recomendacoes/gerar` de novo:
     - o título avaliado não volta;
     - o peso de Terror cai (fator 0,8) sem sumir;
     - os scores dos outros títulos mudam.
   - `GET /recomendacoes/{usuario}` mostra o histórico, e `GET /avaliacoes/{usuario}` as avaliações.
   - Opcional: `POST /lista-assistir` com `{"tituloId": <id>}`. Título na lista também não é recomendado.
5. **Administração e observabilidade** (opcional)
   - Faça login como `admin@tasty.local` com a `ADMIN_SENHA` do `.env` e use **Authorize** com o token do ADMIN.
   - `GET /harmonizacoes` lista as 147 regras. Com o token de um USER, a resposta é 403.
   - Mande um header `X-Correlation-ID: demo-1` no `POST /recomendacoes/gerar` (por curl ou Postman).
   - `docker compose logs | grep demo-1` mostra a mesma ID nas linhas dos dois serviços.

## Limitações conhecidas

- **MusicBrainz**
  - O MusicBrainz responde 503 com frequência sob carga. O artista é salvo sem gêneros e reenriquecido a cada 10 minutos.
  - Artistas sem gêneros nem tags no próprio MusicBrainz ficam sem gêneros. Exemplo: Paulinho da Viola.
  - A busca pega o melhor resultado, que pode ser outro artista com nome parecido. Por isso a resposta mostra o nome encontrado, para o usuário conferir e remover.
  - O limite de 1 req/s vale por instância: rodar mais de uma réplica do `perfil-musical` exigiria um limitador compartilhado.
- **Gêneros do TMDB**
  - Séries não têm Terror, Romance, Thriller, História nem Música no TMDB.
  - Gêneros combinados de série valem 0,5 para cada lado, por exemplo "Sci-Fi & Fantasy" → Ficção científica e Fantasia. Uma série de fantasia pode receber Ficção científica.
- **Score**
  - Considera só os 2 gêneros mais fortes, então vários títulos empatam em 100. O desempate é pelo 3º gênero e depois pela nota do TMDB.
  - Os pesos de harmonização vêm de estudos que medem grupos, não indivíduos (seção 4.3 da proposta). As avaliações ajustam o peso para cada usuário.
- **Fallbacks**
  - Os títulos populares não são personalizados e não entram no histórico.
  - Com o TMDB fora do ar, a busca e as recomendações usam só o que já está no cache local.
  - Nesse caso o readiness do `recomendacao` fica DOWN, embora o serviço continue respondendo pelo cache.
- **Banco**
  - Os bancos usam `schema-management=update`, e os seeds só rodam com as tabelas vazias.
  - Mudanças nas entidades ou no `harmonizacao.csv` podem exigir `docker compose down -v`.
- **Outros**
  - A busca de títulos lê só a primeira página do TMDB.
  - `tipo` inválido em `GET /titulos/{id}` devolve 404, não 400.
  - Linhas de log da inicialização não têm correlation ID, porque não pertencem a uma requisição.
  - A importação do Spotify, opcional na proposta, não foi implementada.

## Atribuição

Este produto usa a API do TMDB, mas não é endossado nem certificado pelo TMDB.
*This product uses the TMDB API but is not endorsed or certified by TMDB.* Dados de filmes e séries, sinopses e
pôsteres: [The Movie Database (TMDB)](https://www.themoviedb.org).

Dados de artistas e gêneros musicais: [MusicBrainz](https://musicbrainz.org). Os dados principais do MusicBrainz são
CC0; os dados complementares, como tags, estão sob CC BY-NC-SA 3.0. O uso aqui é acadêmico e não comercial.
