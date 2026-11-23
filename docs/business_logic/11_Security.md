## User Authentication

User authentication primarily works using **Spring Security**, this way there’s no need to implement our own authentication system.

First, the user has to register, which sends a `POST` request to `/users` with the email and password. Then, the user has to log in via **form login** (to `/login`), or the user can choose to use **HTTP Basic Authentication** to access a protected resource.

![Authentication diagram](../images/spring-security.png)

The above diagram shows what happens when a user accesses a protected resource:

1. The **filter chain** specifies which resources are protected.
2. If a resource is protected, authentication is delegated to the **AuthenticationManager**.
3. The `AuthenticationManager` calls the authentication provider's `authenticate()` method.
4. By default, Spring Security uses **DaoAuthenticationProvider**.
5. `DaoAuthenticationProvider` then queries the **UserDetailsService** for the user's details.
6. We write a custom `UserDetailsService` to return the password stored in the database for a given username.
7. The provider then checks whether the supplied password (either through login or HTTP Basic Authentication) matches the hashed password in the database.
8. To perform this check, the provider uses the **PasswordEncoder**. In our implementation, this is used to hash the supplied password and compare it against the stored hash.
9. If the passwords match, the authentication is successful.

The overall flow is therefore:

```mermaid
flowchart TD
    A[User] --> B[Protected Resource]
    B --> C[Security Filter Chain]
    C --> D[AuthenticationManager]
    D --> E[DaoAuthenticationProvider]
    E --> F[UserDetailsService]
    F --> G[Database]
    E --> H[PasswordEncoder]
    H --> I[Authentication Successful]
```
