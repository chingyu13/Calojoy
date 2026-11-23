package com.caljoy.unit.service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.caljoy.dto.UserSearchResponse;
import com.caljoy.model.User;
import com.caljoy.repository.LocationRepository;
import com.caljoy.repository.NutritionTargetRepository;
import com.caljoy.repository.UserRepository;
import com.caljoy.service.UserService;

@ExtendWith(MockitoExtension.class)
class UserServiceSearchTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private LocationRepository locationRepository;

    @Mock
    private NutritionTargetRepository nutritionTargetRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UserService userService;

    @Test
    void searchUsersTrimsOneCharacterQueryAndPreservesRepositoryOrder() {
        User first = user(9L, "Zoe", "zoe@example.com");
        User second = user(3L, "Amy", "amy@example.com");
        when(userRepository.searchByNameOrEmail(42L, "a")).thenReturn(List.of(first, second));

        List<UserSearchResponse> result = userService.searchUsers(42L, "  a  ");

        assertAll(
            () -> assertEquals(2, result.size()),
            () -> assertEquals(new UserSearchResponse(9L, "Zoe"), result.get(0)),
            () -> assertEquals(new UserSearchResponse(3L, "Amy"), result.get(1))
        );
        verify(userRepository).searchByNameOrEmail(42L, "a");
        verifyNoMoreInteractions(userRepository);
        verifyNoInteractions(
            locationRepository,
            nutritionTargetRepository,
            passwordEncoder
        );
    }

    private User user(Long id, String name, String email) {
        User user = new User();
        user.setId(id);
        user.setName(name);
        user.setEmail(email);
        return user;
    }
}
