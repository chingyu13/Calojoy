package com.caljoy.service;

import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.caljoy.model.User;
import com.caljoy.repository.UserRepository;

// this supplies the UserDetailsService needed by SpringSecurity
@Service
public class JpaUserDetailsService implements UserDetailsService {
    private final UserRepository userRepository;

    public JpaUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public User loadUserByUsername(String loginIdentifier) throws UsernameNotFoundException {
        User user = 
            userRepository
            .findByEmailOrUsername(loginIdentifier, loginIdentifier)
            .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        return user;
    }
}
