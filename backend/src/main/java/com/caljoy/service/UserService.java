package com.caljoy.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.util.List;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.dto.ProfileRequest;
import com.caljoy.dto.UserSearchResponse;
import com.caljoy.dto.UserRegistrationRequest;
import com.caljoy.model.Location;
import com.caljoy.model.NutritionTarget;
import com.caljoy.model.User;
import com.caljoy.model.enums.Gender;
import com.caljoy.model.enums.NutritionGoal;
import com.caljoy.repository.LocationRepository;
import com.caljoy.repository.NutritionTargetRepository;
import com.caljoy.repository.UserRepository;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final LocationRepository locationRepository;
    private final NutritionTargetRepository nutritionTargetRepository;
    private final PasswordEncoder passwordEncoder;
    private final XpService xpService;

    public UserService(
        UserRepository userRepository,
        LocationRepository locationRepository,
        NutritionTargetRepository nutritionTargetRepository,
        PasswordEncoder passwordEncoder,
        XpService xpService
    ) {
        this.userRepository = userRepository;
        this.locationRepository = locationRepository;
        this.nutritionTargetRepository = nutritionTargetRepository;
        this.passwordEncoder = passwordEncoder;
        this.xpService = xpService;
    }

    @Transactional
    public User createUser(UserRegistrationRequest request) {
        String email = request.email().trim().toLowerCase();

        if (userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "That email is already registered."
            );
        }

        User user = new User();
        user.setEmail(email);
        user.setUsername(usernameFromEmail(email));
        user.setPassword(passwordEncoder.encode(request.password()));

        return userRepository.save(user);
    }

    /** Username column is VARCHAR(25); prefer full email, else local-part, else truncate. */
    static String usernameFromEmail(String email) {
        if (email.length() <= 25) {
            return email;
        }
        int at = email.indexOf('@');
        String local = at > 0 ? email.substring(0, at) : email;
        return local.length() <= 25 ? local : local.substring(0, 25);
    }

    // The session principal is a detached snapshot from login time, so profile
    // reads and writes always go through a freshly loaded, managed User.
    public User requireUser(Long userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Please sign in again to continue."
            ));
    }

    // Same, but holds the user's row lock until the caller's transaction ends, so
    // "check, then insert" rules per user (one ongoing streak challenge) run one at a time.
    public User requireUserForUpdate(Long userId) {
        return userRepository.findByIdForUpdate(userId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Please sign in again to continue."
            ));
    }

    @Transactional(readOnly = true)
    public User getProfile(Long userId) {
        return requireUser(userId);
    }

    // The profile picture is cosmetic, so it saves on its own and never touches targets.
    // Colours, moods and the rest unlock by level (AvatarRules); the default face is always allowed.
    @Transactional
    public User saveAvatar(Long userId, String avatar) {
        User user = requireUser(userId);
        if (avatar == null || avatar.isBlank()) {
            user.setAvatar(null);
            return userRepository.save(user);
        }

        int needed = AvatarRules.levelNeeded(avatar, xpService.getLevel(userId));
        if (needed > 0) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Reach level " + needed + " to unlock that look."
            );
        }

        user.setAvatar(avatar);
        return userRepository.save(user);
    }

    // Every target ever calculated for the user, oldest first
    @Transactional(readOnly = true)
    public List<NutritionTarget> getNutritionTargets(Long userId) {
        return nutritionTargetRepository.findByUserIdOrderByCalculatedAtAsc(userId);
    }

    @Transactional(readOnly = true)
    public List<UserSearchResponse> searchUsers(
        Long currentUserId,
        String query
    ) {
        return userRepository
            .searchByNameOrEmail(currentUserId, query.trim())
            .stream()
            .map(UserSearchResponse::from)
            .toList();
    }

    private NutritionTarget createNutritionTarget(
        Long userId,
        ProfileRequest request,
        NutritionGoal goal
    ) {
        LocalDate today = LocalDate.now();

        int age = Period.between(
            request.dateOfBirth(),
            today
        ).getYears();

        double weightKg = request.weightKg();
        double heightCm = request.heightCm();

        double bmr;

        if (request.bioGender() == Gender.MALE) {
            bmr = 10 * weightKg
                + 6.25 * heightCm
                - 5 * age
                + 5;
        } else {
            bmr = 10 * weightKg
                + 6.25 * heightCm
                - 5 * age
                - 161;
        }

        // Maintenance is BMR * 1.2; the goal scales it and picks the ratios
        double dailyCalorieIntakeTargetKcal =
            Math.round(bmr * 1.2 * goal.intakeFactor);

        double weeklyCalorieBurnTargetKcal =
            Math.round(
                dailyCalorieIntakeTargetKcal * goal.weeklyBurnShare * 7
            );

        double dailyProteinG =
            Math.round(weightKg * goal.proteinPerKg * 100.0) / 100.0;

        double dailyFatG =
            Math.round(
                dailyCalorieIntakeTargetKcal * goal.fatShare / 9 * 100.0
            ) / 100.0;

        double dailyCarbsG =
            Math.round(
                (dailyCalorieIntakeTargetKcal
                - dailyProteinG * 4
                - dailyFatG * 9) / 4
                * 100.0
            ) / 100.0;

        NutritionTarget target = new NutritionTarget();

        target.setUserId(userId);

        // Needed since CreationTimestamp doesn't work
        target.setCalculatedAt(LocalDateTime.now());

        target.setWeeklyCalorieBurnTargetKcal(
            weeklyCalorieBurnTargetKcal
        );

        target.setDailyCalorieIntakeTargetKcal(
            dailyCalorieIntakeTargetKcal
        );

        target.setDailyProteinG(dailyProteinG);
        target.setDailyFatG(dailyFatG);
        target.setDailyCarbsG(dailyCarbsG);

        return nutritionTargetRepository.save(target);
    }

    @Transactional
    public User saveProfile(
        Long userId,
        ProfileRequest request
    ) {
        Location city = locationRepository.findById(request.cityId())
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Choose a supported city."
            ));

        User user = requireUser(userId);

        // Default username to email when the client omits it (first profile save).
        String username = request.username() == null || request.username().isBlank()
            ? usernameFromEmail(user.getEmail())
            : request.username().trim();
        if (userRepository.existsByUsername(username)
                && !username.equals(user.getUsername())) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "That username is already in use."
            );
        }

        NutritionGoal goal = request.goal() != null
            ? request.goal()
            : NutritionGoal.orDefault(user.getGoal());

        boolean nutritionInputsChanged =
            NutritionGoal.orDefault(user.getGoal()) != goal
            || user.getBioGender() != request.bioGender()
            || !user.getDateOfBirth().equals(request.dateOfBirth())
            || !Objects.equals(user.getHeightCm(), request.heightCm())
            || !Objects.equals(user.getWeightKg(), request.weightKg());

        user.setName(request.name().trim());
        user.setUsername(username);
        user.setMobile(
            request.mobile() == null || request.mobile().isBlank()
                ? null
                : request.mobile().trim()
        );
        user.setBioGender(request.bioGender());
        user.setDateOfBirth(request.dateOfBirth());
        user.setHeightCm(request.heightCm());
        user.setWeightKg(request.weightKg());
        user.setGoal(goal);
        user.setCity(city);

        if (nutritionInputsChanged) {
            NutritionTarget nutritionTarget =
                createNutritionTarget(userId, request, goal);

            user.setLatestNutritionAt(
                nutritionTarget.getCalculatedAt()
            );

            user.setNutritionTarget(nutritionTarget);
        }

        userRepository.save(user);

        return user;
    }
}
