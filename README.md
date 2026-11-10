# zk-webui

A modern, dark-themed **ZooKeeper web UI** built on Spring Boot, with **OpenID Connect single
sign-on (Microsoft Entra ID)**.

It is a ground-up reimplementation of the classic [DeemOpen/zkui](https://github.com/DeemOpen/zkui)
dashboard — same feature set and import/export/REST compatibility, but rebuilt on current
technology: Spring Boot 3, Apache Curator, Bootstrap 5, an interactive lazy-loading tree, and OIDC
instead of the legacy file/LDAP login. zkui is used purely as a behavioural reference; none of its
code is reused.

> **Note** — zkui's source served only as a feature reference. This project shares no code with it.

---

## Highlights

- 🌳 **Interactive tree explorer** — a real, lazy-loading ZooKeeper tree. Expand/collapse nodes and
  browse without full-page reloads; the property pane updates in place via the JSON API.
- 🔐 **OIDC / Entra ID login** — standard authorization-code flow; app roles map to ADMIN / USER.
- ✍️ **Full CRUD** — create nodes & properties, edit values inline, delete nodes/properties.
- 📦 **Import / Export** — the original zkui text format (`/path=name=value`, `-/path` to delete).
  Export is scoped to the selected node; the download is named after it.
- 🔎 **Search** across path, name and value.
- 🕓 **Change history** — every mutation is audited (who / when / what / from where).
- 🔌 **REST APIs** — a clean JSON API (`/api/**`) plus the legacy `/acd/appconfig` shell-script lookup.
- 🛡 **Password masking** — properties named like `*pwd*`/`*password*` are blacklisted for non-admins.
- 📊 **Monitor** — live ZooKeeper `stat` / `envi` per ensemble member.
- 🌙 **Dark, desktop-first UI** — Bootstrap 5 with a custom console theme.

---

## Feature parity with the original

| Capability                              | zkui            | zk-webui                              |
|-----------------------------------------|-----------------|---------------------------------------|
| Framework                               | Jetty + servlets| Spring Boot 3 (Tomcat)                |
| Authentication                          | file / LDAP     | **OIDC / OAuth2 (Entra ID)**          |
| ZooKeeper client                        | raw client      | Apache Curator 5.7 + ZooKeeper 3.9    |
| Views                                   | Freemarker      | Thymeleaf + Bootstrap 5 + vanilla JS  |
| Tree navigation                         | level + ".."    | **full lazy-loading tree, no reloads**|
| Persistence (history)                   | ActiveJDBC + H2 | Spring Data JPA + H2                  |
| Java                                    | 7               | 21                                    |

---

## Quick start (Docker)

```bash
docker compose up --build
# open http://localhost:9090  and click "Sign in with Entra ID"
```

The compose stack runs ZooKeeper, a [mock Entra ID provider](https://github.com/navikt/mock-oauth2-server)
(auto-login, no password — it stands in for real Entra ID), the app, and a Selenium browser used by
the E2E test. The bundled mock issues a token with the `ZKUI.Admin` role, so you land as an admin.

> For browsing from your **host** browser, use the override that points OIDC at a host-reachable
> name: `docker compose -f docker-compose.yml -f docker-compose.manual.yml up -d`.

---

## OIDC / Entra ID

Login uses the OIDC authorization-code flow. The user's app roles come from a configurable token
claim and map to application roles:

| Setting (`zkui.security.*` / env)   | Default       | Purpose                                |
|-------------------------------------|---------------|----------------------------------------|
| `roles-claim` / `ZKUI_ROLES_CLAIM`  | `roles`       | claim listing the user's app roles     |
| `admin-role` / `ZKUI_ADMIN_ROLE`    | `ZKUI.Admin`  | role value granting **ADMIN**          |
| `user-role`  / `ZKUI_USER_ROLE`     | `ZKUI.User`   | role value granting **USER**           |
| `default-user-access`               | `true`        | any authenticated user is at least USER|

### Configuring real Entra ID

1. Register an application in Entra ID; add a web redirect URI
   `https://<your-host>/login/oauth2/code/entra`.
2. Under **App roles**, define `ZKUI.Admin` and `ZKUI.User`, and assign users/groups.
3. Provide the client + issuer via environment variables:

```bash
SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_ENTRA_CLIENT_ID=<application-id>
SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_ENTRA_CLIENT_SECRET=<client-secret>
SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_ENTRA_SCOPE=openid,profile,email
SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_ENTRA_REDIRECT_URI={baseUrl}/login/oauth2/code/{registrationId}
SPRING_SECURITY_OAUTH2_CLIENT_PROVIDER_ENTRA_ISSUER_URI=https://login.microsoftonline.com/<tenant-id>/v2.0
SPRING_SECURITY_OAUTH2_CLIENT_PROVIDER_ENTRA_USER_NAME_ATTRIBUTE=preferred_username
```

The OIDC client registration is supplied per-environment (env vars at runtime, an explicit test
provider for the integration tests) so the app never performs OIDC discovery during testing.

---

## Configuration (`zkui.*`)

All settings (see [`AppProperties`](src/main/java/io/zkwebui/config/AppProperties.java)) are
overridable by environment variable:

| Property                   | Env                         | Default          | Notes                              |
|----------------------------|-----------------------------|------------------|------------------------------------|
| `zkui.zk-server`           | `ZKUI_ZK_SERVER`            | `localhost:2181` | comma-separated ensemble           |
| `zkui.zk-session-timeout-ms`| `ZKUI_ZK_SESSION_TIMEOUT_MS`| `30000`         |                                    |
| `zkui.default-acl`         | `ZKUI_DEFAULT_ACL`          | *(open)*         | JSON ACL for created nodes         |
| `zkui.block-pwd-over-rest` | `ZKUI_BLOCK_PWD_OVER_REST`  | `false`          | mask passwords over `/acd` too     |
| `zkui.scm-repo` / `-path`  | `ZKUI_SCM_REPO` …           | *(empty)*        | import-from-URL defaults           |
| `zkui.login-message`       | `ZKUI_LOGIN_MESSAGE`        | *(prompt)*       | text on the login page             |

---

## REST API

| Method & path                              | Role  | Description                       |
|--------------------------------------------|-------|-----------------------------------|
| `GET /api/nodes?path=/`                    | USER  | folders + leaves at a path        |
| `POST /api/nodes` `{path,name}`            | ADMIN | create a folder node              |
| `POST /api/properties` `{path,name,value}` | ADMIN | create a property                 |
| `PUT /api/properties` `{path,name,value}`  | ADMIN | update a property                 |
| `DELETE /api/nodes?path=`                  | ADMIN | delete a node (recursive)         |
| `DELETE /api/properties?path=`             | ADMIN | delete a property                 |
| `GET /api/search?q=`                       | USER  | search path/name/value            |
| `GET /api/export?path=/`                   | USER  | export a subtree as text          |
| `POST /api/import?overwrite=` (text body)  | ADMIN | import text                       |
| `GET /api/monitor`                         | USER  | ZooKeeper server stats            |
| `GET /acd/appconfig?host=&propNames=`      | none  | legacy read-only property lookup  |

The import/export text format:

```
# comment
/appconfig/dev/app1=db.url=jdbc:mysql://dev-db:3306/app1   # create/update a property
-/appconfig/dev/app1                                        # delete a node
```

---

## Building & testing

```bash
./mvnw verify        # compile + unit + integration tests (needs Docker for Testcontainers)
./run-e2e.sh         # full dockerized end-to-end suite (ZooKeeper + mock OIDC + app + Selenium)
```

Two test layers, both Docker-backed:

1. **Integration tests** — a real ZooKeeper via [Testcontainers](https://testcontainers.com); they
   exercise the REST API, the legacy lookup, password masking, import/export round-trips, security
   (401/403) and the server-rendered pages (`MockMvc` + `oidcLogin()`).
2. **End-to-end** — `docker compose` brings up the whole stack and a real Chromium browser drives the
   **OIDC login → create node → add property → audit history → logout** journey.

### Docker Desktop on WSL2

If Testcontainers reports *"Could not find a valid Docker environment"* (HTTP 400), the Docker
Desktop CLI proxy is rejecting the old default API version. Create `~/.docker-java.properties`:

```properties
DOCKER_HOST=unix:///var/run/docker.sock
api.version=1.44
```

---

## CI

- **GitHub Actions** ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)) — runs the integration
  tests, the end-to-end suite, and builds the Docker image (publishing to GHCR on the default branch).
- **GitLab CI** ([`.gitlab-ci.yml`](.gitlab-ci.yml)) — the same three stages using docker-in-docker;
  pushes the image to the GitLab Container Registry. Requires a privileged (dind-capable) runner.

---

## Architecture

```
io.zkwebui
├── config/        AppProperties, SecurityConfig (OIDC), ZooKeeperConfig (Curator)
├── zk/            ZooKeeperService — all tree/CRUD/search/import/export/ACL logic
├── security/      OidcRoleMapper (claim → ROLE_ADMIN/USER), AuthFacade
├── history/       JPA audit log
├── monitor/       four-letter-word status
├── api/           JSON REST + legacy /acd/appconfig
└── web/           Thymeleaf MVC controllers (explorer, history, monitor, import/export)
```

The front-end is a server-rendered shell (Thymeleaf + Bootstrap 5) whose tree and property pane are
driven client-side by [`home.js`](src/main/resources/static/js/home.js) against the JSON API.

---

## License

[Apache License 2.0](LICENSE) — the same permissive license as upstream zkui.


---

<!-- disclaimer-notice:v1 -->
## ⚖️ Haftungsausschluss / Disclaimer

> **Deutsch**
>
> Diese Software bzw. dieses Hardware-Design wird **unentgeltlich** und **„wie besehen" (as is)**
> bereitgestellt — ohne jede ausdrückliche oder stillschweigende Gewährleistung. Insbesondere
> werden **keine Eigenschaften zugesichert** und **keine Garantie** für Mängelfreiheit, Richtigkeit,
> Vollständigkeit, Aktualität, Verfügbarkeit, handelsübliche Qualität, Eignung für einen bestimmten
> Zweck oder die Nichtverletzung von Rechten Dritter übernommen. Die Nutzung erfolgt **auf eigenes
> Risiko**; die Eignung für den konkreten Einsatz ist vor der Verwendung eigenverantwortlich zu prüfen
> — das gilt besonders beim Ansteuern realer Hardware sowie in sicherheits- oder betriebskritischen
> Umgebungen.
>
> Eine Haftung des Autors für Schäden gleich welcher Art, die aus der Nutzung oder Nichtnutzbarkeit
> entstehen, ist — soweit gesetzlich zulässig — ausgeschlossen.
>
> **Unberührt** bleibt die zwingende gesetzliche Haftung: für Vorsatz und grobe Fahrlässigkeit, für
> die schuldhafte Verletzung von Leben, Körper oder Gesundheit, nach dem Produkthaftungsgesetz sowie
> aus einer ausdrücklich übernommenen Garantie. Ergänzend gelten die Haftungserleichterungen der
> §§ 521, 523, 524 BGB für die unentgeltliche Überlassung.
>
> Dies ist Freizeit-/Open-Source-Arbeit; es besteht **kein Anspruch auf Support, Wartung oder
> Weiterentwicklung**, und das Projekt kann jederzeit geändert oder eingestellt werden. Genannte
> Produkt- und Markennamen gehören ihren jeweiligen Inhabern; es besteht **keine Verbindung zu,
> Billigung durch oder Partnerschaft mit** diesen Unternehmen.

> **English**
>
> This software / hardware design is provided **free of charge** and **"as is"**, without warranty of
> any kind, express or implied. In particular, **no warranties and no guaranteed characteristics** are
> given — including, without limitation, merchantability, fitness for a particular purpose, correctness,
> accuracy, completeness, availability, or non-infringement. **Use is at your own risk**; you are
> responsible for verifying suitability for your intended use before relying on it, especially when
> driving real hardware or in safety- or mission-critical environments.
>
> To the maximum extent permitted by applicable law, the author shall **not be liable** for any damages
> whatsoever arising from the use of, or inability to use, this work.
>
> Mandatory statutory liability remains **unaffected** (under German law: liability for intent and gross
> negligence, for culpable injury to life, body or health, under the Product Liability Act, and from any
> expressly given guarantee).
>
> This is a hobby / open-source project with **no obligation of support, maintenance or further
> development**, and it may be changed or discontinued at any time. All product and brand names are the
> property of their respective owners; this project is **not affiliated with, endorsed, or sponsored by**
> them.

The applicable open-source license (see [`LICENSE`](./LICENSE)) governs use, reproduction and
distribution. In case of any conflict between this notice and the `LICENSE`, the `LICENSE` prevails.
