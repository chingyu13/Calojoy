package com.caljoy.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.caljoy.model.User;
import com.caljoy.repository.UserRepository;

// Creates the admin login on startup (username "admin"); signs in at /admin5619
@Component
@ConditionalOnProperty("caljoy.admin.password")
@ConditionalOnProperty(name = "caljoy.admin.enabled", havingValue = "true", matchIfMissing = true)
public class AdminAccount implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String password;

    public AdminAccount(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${caljoy.admin.password}") String password) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.existsByUsername("admin")) {
            return;
        }
        User admin = new User();
        admin.setUsername("admin");
        admin.setEmail("admin@calojoy.app");
        admin.setPassword(passwordEncoder.encode(password));
        admin.setAdmin(true);
        userRepository.save(admin);
    }
}
