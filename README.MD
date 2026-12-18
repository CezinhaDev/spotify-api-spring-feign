# Spotify API — Spring Boot + OpenFeign

Aplicação Spring Boot que consome a **Spotify Web API** usando **Spring Cloud OpenFeign** para chamadas HTTP declarativas. O projeto autentica na Spotify pelo fluxo **Client Credentials** e expõe um endpoint local que lista os lançamentos recentes (new releases) retornados pela API.

## Como funciona

1. O `AuthSpotifyClient` (Feign) chama `POST https://accounts.spotify.com/api/token` com `grant_type=client_credentials` para obter o token de acesso.
2. O `AlbumSpotifyClient` (Feign) chama `GET https://api.spotify.com/v1/browse/new-releases` com o header `Authorization: Bearer <token>`.
3. O `AlbumController` orquestra as duas chamadas e devolve a lista de álbuns (id, nome e data de lançamento).

O fluxo Client Credentials é suficiente para endpoints que não precisam de consentimento do usuário, como os lançamentos recentes. Para dados do usuário (playlists privadas, seguir artistas etc.) seria necessário o fluxo Authorization Code.

## Tecnologias

- Java 21
- Spring Boot 3.5.6 (Spring Web)
- Spring Cloud 2025.0.0 — OpenFeign
- Maven (com Maven Wrapper)

Este projeto não usa banco de dados.

## Pré-requisitos

- JDK 21
- Conta no [Spotify Developer Dashboard](https://developer.spotify.com/dashboard) com um app criado, para obter o **Client ID** e o **Client Secret**

## Configuração das credenciais

> **Atenção:** no estado atual do código, as credenciais da Spotify estão definidas diretamente no `AlbumController`. Antes de usar ou divulgar o projeto, **revogue/regenere essas credenciais** no Spotify Developer Dashboard (elas já foram versionadas) e passe a lê-las de variáveis de ambiente, por exemplo `SPOTIFY_CLIENT_ID` e `SPOTIFY_CLIENT_SECRET`, sem versionar nenhum segredo.

## Como rodar

1. Clone o repositório:

   ```bash
   git clone https://github.com/CezinhaDev/spotify-api-spring-feign.git
   cd spotify-api-spring-feign
   ```

2. Configure as credenciais da Spotify conforme a seção acima.

3. Execute a aplicação:

   ```bash
   ./mvnw spring-boot:run
   ```

A aplicação ficará disponível em `http://localhost:8080`.

## Endpoint

| Método | Rota | Descrição |
| --- | --- | --- |
| `GET` | `/spotify/api/albums` | Lista os lançamentos recentes da Spotify (id, nome e data de lançamento de cada álbum) |

Exemplo:

```bash
curl http://localhost:8080/spotify/api/albums
```

## Estrutura do projeto

```text
src/main/java/tech/api/spotify/
├── Cliente/    → Feign clients (AuthSpotifyClient, AlbumSpotifyClient) e DTOs
├── controller/ → AlbumController (endpoint local)
└── SpotifyApplication.java
```

## Referências

- [Spotify Web API — Authorization](https://developer.spotify.com/documentation/general/guides/authorization)
- [Spotify Web API — Endpoints](https://developer.spotify.com/documentation/web-api/)
