# ADR-001: Session login and HTTP Basic without browser authentication prompts

- Status: Accepted
- Date: 2026-09-21
- Implementation: `backend/src/main/java/com/caljoy/config/CaljoySecurityConfig.java`

## Context

The React application uses Spring Security form login and a session cookie.
HTTP Basic is also supported for direct API clients. A default Basic entry point
adds a `WWW-Authenticate: Basic` header to unauthorized responses, which causes
browsers to show a native authentication dialog during the frontend's initial
session check.

## Decision

Retain form login and HTTP Basic. Configure the Basic entry point to return a
bare 401 response:

```java
.httpBasic(basic -> basic.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
```

The frontend treats an unauthorized session check as a signed-out state and
renders its own login screen. Session-authenticated changes use CSRF tokens.
Requests carrying explicit Basic credentials follow the corresponding security
configuration.

## Consequences

- The SPA controls the sign-in experience without a native browser dialog.
- Direct clients can continue to authenticate with HTTP Basic.
- Invalid Basic credentials receive a 401 without an authentication challenge header.
- Direct HTML navigation to protected API paths can still use Spring's form-login redirect behavior.
- `BasicAuthApiTest` covers the authentication entry-point behavior.
