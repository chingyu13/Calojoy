package com.caljoy.unit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.model.User;
import com.caljoy.repository.LocationRepository;
import com.caljoy.repository.NutritionTargetRepository;
import com.caljoy.repository.UserRepository;
import com.caljoy.service.UserService;
import com.caljoy.service.XpService;

@ExtendWith(MockitoExtension.class)
class UserServiceAvatarTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private LocationRepository locationRepository;

    @Mock
    private NutritionTargetRepository nutritionTargetRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private XpService xpService;

    @InjectMocks
    private UserService userService;

    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(42L);
        when(userRepository.findById(42L)).thenReturn(Optional.of(user));
        lenient().when(userRepository.save(any(User.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void saveAvatarStoresThePickWithoutTouchingTargets() {
        when(xpService.getLevel(42L)).thenReturn(5);

        User saved = userService.saveAvatar(42L, "proud:pink:-0.5,0");

        assertEquals("proud:pink:-0.5,0", saved.getAvatar());
        verifyNoInteractions(nutritionTargetRepository, locationRepository);
    }

    @Test
    void saveAvatarTreatsBlankAsTheDefaultFaceAtAnyLevel() {
        user.setAvatar("calm:yellow:0,0");

        assertNull(userService.saveAvatar(42L, "  ").getAvatar());
        verifyNoInteractions(xpService);
    }

    // Each row: the avatar, the lowest level that may save it
    @ParameterizedTest
    @CsvSource({
        "'calm:yellow:0,0', 1",
        "'excited:yellow:0,0', 1",
        "'curious:coral:0,0', 2",
        "'calm:mint:0,0', 2",
        "'proud:yellow:0,0', 3",
        "'surprised:mint:0,0', 3",
        "'sleepy:purple:0,0', 4",
        "'x0123abcz:yellow:0,0', 4",
        "'calm:#a1b2c3:0,0', 5",
        "'calm:yellow:0.5,-0.25', 5",
        "'calm:rainbow:0,0', 6",
    })
    void eachOptionUnlocksAtItsLevel(String avatar, int level) {
        when(xpService.getLevel(42L)).thenReturn(level);
        assertEquals(avatar, userService.saveAvatar(42L, avatar).getAvatar());

        if (level > 1) {
            when(xpService.getLevel(42L)).thenReturn(level - 1);
            user.setAvatar(null);
            ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> userService.saveAvatar(42L, avatar)
            );
            assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
            assertTrue(error.getReason().contains("level " + level));
        }
    }

    @Test
    void aLockedPickIsRejectedEvenWhenItWasSavedBefore() {
        user.setAvatar("x0123abcz:#a1b2c3:0.5,0");
        when(xpService.getLevel(42L)).thenReturn(1);

        assertThrows(ResponseStatusException.class, () -> userService.saveAvatar(42L, "x0123abcz:#a1b2c3:0.5,0"));
        verify(userRepository, never()).save(any(User.class));
    }
}
