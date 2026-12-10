# Protect a CoilBase Jex API with OAuth2 JWT access tokens

This Java 21 example uses CoilBase Jex 0.1.0 (Jex 3.6) and Nimbus JOSE + JWT 10.11.1. An explicit Jex filter
authenticates requests with a trusted issuer’s keys. The reports route checks authorization separately.

| Route | Access |
| --- | --- |
| `GET /public` | Public |
| `GET /protected` | Valid JWT access token for this API |
| `GET /reports` | Valid token with the exact `reports:read` scope |

## Run locally

Install JDK 21 or later, Maven 3.9 or later, Git, and curl.

```sh
git clone https://github.com/PVRLabs/experiments.git
cd experiments/java/coilbase/oauth2-recipe
mvn test
```

The tests generate signing keys, start a local JWKS server, and call the application over loopback. Maven downloads
dependencies on the first build. Use `mvn -o test` once they are cached.

To try the routes without an account, run the test fixture in one terminal. It publishes the public key on loopback and
writes a disposable token valid for 15 minutes to a local file.

```sh
umask 077
mvn test-compile exec:java -Dexec.classpathScope=test \
  -Dexec.mainClass=pvrlabs.experiments.oauth2.LocalIssuer \
  -Dexec.args='19091 target/demo-token'
```

After the fixture prints its JWKS URL, start the API in another terminal from the same directory.

```sh
export OAUTH2_ISSUER=https://test-issuer.example
export OAUTH2_AUDIENCE=https://reports.example
export OAUTH2_JWKS_URL=http://127.0.0.1:19091/jwks
export OAUTH2_JWS_ALGORITHM=RS256
export PORT=8080
mvn compile exec:java
```

In a third terminal from the same directory, try the public route, a rejection, and the authenticated routes.

```sh
curl -isS http://127.0.0.1:8080/public
curl -isS http://127.0.0.1:8080/protected
curl -isS -H "Authorization: Bearer $(cat target/demo-token)" http://127.0.0.1:8080/protected
curl -isS -H "Authorization: Bearer $(cat target/demo-token)" http://127.0.0.1:8080/reports
```

The expected statuses are `200`, `401`, `200`, and `200`. Stop the API and test fixture with Ctrl+C.

## Configure an issuer

Set `OAUTH2_ISSUER` to the issuer configured for your API, `OAUTH2_AUDIENCE` to the API’s audience, and
`OAUTH2_JWKS_URL` to the issuer’s trusted HTTPS key endpoint. The loopback HTTP exception is for the local fixture.
`OAUTH2_JWS_ALGORITHM` defaults to `RS256` and also accepts `RS384` or `RS512`. The server binds to `127.0.0.1`
and `PORT` defaults to `8080`.

The filter expects an RFC 9068-style access token with the `at+jwt` or `application/at+jwt` type. It requires
`sub`, `iat`, `jti`, `client_id` and `exp` plus the configured issuer and audience, and allows 30 seconds of
skew for expiration and optional `nbf`. Check your provider’s access-token profile before adapting the example.
Use OAuth2 access tokens for API calls. OIDC ID tokens are for the client’s sign-in flow. Opaque tokens require
introspection. [RFC 9068](https://www.rfc-editor.org/rfc/rfc9068)

## Request handling

[AccessTokenFilter](src/main/java/pvrlabs/experiments/oauth2/AccessTokenFilter.java) uses one Nimbus processor and cached JWKS source.
The source caches keys for five minutes, can fetch on an unknown key ID, and rate-limits upstream refreshes. The application uses
configured key URLs, disables redirects for key retrieval, and sets connection, read, and response-size bounds.

- Missing or invalid credentials return `401` with a Bearer challenge.
- A valid token without the reports scope returns `403` with `insufficient_scope`.
- An upstream key-fetch failure returns `503` when the request needs that fetch. A matching key in a still-valid cache can continue to serve requests.

The local HTTP tests cover signature and claim checks, clock skew, scope, key rotation, outages, and the public route.
Rotation and outage fixtures disable refresh rate limiting to exercise fetches deterministically. Hosted provider
behavior, browser login, and outbound token acquisition were outside this verification. See the
[CoilBase OAuth2 guide](https://github.com/PVRLabs/coilbase/blob/main/docs/oauth2.md) for those integration patterns.

On the Mac-hosted 512 MiB Linux VM, mean application RSS was **73.67 MiB** for the baseline and **81.97 MiB**
with JWT validation and JWKS caching initialized, an increase of **8.30 MiB (+11.3%)** across two runs per
configuration. See the [footprint report](footprint/README.md) for the readings and method.
