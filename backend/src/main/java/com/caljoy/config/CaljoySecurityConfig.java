package com.caljoy.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;


import jakarta.servlet.http.HttpServletRequest;

import static org.springframework.security.config.Customizer.withDefaults;


@SuppressWarnings("null")
@Configuration
public class CaljoySecurityConfig {
    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    public SecurityFilterChain filterChain(
            HttpSecurity http,
            @Value("${server.servlet.session.cookie.secure:false}") boolean secureCookies) throws Exception {
        http
            .authorizeHttpRequests(auth ->
                auth
                    .requestMatchers(HttpMethod.POST, "/user").permitAll()
                    // hands out the XSRF-TOKEN cookie before login (CsrfController)
                    .requestMatchers(HttpMethod.GET, "/csrf").permitAll()
                    // Railway healthcheck (railway.toml); the AI routes need a session
                    .requestMatchers(HttpMethod.GET, "/food/health").permitAll()
                    // without this, any error on a permitAll route (e.g. a 409 on
                    // register) is re-dispatched to /error and answered as 401
                    .requestMatchers("/error").permitAll()
                    .requestMatchers("/admin/**").hasRole("ADMIN")
                    .anyRequest().authenticated()
            )
            // 401 without "WWW-Authenticate: Basic", so the browser does not
            // pop up its own sign-in window. curl -u still works.
            .httpBasic(basic -> basic.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .formLogin(withDefaults())
            .logout(withDefaults())
            .cors(withDefaults())
            // The session cookie rides along on every request, so a state change must
            // echo the XSRF-TOKEN cookie back as X-XSRF-TOKEN (apiClient.ts does this).
            // A request with its own Basic header (curl -u) needs no token: another
            // site cannot make the browser send that header, and it is checked anyway.
            .csrf(csrf -> csrf
                .spa()
                .csrfTokenRepository(csrfTokenRepository(secureCookies))
                .ignoringRequestMatchers(CaljoySecurityConfig::hasBasicCredentials));


        return http.build();
    }

    // The SPA reads this cookie from JavaScript, so it cannot be HttpOnly. It
    // follows the session cookie's Secure flag (SESSION_COOKIE_SECURE on Railway).
    static CsrfTokenRepository csrfTokenRepository(boolean secure) {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieCustomizer(cookie -> cookie.sameSite("Lax").secure(secure));
        return repository;
    }

    private static boolean hasBasicCredentials(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        return header != null && header.regionMatches(true, 0, "Basic ", 0, 6);
    }


    @Bean
    @Order(1)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    public SecurityFilterChain h2ConsoleFilterChain(HttpSecurity http) throws Exception {
        http
            .securityMatcher(
                "/h2-console/**",
                "/swagger-ui.html",
                "/swagger-ui/**",
                "/v3/api-docs/**")
            .authorizeHttpRequests(auth ->
                auth.anyRequest().permitAll()
            )
            .csrf(CsrfConfigurer::disable)
            .headers(headers ->
                headers.frameOptions(frame ->
                    frame.sameOrigin()
                )
            );

        return http.build();
    }



    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
