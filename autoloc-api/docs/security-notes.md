# Security notes

AutoLoc uses Spring Security with HTTP Basic authentication and role-based authorization.
The configuration is in `fr.ece.autoloc.config.SecurityConfig`. The demo endpoints are in `SecurityDemoController`.

## Authentication and authorization

- Authentication answers "who are you?". The client sends a username and password, and Spring Security checks them against the known users.
- Authorization answers "are you allowed to do this?". Once the user is known, Spring Security compares the user's roles with the rule for the requested route.

## Route rules

| Rule | Access |
|---|---|
| `/actuator/health`, `/actuator/prometheus` | Everyone, so that Prometheus can scrape the metrics (see `monitoring-notes.md`) |
| `/api/public/**` | Everyone, no login needed |
| `/api/admin/**` | Role `ADMIN` only |
| `/api/**` | Role `USER` or `ADMIN` |
| Any other request | Any authenticated user |

Rules are evaluated in the order they are declared, and the first match wins. `/api/admin/report` also matches the broader `/api/**` pattern. If `/api/**` came first, it would match, a `USER` would be accepted, and the admin rule would never be reached. Specific rules therefore go before general ones.

## Results

Tested with HTTP Basic credentials against the running application:

| Request | Anonymous | `student` (USER) | `admin` (ADMIN) |
|---|---|---|---|
| `GET /api/public/ping` | 200 | 200 | 200 |
| `GET /api/hello` | 401 | 200 | 200 |
| `GET /api/admin/report` | 401 | 403 | 200 |

A wrong password on `/api/hello` also returns 401.

Postman screenshots:

- `screenshots/postman-200-public-ping.png`: `GET /api/public/ping` without authentication, 200.
- `screenshots/postman-401-hello-anonymous.png`: `GET /api/hello` without authentication, 401.
- `screenshots/postman-403-admin-report-student.png`: `GET /api/admin/report` as `student`, 403.

## 401 and 403

- `401 Unauthorized` means the request is not authenticated: no credentials were sent, or they are wrong. The server does not know who is calling. Logging in can fix it.
- `403 Forbidden` means the caller is authenticated but does not have the required role. `student` is recognised, but is not an `ADMIN`. Sending the same credentials again will not help.

## Password encoding

Passwords are encoded with `BCryptPasswordEncoder` and never kept as plain text.

- BCrypt is a one-way hash. The original password cannot be computed back from the stored value, so a leak of the user store does not directly reveal the passwords.
- Each hash includes a random salt, so two users with the same password get different hashes, and precomputed tables of hashes are useless.
- BCrypt is slow on purpose and its cost can be raised over time, which makes brute-force guessing expensive.

At login, Spring Security hashes the submitted password with the stored salt and compares the result to the stored hash.

## Limits of in-memory users

The two accounts (`student` with role `USER`, `admin` with role `ADMIN`) are created by `InMemoryUserDetailsManager` at startup. This is enough for a classroom exercise: there is nothing to install and the behaviour is easy to predict. It is not suitable for production:

- Usernames and passwords are written in the source code and committed to Git.
- Adding a user or changing a password requires a code change and a redeploy.
- Users are lost at each restart, and every instance of the application has its own copy.
- There is no registration, password reset, account locking or audit trail.

The sample credentials are for this exercise only.

## Loading users and roles from MySQL

To move from in-memory users to the database, the project would need:

1. A user entity (for example `Utilisateur`) with a username, a BCrypt-encoded password and an enabled flag, plus a role entity or enum linked to it.
2. A Spring Data repository with a `findByUsername` method.
3. A custom `UserDetailsService` bean that loads the user through this repository and converts it to a Spring Security `UserDetails`, with the roles mapped to authorities. It replaces the `InMemoryUserDetailsManager` bean.
4. The same `PasswordEncoder` bean, used both when a user is created (to encode the password before saving) and at login.

Spring's `JdbcUserDetailsManager` is an alternative that works with a predefined `users` / `authorities` schema.

## CSRF

The demo endpoints are read-only `GET` routes, so the default CSRF protection is left unchanged. It must be reviewed before adding state-changing endpoints (`POST`, `PUT`, `DELETE`) that are called from a browser.
