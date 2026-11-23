# ADR-001: Keep HTTP Basic, but without the browser's sign-in popup


| Date          | 2026-09-21                                                          |
| ------------- | ------------------------------------------------------------------- |
| Decider       | Jeannie                                                             |
| Related Files | `backend/src/main/java/com/caljoy/config/CaljoySecurityConfig.java` |


## Why

The React app signs in with a **session cookie** (`JSESSIONID` from `formLogin`, `POST /login`). The backend team tests the API with **HTTP Basic** (`curl -u email:password ...`), which is much easier than carrying a cookie around. We want both.

With `.httpBasic(withDefaults())`, every `401` carries `WWW-Authenticate: Basic`. Browsers treat that header as "show the native Sign in dialog", so on load the app's session check (`GET /api/user`) popped the browser dialog up over the React `/login` page.

The popup comes from that header, not from Basic Auth itself.

## Decision

Keep Winston's `httpBasic` + `formLogin` setup, and change only the Basic entry point:

```java
.httpBasic(basic -> basic.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
```

`HttpStatusEntryPoint` answers a bare `401` with no `WWW-Authenticate` header. The frontend treats that as signed out and routes to `/login`.

(An earlier version of this ADR removed `httpBasic` entirely. That broke `curl -u` for the backend team, so it was reverted to this smaller change.)

## Consequences

- Opening the app shows the React login page, never the browser dialog.
- `curl -u email:password` works again against protected routes.
- A wrong Basic password also gets a bare `401`, so it cannot trigger the dialog either.
- Opening an API URL directly in the address bar (`Accept: text/html`) still redirects to Spring's default login page, same as before. The SPA never does this: its requests send `Accept: application/json` or `*/*`.
- `BasicAuthApiTest` checks all of the above.
