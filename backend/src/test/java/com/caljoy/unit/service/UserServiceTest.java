package com.caljoy.unit.service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.dto.ProfileRequest;
import com.caljoy.dto.UserRegistrationRequest;
import com.caljoy.model.Location;
import com.caljoy.model.NutritionTarget;
import com.caljoy.model.User;
import com.caljoy.model.enums.NutritionGoal;
import com.caljoy.model.enums.Gender;
import com.caljoy.repository.LocationRepository;
import com.caljoy.repository.NutritionTargetRepository;
import com.caljoy.repository.UserRepository;
import com.caljoy.service.UserService;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long CITY_ID = 10L;
    private static final String PASSWORD = "password123";
    private static final String ENCODED_PASSWORD = "encoded-password";
    private static final LocalDate DATE_OF_BIRTH = LocalDate.of(1990, 1, 15);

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
    void getNutritionTargetsReadsTheHistoryOldestFirst() {
        List<NutritionTarget> history = List.of(new NutritionTarget(), new NutritionTarget());
        when(nutritionTargetRepository.findByUserIdOrderByCalculatedAtAsc(USER_ID))
            .thenReturn(history);

        assertEquals(history, userService.getNutritionTargets(USER_ID));
    }

    @Test
    void createUserNormalizesEmailEncodesPasswordAndSavesUser() {
        UserRegistrationRequest request = new UserRegistrationRequest(
            "  New.User@Example.COM  ",
            PASSWORD
        );
        when(userRepository.existsByEmail("new.user@example.com")).thenReturn(false);
        when(passwordEncoder.encode(PASSWORD)).thenReturn(ENCODED_PASSWORD);
        when(userRepository.save(any(User.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        User result = userService.createUser(request);

        assertAll(
            () -> assertEquals("new.user@example.com", result.getEmail()),
            () -> assertEquals(ENCODED_PASSWORD, result.getPassword())
        );
        verify(userRepository).existsByEmail("new.user@example.com");
        verify(passwordEncoder).encode(PASSWORD);
        verify(userRepository).save(result);
    }

    @Test
    void createUserRejectsExistingEmailWithoutEncodingOrSaving() {
        UserRegistrationRequest request = new UserRegistrationRequest(
            " Existing@Example.COM ",
            PASSWORD
        );
        when(userRepository.existsByEmail("existing@example.com")).thenReturn(true);

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> userService.createUser(request)
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(userRepository).existsByEmail("existing@example.com");
        verify(userRepository, never()).save(any());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void requireUserReturnsCurrentManagedUser() {
        User user = new User();
        user.setId(USER_ID);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        User result = userService.requireUser(USER_ID);

        assertSame(user, result);
        verify(userRepository).findById(USER_ID);
        verifyNoMoreInteractions(userRepository);
    }

    @Test
    void requireUserRejectsMissingCurrentUserAsUnauthorized() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> userService.requireUser(USER_ID)
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        verify(userRepository).findById(USER_ID);
        verifyNoMoreInteractions(userRepository);
    }

    @Test
    void requireUserForUpdateLoadsTheUserWithARowLock() {
        User user = new User();
        user.setId(USER_ID);
        when(userRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(user));

        assertSame(user, userService.requireUserForUpdate(USER_ID));
        verify(userRepository).findByIdForUpdate(USER_ID);
        verifyNoMoreInteractions(userRepository);
    }

    @Test
    void requireUserForUpdateRejectsMissingCurrentUserAsUnauthorized() {
        when(userRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> userService.requireUserForUpdate(USER_ID)
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
    }

    @Test
    void getProfileReturnsFreshlyLoadedCurrentUser() {
        User user = new User();
        user.setId(USER_ID);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        User result = userService.getProfile(USER_ID);

        assertSame(user, result);
        verify(userRepository).findById(USER_ID);
    }

    @Test
    void saveProfileRejectsUnsupportedCityBeforeLoadingUser() {
        ProfileRequest request = profileRequest(
            "new-user",
            Gender.MALE,
            DATE_OF_BIRTH,
            180.0,
            80.0
        );
        when(locationRepository.findById(CITY_ID)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> userService.saveProfile(USER_ID, request)
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(locationRepository).findById(CITY_ID);
        verifyNoInteractions(userRepository, nutritionTargetRepository);
    }

    @Test
    void saveProfileRejectsMissingCurrentUserBeforeCheckingUsername() {
        ProfileRequest request = profileRequest(
            "new-user",
            Gender.MALE,
            DATE_OF_BIRTH,
            180.0,
            80.0
        );
        Location city = location();
        when(locationRepository.findById(CITY_ID)).thenReturn(Optional.of(city));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> userService.saveProfile(USER_ID, request)
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        verify(locationRepository).findById(CITY_ID);
        verify(userRepository).findById(USER_ID);
        verifyNoMoreInteractions(userRepository);
        verifyNoInteractions(nutritionTargetRepository);
    }

    @Test
    void saveProfileRejectsUsernameOwnedByAnotherUser() {
        ProfileRequest request = profileRequest(
            "taken-user",
            Gender.MALE,
            DATE_OF_BIRTH,
            180.0,
            80.0
        );
        User user = user(
            "current-user",
            Gender.FEMALE,
            DATE_OF_BIRTH,
            180.0,
            80.0
        );
        when(locationRepository.findById(CITY_ID)).thenReturn(Optional.of(location()));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(userRepository.existsByUsername("taken-user")).thenReturn(true);

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> userService.saveProfile(USER_ID, request)
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(userRepository).existsByUsername("taken-user");
        verify(userRepository, never()).save(any());
        verifyNoInteractions(nutritionTargetRepository);
    }

    @Test
    void saveProfileWithAvailableUsernameMapsFieldsAndCalculatesMaleTarget() {
        ProfileRequest request = profileRequest(
            "available-user",
            Gender.MALE,
            DATE_OF_BIRTH,
            180.0,
            80.0
        );
        User user = user(
            "old-user",
            Gender.FEMALE,
            DATE_OF_BIRTH,
            request.heightCm(),
            request.weightKg()
        );
        Location city = stubSuccessfulProfileSave(user, request, false);

        User result = userService.saveProfile(USER_ID, request);

        assertSame(user, result);
        assertAll(
            () -> assertEquals("Test User", result.getName()),
            () -> assertEquals("available-user", result.getUsername()),
            () -> assertEquals("0400000000", result.getMobile()),
            () -> assertEquals(Gender.MALE, result.getBioGender()),
            () -> assertEquals(DATE_OF_BIRTH, result.getDateOfBirth()),
            () -> assertEquals(180.0, result.getHeightCm()),
            () -> assertEquals(80.0, result.getWeightKg()),
            () -> assertSame(city, result.getCity())
        );
        NutritionTarget target = captureSavedNutritionTarget();
        assertNutritionTargetMatches(target, request);
        assertSame(target, result.getNutritionTarget());
        assertEquals(target.getCalculatedAt(), result.getLatestNutritionAt());
        verify(userRepository).existsByUsername("available-user");
        verify(userRepository).save(user);
    }

    @Test
    void saveProfileAllowsSameUsernameAndCalculatesFemaleTargetForGenderChange() {
        ProfileRequest request = profileRequest(
            "same-user",
            Gender.FEMALE,
            DATE_OF_BIRTH,
            165.0,
            60.0
        );
        User user = user(
            "same-user",
            Gender.MALE,
            DATE_OF_BIRTH,
            request.heightCm(),
            request.weightKg()
        );
        stubSuccessfulProfileSave(user, request, true);

        User result = userService.saveProfile(USER_ID, request);

        NutritionTarget target = captureSavedNutritionTarget();
        assertNutritionTargetMatches(target, request);
        assertEquals(Gender.FEMALE, result.getBioGender());
        verify(userRepository).existsByUsername("same-user");
        verify(userRepository).save(user);
    }

    @Test
    void saveProfileRecalculatesNutritionWhenOnlyDateOfBirthChanges() {
        LocalDate changedDateOfBirth = DATE_OF_BIRTH.minusYears(1);
        ProfileRequest request = profileRequest(
            "same-user",
            Gender.MALE,
            changedDateOfBirth,
            180.0,
            80.0
        );
        User user = user(
            "same-user",
            request.bioGender(),
            DATE_OF_BIRTH,
            request.heightCm(),
            request.weightKg()
        );
        stubSuccessfulProfileSave(user, request, false);

        userService.saveProfile(USER_ID, request);

        NutritionTarget target = captureSavedNutritionTarget();
        assertEquals(changedDateOfBirth, user.getDateOfBirth());
        assertNutritionTargetMatches(target, request);
        verify(userRepository).save(user);
    }

    @Test
    void saveProfileRecalculatesNutritionWhenOnlyHeightChanges() {
        Double currentHeight = Double.valueOf("179.0");
        ProfileRequest request = profileRequest(
            "same-user",
            Gender.MALE,
            DATE_OF_BIRTH,
            180.0,
            80.0
        );
        User user = user(
            "same-user",
            request.bioGender(),
            request.dateOfBirth(),
            currentHeight,
            request.weightKg()
        );
        stubSuccessfulProfileSave(user, request, false);

        userService.saveProfile(USER_ID, request);

        NutritionTarget target = captureSavedNutritionTarget();
        assertEquals(180.0, user.getHeightCm());
        assertNutritionTargetMatches(target, request);
        verify(userRepository).save(user);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void saveProfilePreservesTargetForEqualValuesInDistinctDoubleObjects(boolean distinctHeight) {
        Double currentHeight = Double.valueOf("180.0");
        Double currentWeight = Double.valueOf("80.0");
        Double requestedHeight = distinctHeight ? Double.valueOf("180.0") : currentHeight;
        Double requestedWeight = distinctHeight ? currentWeight : Double.valueOf("80.0");
        assertEquals(currentHeight, requestedHeight);
        assertEquals(currentWeight, requestedWeight);
        if (distinctHeight) {
            assertNotSame(currentHeight, requestedHeight);
        } else {
            assertNotSame(currentWeight, requestedWeight);
        }

        ProfileRequest request = profileRequest(
            "same-user",
            Gender.MALE,
            DATE_OF_BIRTH,
            requestedHeight,
            requestedWeight
        );
        User user = user(
            "same-user",
            request.bioGender(),
            request.dateOfBirth(),
            currentHeight,
            currentWeight
        );
        NutritionTarget originalTarget = new NutritionTarget();
        LocalDateTime originalTimestamp = LocalDateTime.of(2026, 9, 1, 8, 0);
        originalTarget.setCalculatedAt(originalTimestamp);
        user.setNutritionTarget(originalTarget);
        user.setLatestNutritionAt(originalTimestamp);
        when(locationRepository.findById(CITY_ID)).thenReturn(Optional.of(location()));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(userRepository.existsByUsername(request.username())).thenReturn(false);

        // Let an unwanted recalculation finish so assertions expose the write, not a null mock return.
        lenient().when(nutritionTargetRepository.save(any(NutritionTarget.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        User result = userService.saveProfile(USER_ID, request);

        assertSame(user, result);
        assertSame(originalTarget, result.getNutritionTarget());
        assertSame(originalTimestamp, result.getLatestNutritionAt());
        verifyNoInteractions(nutritionTargetRepository);
        verify(userRepository).save(user);
    }

    @Test
    void saveProfileUpdatesOnlyNonNutritionFieldsWithoutCreatingAnotherTarget() {
        ProfileRequest request = new ProfileRequest(
            "  Updated Name  ", "updated-user", "  0499999999  ",
            Gender.MALE, DATE_OF_BIRTH, 180.0, 80.0, CITY_ID, null
        );
        User user = user("old-user", Gender.MALE, DATE_OF_BIRTH,
            Double.valueOf("180.0"), Double.valueOf("80.0"));
        NutritionTarget originalTarget = new NutritionTarget();
        LocalDateTime originalTimestamp = LocalDateTime.of(2026, 9, 1, 8, 0);
        originalTarget.setCalculatedAt(originalTimestamp);
        user.setNutritionTarget(originalTarget);
        user.setLatestNutritionAt(originalTimestamp);
        Location city = location();
        when(locationRepository.findById(CITY_ID)).thenReturn(Optional.of(city));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(userRepository.existsByUsername(request.username())).thenReturn(false);

        // This stub is deliberately unused when the no-recalculation requirement is satisfied.
        lenient().when(nutritionTargetRepository.save(any(NutritionTarget.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        User result = userService.saveProfile(USER_ID, request);

        assertAll(
            () -> assertSame(user, result),
            () -> assertEquals("Updated Name", result.getName()),
            () -> assertEquals("updated-user", result.getUsername()),
            () -> assertEquals("0499999999", result.getMobile()),
            () -> assertSame(city, result.getCity()),
            () -> assertSame(originalTarget, result.getNutritionTarget()),
            () -> assertSame(originalTimestamp, result.getLatestNutritionAt())
        );
        verify(userRepository).save(user);
        verifyNoInteractions(nutritionTargetRepository);
    }

    @Test
    void saveProfileRecalculatesNutritionWhenOnlyWeightChanges() {
        ProfileRequest request = profileRequest("same-user", Gender.MALE, DATE_OF_BIRTH, 180.0, 81.0);
        User user = user("same-user", request.bioGender(), request.dateOfBirth(), request.heightCm(), 80.0);
        stubSuccessfulProfileSave(user, request, false);

        User result = userService.saveProfile(USER_ID, request);

        NutritionTarget target = captureSavedNutritionTarget();
        assertEquals(81.0, result.getWeightKg());
        assertNutritionTargetMatches(target, request);
        assertSame(target, result.getNutritionTarget());
        assertEquals(target.getCalculatedAt(), result.getLatestNutritionAt());
        verify(userRepository).save(user);
    }

    @Test
    void saveProfileRecalculatesNutritionWhenOnlyGoalChanges() {
        ProfileRequest base = profileRequest("same-user", Gender.MALE, DATE_OF_BIRTH, 180.0, 80.0);
        ProfileRequest request = new ProfileRequest(
            base.name(), base.username(), base.mobile(), base.bioGender(),
            base.dateOfBirth(), base.heightCm(), base.weightKg(), base.cityId(),
            NutritionGoal.LOSE_WEIGHT
        );
        // Legacy user with no stored goal counts as NUTRITION_BALANCE
        User user = user("same-user", request.bioGender(), request.dateOfBirth(), 180.0, 80.0);
        stubSuccessfulProfileSave(user, request, false);

        User result = userService.saveProfile(USER_ID, request);

        NutritionTarget target = captureSavedNutritionTarget();
        assertEquals(NutritionGoal.LOSE_WEIGHT, result.getGoal());
        assertNutritionTargetMatches(target, request);
        assertEquals(128.0, target.getDailyProteinG());
    }

    private Location stubSuccessfulProfileSave(
            User user,
            ProfileRequest request,
            boolean usernameExists) {
        Location city = location();
        when(locationRepository.findById(CITY_ID)).thenReturn(Optional.of(city));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(userRepository.existsByUsername(request.username())).thenReturn(usernameExists);
        when(nutritionTargetRepository.save(any(NutritionTarget.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        return city;
    }

    private NutritionTarget captureSavedNutritionTarget() {
        ArgumentCaptor<NutritionTarget> captor = ArgumentCaptor.forClass(NutritionTarget.class);
        verify(nutritionTargetRepository).save(captor.capture());
        return captor.getValue();
    }

    private void assertNutritionTargetMatches(
            NutritionTarget target,
            ProfileRequest request) {
        int age = Period.between(request.dateOfBirth(), LocalDate.now()).getYears();
        double weightKg = request.weightKg();
        double heightCm = request.heightCm();
        double bmr;
        if (request.bioGender() == Gender.MALE) {
            bmr = 10 * weightKg + 6.25 * heightCm - 5 * age + 5;
        } else {
            bmr = 10 * weightKg + 6.25 * heightCm - 5 * age - 161;
        }
        NutritionGoal goal = NutritionGoal.orDefault(request.goal());
        double dailyCalories = Math.round(bmr * 1.2 * goal.intakeFactor);
        double weeklyBurn = Math.round(dailyCalories * goal.weeklyBurnShare * 7);
        double dailyProtein = Math.round(weightKg * goal.proteinPerKg * 100.0) / 100.0;
        double dailyFat = Math.round(dailyCalories * goal.fatShare / 9 * 100.0) / 100.0;
        double dailyCarbs = Math.round(
            (dailyCalories - dailyProtein * 4 - dailyFat * 9) / 4 * 100.0
        ) / 100.0;

        assertAll(
            () -> assertEquals(USER_ID, target.getUserId()),
            () -> assertNotNull(target.getCalculatedAt()),
            () -> assertFalse(target.getCalculatedAt().isAfter(LocalDateTime.now())),
            () -> assertEquals(weeklyBurn, target.getWeeklyCalorieBurnTargetKcal()),
            () -> assertEquals(dailyCalories, target.getDailyCalorieIntakeTargetKcal()),
            () -> assertEquals(dailyProtein, target.getDailyProteinG()),
            () -> assertEquals(dailyFat, target.getDailyFatG()),
            () -> assertEquals(dailyCarbs, target.getDailyCarbsG())
        );
    }

    private ProfileRequest profileRequest(
            String username,
            Gender gender,
            LocalDate dateOfBirth,
            Double heightCm,
            Double weightKg) {
        return new ProfileRequest(
            "  Test User  ",
            username,
            "  0400000000  ",
            gender,
            dateOfBirth,
            heightCm,
            weightKg,
            CITY_ID,
            null
        );
    }

    private User user(
            String username,
            Gender gender,
            LocalDate dateOfBirth,
            Double heightCm,
            Double weightKg) {
        User user = new User();
        user.setId(USER_ID);
        user.setUsername(username);
        user.setBioGender(gender);
        user.setDateOfBirth(dateOfBirth);
        user.setHeightCm(heightCm);
        user.setWeightKg(weightKg);
        return user;
    }

    private Location location() {
        Location location = new Location();
        location.setCityId(CITY_ID);
        location.setCity("Sydney");
        location.setCountry("Australia");
        location.setTimezone("Australia/Sydney");
        return location;
    }
}
