# Proposta — Programação para Web II
Luísa Andrade

## 1. Conceito do sistema
Backend de recomendação de filmes e séries com base no gosto musical do usuário. A pessoa cadastra
gêneros e artistas favoritos (manualmente ou, opcionalmente, via Spotify). Os gêneros de cada artista
são obtidos automaticamente no MusicBrainz, e o sistema relaciona os gêneros musicais a gêneros
audiovisuais para sugerir títulos do TMDB, ordenados por afinidade e com uma justificativa para cada sugestão.

- Domínio: entretenimento (música e cinema/TV)
- Objetivo do usuário: descobrir o que assistir a partir do próprio gosto musical
- Contexto de uso: quem quer escolher um filme ou série e prefere sugestões personalizadas a listas genéricas de populares
- Escopo: apenas o backend, consumido via Swagger UI ou Postman. Front-end previsto como evolução no TCC.

## 2. Arquitetura de microsserviços
Dois microsserviços independentes, cada um com seu próprio banco PostgreSQL.

### 2.1 perfil-musical (Usuários e Perfil Musical)
Cadastro de usuários, login (emissão do JWT) e gosto musical (gêneros e artistas). Ao cadastrar um
artista, consulta o MusicBrainz para obter seus gêneros. Expõe a API de perfil.

### 2.2 recomendacao (Catálogo e Recomendação)
Catálogo (cache do TMDB), regras de harmonização entre gêneros, cálculo de afinidade, recomendações,
avaliações e lista "quero assistir".

### 2.3 Comunicação
- Cliente → serviços: REST (JSON sobre HTTP), autenticado por JWT
- recomendacao → perfil-musical: REST Client (MicroProfile Rest Client), propagando o JWT do usuário para obter seu perfil musical
- recomendacao → TMDB: REST Client para busca e descoberta de títulos
- perfil-musical → MusicBrainz: REST Client para buscar o artista e seus gêneros (sem chave; exige User-Agent identificando a aplicação e no máximo 1 requisição por segundo)
- perfil-musical → Spotify: REST Client com OAuth, funcionalidade opcional

O Spotify é opcional porque seu modo de desenvolvimento exige conta Premium e limita cada app a cinco
usuários; o cadastro manual é o caminho principal. O MusicBrainz é gratuito para uso não comercial.

## 3. Modelo de dados

### 3.1 perfil-musical
| Entidade | Atributos principais | Relacionamentos |
|---|---|---|
| Usuario | id, nome, email, senhaHash, role (USER/ADMIN), criadoEm | 1:1 PerfilMusical |
| PerfilMusical | id, fonte (MANUAL/SPOTIFY), atualizadoEm | 1:1 Usuario; N:N GeneroMusical; 1:N ArtistaFavorito |
| GeneroMusical | id, nome, nomesMusicBrainz (lista de sinônimos) | N:N PerfilMusical; N:N ArtistaFavorito |
| ArtistaFavorito | id, nome (digitado), nomeEncontrado, mbid (MusicBrainz), spotifyId (opcional) | N:1 PerfilMusical; N:N GeneroMusical |

`nomesMusicBrainz` liga o gênero da aplicação (em português) aos gêneros equivalentes do MusicBrainz
(em inglês). Gêneros do MusicBrainz sem correspondência são ignorados.

### 3.3 Atribuição de gêneros a um artista (MusicBrainz)
- **Sinônimos:** cada GeneroMusical aceita vários nomes do MusicBrainz (164 no total para os 25 gêneros).
  A tabela foi montada a partir de uma consulta real a 75 artistas, 3 por gênero. Ex.: Alternativo/Indie
  aceita alternative rock, indie rock, indie folk, britpop, entre outros.
- **Só gêneros principais:** no MusicBrainz cada gênero de um artista tem votos. Um gênero só é aceito se
  tiver pelo menos 25% dos votos do gênero mais votado daquele artista. O corte é relativo porque artistas
  brasileiros costumam ter 1 voto por gênero; um mínimo fixo os eliminaria. Na pesquisa, o corte reduziu a
  média de 2,4 para 1,6 gêneros por artista e eliminou ruídos (ex.: Madonna classificada como Country).
- **Tags como reserva:** se o artista não tiver gêneros, são usadas as tags, com a mesma tabela e o mesmo corte.
- **Funk:** "funk" no MusicBrainz é o funk americano. Por isso vira Funk brasileiro quando o artista é do
  Brasil (campo country/area) e R&B/Soul nos demais casos.
- **Sem filtro por score da busca:** a busca sempre devolve um melhor resultado com score alto, mesmo para
  nomes inexistentes, então o score não separa acerto de erro. Em vez disso, a resposta do cadastro mostra
  o nome digitado, o nome encontrado e os gêneros atribuídos, para o usuário conferir e remover se a busca errou.
- **Resultado na pesquisa:** 70 de 74 artistas caíram no gênero esperado; os 4 restantes não têm dados
  suficientes no próprio MusicBrainz (ex.: Paulinho da Viola, sem gêneros nem tags).

### 3.2 recomendacao
| Entidade | Atributos principais | Relacionamentos |
|---|---|---|
| Titulo | id, tmdbId, tipo (FILME/SERIE), nome, sinopse, generos, posterUrl, notaMedia | Cache local do TMDB; 1:N Recomendacao, Avaliacao e ItemListaAssistir |
| Harmonizacao | id, generoMusical, generoTmdb, peso | Independente (tabela de regras) |
| Recomendacao | id, usuarioId, score (0–100), nivel, justificativa, geradaEm | N:1 Titulo |
| Avaliacao | id, usuarioId, curtiu, comentario, criadaEm | N:1 Titulo |
| ItemListaAssistir | id, usuarioId, adicionadoEm | N:1 Titulo |

`usuarioId` é uma referência lógica ao perfil-musical, sem chave estrangeira entre bancos.
`nivel` é um enum: COMBINA_TOTALMENTE, PROVAVEL, EXPLORAR.

## 4. Lógica de recomendação

### 4.1 Peso de cada gênero musical do usuário
- Gênero escolhido diretamente pelo usuário: peso 1,0
- Gênero vindo de um artista favorito: peso 0,5 por artista (acumula: três artistas de rock somam 1,5)

Os gêneros escolhidos representam o que o usuário diz que gosta; os artistas, o que ele de fato ouve.

### 4.2 Peso de cada gênero do TMDB
Para cada gênero musical, as regras de Harmonizacao indicam gêneros do TMDB e um peso de afinidade:

`pesoTmdb(g) = Σ pesoMusical(m) × harmonizacao(m → g).peso`

### 4.3 Origem dos pesos da Harmonização
Os pesos iniciais não são arbitrários: vêm de estudos que relacionam preferência musical, personalidade
e preferência por outras mídias.

- **Ponte principal — Rentfrow, Goldberg e Zilca (2011):** a partir das preferências de mais de 3.000
  pessoas por gêneros de música, filme, TV e livros, o estudo encontrou cinco dimensões de preferência
  que atravessam as mídias (Comunal, Estética, Sombria, Emocionante e Cerebral). Cada gênero, musical ou
  audiovisual, tem uma carga fatorial em cada dimensão. Ex.: na dimensão Sombria, Punk (0,64) e Heavy
  Metal (0,58) estão ao lado de Terror (0,61) e Ficção científica (0,36); na Comunal, Pop (0,53) está ao
  lado de Romance (0,71) e Família (0,54).
- **Gêneros brasileiros — Pimentel e Donnelly (2008):** com 225 universitários brasileiros, o estudo
  agrupou a preferência musical em três fatores: Música de Massa (sertanejo, pagode, pop, funk, forró,
  samba, axé, brega), Música Refinada (MPB, clássica, blues, ópera, jazz) e Música Alternativa
  (rap/hip hop, heavy metal, punk/hardcore, reggae, eletrônica). Esses fatores foram usados para
  posicionar os gêneros brasileiros, que não constam no estudo de Rentfrow, nas dimensões equivalentes
  (Massa → Comunal, Refinada → Estética, Alternativa → Sombria), com carga estimada de 0,45 (0,40 para
  Alternativa, cuja consistência interna foi mais baixa).
- **Apoio:** Figueiredo (2015) e Brito e Chevitarese reforçam a relação entre preferência musical e
  traços de personalidade (ex.: música reflexiva e complexa associada à abertura à experiência).

**Cálculo:** `peso(m → g) = Σ_dimensões carga(m, d) × carga(g, d)`, normalizado para que a maior
afinidade valha 1,0 e arredondado em passos de 0,05. Cargas negativas reduzem o peso (ex.: Gospel
tem carga negativa na dimensão Sombria, então não é ligado a Terror). Regras abaixo de 0,20 são descartadas.
O resultado (147 regras) está em `docs/harmonizacao.csv` e é o seed inicial; o ADMIN pode ajustá-lo
pelos endpoints de harmonização.

**Limitações assumidas:**
- Gêneros do estudo sem equivalente no TMDB (Estrangeiro, Independente, Clássicos, Cult) foram
  descartados; História, Aventura, Fantasia e Crime receberam cargas aproximadas (coluna `proxy` do CSV).
- A dimensão Emocionante (Ação, Guerra, Faroeste) tem cargas musicais fracas no estudo original, por
  isso esses gêneros aparecem com peso baixo: o gosto musical prevê pouco a preferência por filmes de ação.
- Os estudos medem correlação em grupos, não garantem o gosto de um indivíduo — por isso as avaliações
  (4.4) ajustam os pesos para cada usuário.

### 4.4 Ajuste pelas avaliações
As avaliações reduzem ou aumentam a influência de um gênero do TMDB, sem nunca descartá-lo:

`fator(g) = limitar(1 + 0,1 × curtidas(g) − 0,2 × naoCurtidas(g), mínimo 0,3, máximo 1,5)`

onde `curtidas(g)` e `naoCurtidas(g)` contam as avaliações do usuário em títulos do gênero g.
Um "não curtiu" pesa o dobro de um "curtiu". Um título já avaliado ou na lista "quero assistir" não é sugerido de novo.

### 4.5 Busca de candidatos, score e ordenação
**Candidatos:** o serviço consulta o *discover* do TMDB com os 3 gêneros de maior `pesoTmdb(g) × fator(g)`,
exigindo no mínimo 200 votos (para evitar títulos obscuros) e lendo 3 páginas. Para séries, gêneros que
não existem em séries (ex.: Terror) são pulados. Títulos já avaliados ou na lista "quero assistir" são excluídos.

**Peso do gênero no título:** cada gênero do título vale 1,0. Gêneros combinados de série que viram dois
gêneros de filme (ex.: "Sci-Fi & Fantasy" → Ficção científica e Fantasia) valem 0,5 para cada um.

**Score:** considera apenas os **2 gêneros mais fortes** do título, para que um título com muitos gêneros
fracos não vença um com poucos gêneros fortes:

`scoreBruto(título) = soma dos 2 maiores valores de pesoTmdb(g) × fator(g) × pesoNoTitulo(g)`

**Filmes e séries são ranqueados separadamente.** Como séries não têm alguns gêneros (Romance, Terror,
Thriller), uma régua única deixaria as séries sempre atrás. Cada lista é normalizada de 0 a 100 em relação
ao maior score bruto dela, ordenada do maior para o menor. Empates no score bruto são decididos pela contribuição do 3º gênero mais
forte do título (que não entra no score) e, persistindo o empate, pela maior notaMedia do TMDB. A resposta traz as duas listas, com até 10 títulos cada.

Se o perfil não tiver gêneros nem artistas, a geração retorna 400 pedindo que o perfil seja completado.

| Score | Nível | Mensagem |
|---|---|---|
| 85–100 | COMBINA_TOTALMENTE | "Combina totalmente com você" |
| 60–84 | PROVAVEL | "Provável que você goste" |
| 0–59 | EXPLORAR | "Veja mais do que você pode gostar" |

### 4.6 Justificativa
Cada recomendação cita a origem do gosto que a gerou, por exemplo:
"Porque você ouve Radiohead e Arctic Monkeys (rock alternativo) → Drama".

## 5. Funcionalidades e endpoints

### 5.1 perfil-musical
| Método | Endpoint | Descrição |
|---|---|---|
| POST | /auth/registro | Cadastro de usuário |
| POST | /auth/login | Autenticação e emissão do JWT |
| GET | /usuarios/{id} | Consultar dados da própria conta |
| PUT | /usuarios/{id} | Atualizar dados da conta |
| DELETE | /usuarios/{id} | Excluir a conta |
| GET | /perfis/{id} | Consultar o perfil musical, com os gêneros de cada artista (também consumido pelo recomendacao) |
| POST | /perfis/{id}/generos | Adicionar gênero favorito |
| DELETE | /perfis/{id}/generos/{id} | Remover gênero favorito |
| POST | /perfis/{id}/artistas | Adicionar artista favorito (busca os gêneros no MusicBrainz) |
| DELETE | /perfis/{id}/artistas/{id} | Remover artista favorito |
| POST | /perfis/{id}/importar-spotify | Importar gêneros e artistas do Spotify (opcional) |
| GET | /generos | Listar gêneros musicais disponíveis |

### 5.2 recomendacao
| Método | Endpoint | Descrição |
|---|---|---|
| POST | /recomendacoes/gerar | Gerar recomendações: uma lista de filmes e uma de séries, ordenadas por score, com nível e justificativa |
| GET | /recomendacoes/{usuario} | Histórico de recomendações, ordenado por score |
| GET | /titulos?busca= | Buscar títulos |
| GET | /titulos/{tmdbId}?tipo=FILME\|SERIE | Detalhes de um título (busca no TMDB se não estiver no cache) |
| POST | /avaliacoes | Avaliar um título (curtiu/não curtiu), ajustando o peso dos gêneros nas próximas; avaliar de novo o mesmo título substitui a avaliação anterior |
| GET | /avaliacoes/{usuario} | Listar as próprias avaliações |
| POST | /lista-assistir | Adicionar título manualmente à lista |
| GET | /lista-assistir | Consultar a lista |
| DELETE | /lista-assistir/{id} | Remover título da lista |
| GET | /harmonizacoes | Listar regras de harmonização (ADMIN) |
| POST / PUT / DELETE | /harmonizacoes[/{id}] | Criar, editar e remover regras (ADMIN) |

O sistema inicia com um conjunto de regras de harmonização e de gêneros musicais pré-cadastrados (seed).

## 6. Requisitos não funcionais
- Autenticação e autorização: JWT com SmallRye JWT, papéis USER e ADMIN protegendo os endpoints
- Tolerância a falhas: SmallRye Fault Tolerance com @Timeout e @Retry nas chamadas externas e @CircuitBreaker no TMDB. @Fallback:
  - perfil-musical indisponível → são retornados títulos populares
  - TMDB falhou → é usado o cache local de títulos
  - MusicBrainz falhou → @Retry apenas para HTTP 503 (até 2 repetições, 2 s de espera, respeitando 1 req/s); esgotadas as tentativas, o artista é salvo sem gêneros e enriquecido depois
- Health checks: SmallRye Health com liveness e readiness (banco de dados e disponibilidade do TMDB)
- Observabilidade e logging: logs estruturados em JSON com identificador de correlação (header X-Correlation-ID) propagado entre os serviços
- Persistência: Hibernate ORM com Panache e um banco PostgreSQL por microsserviço
- Execução: Docker Compose para subir os dois serviços e os dois bancos

## 7. Referências
- Quarkus REST: https://quarkus.io/guides/rest
- Quarkus REST Client: https://quarkus.io/guides/rest-client
- Hibernate ORM with Panache: https://quarkus.io/guides/hibernate-orm-panache
- JWT RBAC: https://quarkus.io/guides/security-jwt
- SmallRye Fault Tolerance: https://quarkus.io/guides/smallrye-fault-tolerance
- SmallRye Health: https://quarkus.io/guides/smallrye-health
- RENTFROW, P. J.; GOLDBERG, L. R.; ZILCA, R. Listening, watching, and reading: the structure and correlates of entertainment preferences. Journal of Personality, v. 79, n. 2, 2011. https://pmc.ncbi.nlm.nih.gov/articles/PMC2964424
- PIMENTEL, C. E.; DONNELLY, E. D. O. P. A relação da preferência musical com os cinco grandes fatores da personalidade. Psicologia: Ciência e Profissão, v. 28, n. 4, p. 696–713, 2008. https://www.scielo.br/j/pcp/a/s8mwS6r7NbB9m5dKQgGYhSc/?lang=pt
- FIGUEIREDO, V. L. S. A relação entre as preferências musicais e a personalidade [...] em estudantes universitários. Dissertação (Mestrado) — Universidade Lusófona, 2015. https://recil.ulusofona.pt/server/api/core/bitstreams/9cda6fb2-8016-4e68-9e5c-d5e532fcf125/content
- BRITO, M. P.; CHEVITARESE, M. J. Preferência musical e fatores de influência: uma breve revisão de literatura. Anais da ABEM. https://abem.mus.br/anais_congresso/v1/papers/1082/public/1082-4499-1-PB.pdf
- TMDB API: https://developer.themoviedb.org/docs
- MusicBrainz API: https://musicbrainz.org/doc/MusicBrainz_API
- Spotify Web API: https://developer.spotify.com/documentation/web-api
