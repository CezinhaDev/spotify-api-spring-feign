# Passo a Passo — Consumir a API do Spotify em Java (Spring Boot + OpenFeign)

Este README mostra, passo a passo, como configurar um projeto Spring Boot para consumir a **Spotify Web API** usando **Spring Cloud OpenFeign** para chamadas HTTP declarativas. Inclui: autenticação (Client Credentials), exemplos de Feign clients, serviço para obter o token, e um controller de exemplo.

---

## Sumário

1. Pré-requisitos
2. Registrar aplicação no Spotify (Client ID / Client Secret)
3. Criar projeto Spring Boot (dependências)
4. Configurações (`application.yml` / `application.properties`)
5. Feign Clients (Auth + Spotify API)
6. Serviço de autenticação (cache do token)
7. Controller de exemplo
8. Testes (curl / Postman)
9. Boas práticas e observações

---

## 1. Pré-requisitos

* Java 17+ (ou versão compatível com seu Spring Boot)
* Maven ou Gradle
* Conta no [Spotify Developer Dashboard](https://developer.spotify.com/dashboard) (crie um app para obter `CLIENT_ID` e `CLIENT_SECRET`)
* IDE (IntelliJ, VS Code, etc.)

---

## 2. Registrar aplicação no Spotify

1. Acesse o Spotify Developer Dashboard.
2. Clique em **Create an App** e preencha dados.
3. Copie `Client ID` e `Client Secret` — você usará isso no `application.properties` ou via variáveis de ambiente.

> `Client Credentials Flow` é suficiente para endpoints que **não** precisam de consentimento de usuário (ex.: pesquisa, detalhes de álbuns, artistas). Para endpoints que acessam dados do usuário (playlists privadas, follow), use o Authorization Code Flow.

---

## 3. Criar projeto Spring Boot (ex.: Maven)

No `pom.xml` inclua (trecho mínimo):

```xml
<dependencies>
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-web</artifactId>
    </dependency>

    <dependency>
        <groupId>org.springframework.cloud</groupId>
        <artifactId>spring-cloud-starter-openfeign</artifactId>
    </dependency>

    <!-- Opcional: Lombok para reduzir boilerplate -->
    <dependency>
        <groupId>org.projectlombok</groupId>
        <artifactId>lombok</artifactId>
        <optional>true</optional>
    </dependency>

    <!-- Jackson já vem com spring-boot-starter-web -->
</dependencies>
```

Não esqueça de configurar a versão do Spring Cloud BOM (dependendo da versão do Spring Boot que você usa).

---

## 4. Configurações

Recomendo usar variáveis de ambiente para `CLIENT_ID` e `CLIENT_SECRET`.

`application.yml` (exemplo):

```yaml
spotify:
  client:
    id: ${SPOTIFY_CLIENT_ID:}
    secret: ${SPOTIFY_CLIENT_SECRET:}
```

Ou `application.properties`:

```
spotify.client.id=${SPOTIFY_CLIENT_ID:}
spotify.client.secret=${SPOTIFY_CLIENT_SECRET:}
```

No sistema operacional setar `SPOTIFY_CLIENT_ID` e `SPOTIFY_CLIENT_SECRET` para não versionar segredos.

---

## 5. Feign Clients

Crie dois Feign clients: um para obter o token (`accounts.spotify.com`) e outro para chamar a API (`api.spotify.com`).

### `AuthSpotifyClient` (token endpoint)

```java
package com.seu.pacote.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "auth-spotify-client", url = "https://accounts.spotify.com")
public interface AuthSpotifyClient {

    @PostMapping(value = "/api/token", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    TokenResponse getToken(@RequestHeader("Authorization") String authorization,
                           @RequestBody MultiValueMap<String, String> form);
}
```

> Observe: enviamos `Authorization: Basic <base64(client_id:client_secret)>` e o body `grant_type=client_credentials` como `application/x-www-form-urlencoded`.

### `SpotifyClient` (exemplo: albums)

```java
package com.seu.pacote.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "spotify-client", url = "https://api.spotify.com")
public interface SpotifyClient {

    @GetMapping("/v1/albums/{id}")
    Album getAlbum(@PathVariable("id") String id, @RequestHeader("Authorization") String authorization);
}
```

Crie DTOs `TokenResponse` e `Album` com os campos que você precisa.

`TokenResponse` mínimo:

```java
public class TokenResponse {
    @JsonProperty("access_token")
    private String accessToken;

    @JsonProperty("token_type")
    private String tokenType;

    @JsonProperty("expires_in")
    private Long expiresIn;

    // getters e setters
}
```

---

## 6. Serviço de autenticação (com cache do token)

Como o token de Client Credentials tem validade (ex.: 1h), faça cache em memória para evitar chamadas repetidas:

```java
@Service
public class SpotifyAuthService {

    private final AuthSpotifyClient authSpotifyClient;
    private final String clientId;
    private final String clientSecret;

    private volatile String cachedToken;
    private volatile long expiresAt = 0L; // epoch millis

    public SpotifyAuthService(AuthSpotifyClient authSpotifyClient,
                              @Value("${spotify.client.id}") String clientId,
                              @Value("${spotify.client.secret}") String clientSecret) {
        this.authSpotifyClient = authSpotifyClient;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public synchronized String getBearerToken() {
        long now = System.currentTimeMillis();
        if (cachedToken != null && now < expiresAt) {
            return cachedToken;
        }

        String credentials = clientId + ":" + clientSecret;
        String basic = Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");

        TokenResponse resp = authSpotifyClient.getToken("Basic " + basic, form);

        String token = resp.getTokenType() + " " + resp.getAccessToken();
        this.cachedToken = token;
        this.expiresAt = now + (resp.getExpiresIn() - 30) * 1000; // margem de 30s
        return token;
    }
}
```

---

## 7. Controller de exemplo

```java
@RestController
@RequestMapping("/albums")
public class AlbumController {

    private final SpotifyAuthService authService;
    private final SpotifyClient spotifyClient;

    public AlbumController(SpotifyAuthService authService, SpotifyClient spotifyClient) {
        this.authService = authService;
        this.spotifyClient = spotifyClient;
    }

    @GetMapping("/{id}")
    public Album getAlbum(@PathVariable String id) {
        String bearer = authService.getBearerToken();
        return spotifyClient.getAlbum(id, bearer);
    }
}
```

---

## 8. Testes (curl / Postman)

Supondo que a aplicação rode em `http://localhost:8080`:

```bash
# Exemplo para buscar álbum via seu endpoint local
curl http://localhost:8080/albums/{albumId}
```

Se quiser testar diretamente o token (sem usar a app):

```bash
curl -X POST "https://accounts.spotify.com/api/token" \
  -H "Authorization: Basic <BASE64(client_id:client_secret)>" \
  -H "Content-Type: application/x-www-form-urlencoded" \
  -d "grant_type=client_credentials"
```

---

## 9. Boas práticas e observações

* **Segurança:** não versionar `client_secret`. Utilize variáveis de ambiente, um cofre de segredos (Vault, AWS Secrets Manager), ou credenciais do CI.
* **Cache do token:** importante para evitar limites de requisição e latência.
* **Reintentar/Tratamento de erros:** trate 401/429 e implemente backoff/exponential retry quando necessário.
* **Scopes / Authorization Code Flow:** se precisar de dados do usuário (playlists privadas, criar playlists, seguir artistas), implemente o Authorization Code Flow e use o token de usuário.
* **Rate limits:** Spotify aplica limites. Considere implementar uma política de retry e backoff.

---

## 10. Recursos úteis

* Spotify Web API — Authorization: [https://developer.spotify.com/documentation/general/guides/authorization](https://developer.spotify.com/documentation/general/guides/authorization)
* Spotify Web API — Endpoints: [https://developer.spotify.com/documentation/web-api/](https://developer.spotify.com/documentation/web-api/)

---

## Conclusão

Este README te dá o passo a passo para começar a consumir a Spotify Web API com Spring Boot e OpenFeign. Se quiser, posso:

* Gerar o projeto inicial (estruturas de pacotes e classes) automaticamente.
* Adicionar exemplo do Authorization Code Flow (fluxo de login do usuário).
* Criar DTOs completos para `Album`, `Artist`, `Track` com base na resposta real da API.

Boa sorte — e se quiser, quero ver seu projeto (pode mandar o repositório) e eu te ajudo a integrar!
