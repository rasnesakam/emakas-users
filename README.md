# emakas-users

emakas-users is an identity and access management service that lets applications sign in users, obtain access tokens, and manage resource-level permissions. The same application serves the Spring Boot REST API and the React admin UI.

## Technology and project structure

| Location | Contents |
| --- | --- |
| `src/main/java/com/emakas/userService` | Java 21, Spring Boot 3.3.4, Spring Security, JPA, and Springdoc OpenAPI |
| `src/main/resources` | Spring configuration and static application files |
| `src/ui` | React, TypeScript, and Vite admin UI |
| `src/test` | Unit tests for JWT, PKCE, and permission evaluation |

A tenant provides the organizational context for users, teams, client applications, and resources. Resource permissions can be assigned to a user, team, or application. A permission definition combines a scope (`self`, `team`, or `global`), an access type (`read`, `write`, or `read_write`), and a resource URI.

## Local setup

You need JDK 21, Node.js 20, npm, PostgreSQL, and OpenSSL to generate the RSA keys. The Gradle Wrapper uses the local npm installation to install UI dependencies, build the UI with Vite, and copy the output to Spring's static files.

Create a local PostgreSQL database and a user with access to it. Generate an RSA key pair in a directory the application can access.

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out jwt-private.pem
openssl pkey -in jwt-private.pem -pubout -out jwt-public.pem
```

Save the example below as `src/main/resources/application-local.yml`. Set environment variables for the database credentials, JWT secret, and key paths. Use `ddl-auto: update` for the local development database.

```yaml
app:
  bootstrap-admin:
    username: "${BOOTSTRAP_ADMIN_USERNAME:admin}"
    password: "${BOOTSTRAP_ADMIN_PASSWORD:}"
  domain: localhost
  redirect_uri: http://localhost:8080/page/callback

java:
  jwt:
    access_expiration: 300

java-jwt:
  secret: ${JWT_SECRET}
  private_key_path: ${JWT_PRIVATE_KEY_PATH}
  public_key_path: ${JWT_PUBLIC_KEY_PATH}
  refresh_expiration: 86400
  id_expiration: 300

spring:
  mvc:
    static-path-pattern: "/**"
  datasource:
    url: jdbc:postgresql://localhost:5432/emakas_users
    username: ${DB_USER}
    password: ${DB_PASSWORD}
  jpa:
    hibernate:
      ddl-auto: update

oidc:
  base-url: http://localhost:8080
  supported-scopes: [openid, profile, email]
  response-types-supported: [code]
  token-endpoint-auth-methods-supported: [client_secret_post]
  id-token-signing-alg-values-supported: [RS256]
  subject-types-supported: [public]
```

Set `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`, and `BOOTSTRAP_ADMIN_PASSWORD` in your environment, then start the project.

```bash
export JWT_PRIVATE_KEY_PATH="$PWD/jwt-private.pem"
export JWT_PUBLIC_KEY_PATH="$PWD/jwt-public.pem"
SPRING_PROFILES_ACTIVE=local ./gradlew bootRun
```

- Admin UI at `http://localhost:8080/page/home`
- Swagger UI at `http://localhost:8080/swagger-ui/index.html`
- OpenAPI JSON at `http://localhost:8080/v3/api-docs`

On first startup, `InitializeRootVariables` creates the core tenant, admin account, team, resources, and first-party OAuth client. It reads `app.bootstrap-admin.username` and `app.bootstrap-admin.password` from `application.yml`. The username defaults to `admin` and can be overridden with `BOOTSTRAP_ADMIN_USERNAME`. Set `BOOTSTRAP_ADMIN_PASSWORD` before initializing an empty database. Use a unique password of at most 72 UTF-8 bytes. The bootstrap settings only apply to the initial setup.

Signed-in users can open **Account** at `/page/account` and change their own password by entering their current password. The new password takes effect for subsequent sign-ins. To sign in from a browser, use HTTPS or a local context that supports the `Secure` attribute on the `AUTH-TOKEN` cookie.

```bash
./gradlew test
./gradlew bootJar
```

## Run with Docker or Kubernetes

Build the image once and supply settings when the container starts. Spring Boot loads
`docker/application.yml` from `/app/config/application.yml` in the image. A placeholder
such as `${DB_URL}` reads a runtime environment variable, and
`${JWT_REFRESH_EXPIRATION_DAYS:7}` uses 7 days by default.

```bash
docker build -t emakas-users .
docker run --rm -p 8080:8080 --env-file ./runtime.env \
  --mount "type=bind,source=$PWD/keys,target=/run/secrets,readonly" \
  emakas-users
```

Set these values in your local `runtime.env` or in your deployment environment.

| Variable | Value |
| --- | --- |
| `DB_URL` | PostgreSQL JDBC URL reachable from the container |
| `DB_USER`, `DB_PASSWORD` | Database credentials |
| `JWT_SECRET` | JWT configuration secret |
| `BOOTSTRAP_ADMIN_USERNAME` | Initial admin username. Defaults to `admin`. |
| `BOOTSTRAP_ADMIN_PASSWORD` | Initial admin password. Required when initializing an empty database. |
| `JWT_PRIVATE_KEY_PATH`, `JWT_PUBLIC_KEY_PATH` | Paths inside the container. Default to `/run/secrets/jwt-private.pem` and `/run/secrets/jwt-public.pem`. |
| `OIDC_BASE_URL` | Public URL of the service, such as `https://iam.example.com` |
| `APP_DOMAIN` | Domain used for the first-party client and resource identifiers. Defaults to `localhost`. |
| `APP_REDIRECT_URI` | First-party callback URL. Defaults to the OIDC base URL plus `/page/callback`. |
| `SERVER_PORT` | Internal HTTP port. Defaults to 8080. |
| `DB_DDL_AUTO` | Defaults to `validate` for a database with its schema already in place. Use `update` to initialize a local development database. |

Mount the RSA PEM files under `/run/secrets` using the key filenames above.
In Kubernetes, set the same variables with the container's `env` or `envFrom`.
Use a ConfigMap for non-secret settings and a Secret for credentials. Mount a
Secret containing the PEM files as a read-only volume at `/run/secrets`. The
complete list of environment variables and defaults is in
[`docker/application.yml`](docker/application.yml).

### Kubernetes example

[`kubernetes/emakas-users.example.yaml`](kubernetes/emakas-users.example.yaml)
deploys the application and a single PostgreSQL instance with a 5 GiB persistent
volume. The example uses the cluster's default StorageClass. Set
`volumeClaimTemplates[].spec.storageClassName` if the cluster requires an
explicit class. Use this example in a development or staging environment. See
[Local setup](#local-setup) for the application's bootstrap account behavior.

Replace the application image with the tag you pushed to your registry and set
`ingressClassName` to an installed IngressClass. Point `iam.emakas.net` at the
Ingress controller and use a TLS certificate that covers it.

Prepare `database.env` with `DB_USER` and `DB_PASSWORD`, and `app.env` with
`JWT_SECRET` and `BOOTSTRAP_ADMIN_PASSWORD`. Generate the RSA PEM files as shown in [Local setup](#local-setup)
and supply the TLS certificate and key for your hostname.

```bash
kubectl create namespace emakas-users
kubectl -n emakas-users create secret generic emakas-database --from-env-file=database.env
kubectl -n emakas-users create secret generic emakas-app --from-env-file=app.env
kubectl -n emakas-users create secret generic emakas-jwt-keys \
  --from-file=jwt-private.pem --from-file=jwt-public.pem
kubectl -n emakas-users create secret tls emakas-ingress-tls --cert=tls.crt --key=tls.key
kubectl apply -f kubernetes/emakas-users.example.yaml
kubectl -n emakas-users rollout status deployment/emakas-users
```

Open `https://iam.emakas.net/page/home`. The example uses `DB_DDL_AUTO=update`
to initialize an empty database.

## OAuth 2.0 and OpenID Connect flow

1. The client redirects the browser to `GET /oauth2/authorize`. The initial request supplies the client UUID and requested scopes. The server creates a login session and redirects the browser to the sign-in page.
2. The sign-in form sends the username, password, and `session_id` to `POST /api/auth/sign-in`. On successful sign-in, the server sets a short-lived `AUTH-TOKEN` cookie and redirects the browser to `GET /oauth2/authorize` with the same `session_id`.
3. The server redirects to the application's registered callback URL with `code` and `state`. The client exchanges the code via `POST /api/token/` with a PKCE verifier or a client secret. If the client requested the `openid` scope, the response includes an ID token.
4. Send the access token in the `Authorization: Bearer <access_token>` header when calling protected APIs. You can try the same calls in Swagger UI by entering the JWT in the **Authorize** dialog.

`POST /api/token/` accepts form-encoded requests for the `authorization_code`, `client_credentials`, and `refresh_token` grants. The refresh grant applies to the user flow. The access token carries the client identity, principal type, audience, and scopes. Separate endpoints serve the tenant-specific OIDC discovery document and the public key for RS256 verification.

## Endpoints

| Area | Routes |
| --- | --- |
| Browser | `GET /`, `GET /page/**` |
| Sign-in and account | `POST /api/auth/sign-in`, `POST /api/auth/sign-up` (501), `DELETE /api/auth/delete/{uuid}` |
| Profile | `UserController` defines profile read and update methods under `/api/user`. Its method annotations also specify `/profile` and `/profile/save`. The route conflict is tracked in the roadmap. |
| OAuth and tokens | `GET /oauth2/authorize`, `POST /api/token/`, `POST /api/token/introspect`, `GET /api/token/verify` |
| OIDC | `GET /.well-known/{tenant-id}/openid-configuration`, `GET /.well-known/jwks.json` |
| Applications | Register applications, list tenant applications, generate client secrets, and look up callback details under `/api/apps`. |
| Teams and memberships | Create teams and list owned teams under `/api/teams`. Look up teams and add members under `/api/members`. |
| Resources and permissions | Manage resources under `/api/resources`. Assign and list permissions under `/api/resource-permissions`. |

See [NEXT_STEPS.md](NEXT_STEPS.md) for prioritized security, setup, and functionality gaps.
