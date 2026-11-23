package com.caljoy.integration.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import com.caljoy.model.User;
import com.caljoy.repository.UserRepository;

@DataJpaTest
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void existsByEmailReturnsTrueForExistingEmail() {

        User user = new User();
        user.setEmail("alice@example.com");
        user.setPassword("password");

        userRepository.save(user);

        assertTrue(
            userRepository.existsByEmail("alice@example.com")
        );
    }

    @Test
    void findByEmailOrUsernameFindsUserByEmail() {
        User user = saveUser(
            "login-email@example.com",
            "login-email-user",
            "Email Login"
        );
        entityManager.clear();

        User result = userRepository.findByEmailOrUsername(
            "login-email@example.com",
            "login-email@example.com"
        ).orElseThrow();

        assertEquals(user.getId(), result.getId());
        assertEquals("login-email-user", result.getUsername());
    }

    @Test
    void findByEmailOrUsernameFindsUserByUsername() {
        User user = saveUser(
            "login-username@example.com",
            "username-login",
            "Username Login"
        );
        entityManager.clear();

        User result = userRepository.findByEmailOrUsername(
            "username-login",
            "username-login"
        ).orElseThrow();

        assertEquals(user.getId(), result.getId());
        assertEquals("login-username@example.com", result.getEmail());
    }

    @Test
    void findByEmailOrUsernameReturnsEmptyForUnknownIdentifier() {
        saveUser(
            "known@example.com",
            "known-user",
            "Known User"
        );
        entityManager.clear();

        assertTrue(
            userRepository.findByEmailOrUsername(
                "unknown",
                "unknown"
            ).isEmpty()
        );
    }

    @Test
    void searchByNameOrEmailIsCaseInsensitiveAndExcludesCurrentUser() {
        User current = saveUser(
            "current@example.com",
            "current-user",
            "Alice Current"
        );
        User expected = saveUser(
            "smith@example.com",
            "alice-smith",
            "Alice Smith"
        );
        User unrelated = saveUser(
            "bob@example.com",
            "bob-jones",
            "Bob Jones"
        );
        entityManager.clear();

        List<User> result = userRepository.searchByNameOrEmail(
            current.getId(),
            "aLiCe"
        );

        assertEquals(Set.of(expected.getId()), ids(result));
        assertEquals(Set.of("smith@example.com"), emails(result));
        assertFalse(ids(result).contains(current.getId()));
        assertFalse(ids(result).contains(unrelated.getId()));
    }

    @Test
    void searchByNameOrEmailMatchesEmailAndExcludesNullName() {
        User current = saveUser(
            "search-current@example.com",
            "search-current",
            "Search Current"
        );
        User expected = saveUser(
            "special.target@example.com",
            "email-match",
            "Email Match"
        );
        User nullName = saveUser(
            "another.target@example.com",
            "null-name",
            null
        );
        User unrelated = saveUser(
            "unrelated@example.com",
            "unrelated",
            "Unrelated User"
        );
        entityManager.clear();

        List<User> result = userRepository.searchByNameOrEmail(
            current.getId(),
            "TARGET"
        );

        assertEquals(Set.of(expected.getId()), ids(result));
        assertEquals(Set.of("special.target@example.com"), emails(result));
        assertFalse(ids(result).contains(nullName.getId()));
        assertFalse(ids(result).contains(unrelated.getId()));
    }

    private User saveUser(String email, String username, String name) {
        User user = new User();
        user.setEmail(email);
        user.setUsername(username);
        user.setName(name);
        user.setPassword("encoded-password");
        return userRepository.saveAndFlush(user);
    }

    private Set<Long> ids(List<User> users) {
        return users.stream().map(User::getId).collect(Collectors.toSet());
    }

    private Set<String> emails(List<User> users) {
        return users.stream().map(User::getEmail).collect(Collectors.toSet());
    }
}
