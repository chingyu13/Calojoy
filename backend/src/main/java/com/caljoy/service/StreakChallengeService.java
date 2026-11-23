package com.caljoy.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.model.StreakChallenge;
import com.caljoy.model.User;
import com.caljoy.model.enums.StreakChallengeReward;
import com.caljoy.model.enums.StreakChallengeStatus;
import com.caljoy.repository.StreakChallengeRepository;

@Service
public class StreakChallengeService {

    private final StreakChallengeRepository streakChallengeRepository;
    private final UserService userService;
    private final XpService xpService;

    public StreakChallengeService(
            StreakChallengeRepository streakChallengeRepository,
            UserService userService,
            XpService xpService) {

        this.streakChallengeRepository = streakChallengeRepository;
        this.userService = userService;
        this.xpService = xpService;
    }

    @Transactional
    public StreakChallenge newStreak(
            Long userId,
            Long appStreakTarget) {

        StreakChallengeReward.fromTargetDays(appStreakTarget)
            .orElseThrow(() ->
                new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "No XP reward configured for a "
                        + appStreakTarget + "-day streak challenge."
                )
            );

        // Locking the user row makes two simultaneous accepts run one after the
        // other, so the second one sees the first one's challenge below.
        User user = userService.requireUserForUpdate(userId);

        // One challenge at a time: refuse instead of failing the running one.
        // getStreakChallenge first expires a challenge whose streak already broke.
        if (getStreakChallenge(userId) != null) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Finish your current challenge before starting another."
            );
        }

        LocalDate today = LocalDate.now();

        StreakChallenge streakChallenge = new StreakChallenge();
        streakChallenge.setUser(user);
        streakChallenge.setStartedAt(today);
        streakChallenge.setAppLastActiveDate(null);
        streakChallenge.setAppStreakTarget(appStreakTarget);
        streakChallenge.setStatus(StreakChallengeStatus.ONGOING);
        streakChallenge.setCompletedAt(null);

        return streakChallengeRepository.save(streakChallenge);
    }

    @Transactional
    public StreakChallenge getStreakChallenge(Long userId) {

        StreakChallenge streakChallenge = streakChallengeRepository
            .findFirstByUser_IdAndStatusOrderByStartedAtDesc(
                userId,
                StreakChallengeStatus.ONGOING
            )
            .orElse(null);

        if (streakChallenge == null) {
            return null;
        }

        LocalDate today = LocalDate.now();
        LocalDate lastActiveDate =
            streakChallenge.getAppLastActiveDate();

        if (lastActiveDate == null
                && today.isAfter(streakChallenge.getStartedAt())) {

            streakChallenge.setStatus(StreakChallengeStatus.FAILED);

        } else if (lastActiveDate != null
                && !today.isBefore(lastActiveDate.plusDays(2))) {

            streakChallenge.setStatus(StreakChallengeStatus.FAILED);
        }

        // Return no current challenge if it has expired.
        if (streakChallenge.getStatus() != StreakChallengeStatus.ONGOING) {
            return null;
        }

        return streakChallenge;
    }

    @Transactional
    public List<StreakChallenge> getStreakChallenges(Long userId) {

        List<StreakChallenge> streakChallenges =
            streakChallengeRepository
                .findByUser_IdOrderByStartedAtDesc(userId);

        LocalDate today = LocalDate.now();

        for (StreakChallenge streakChallenge : streakChallenges) {
            if (streakChallenge.getStatus()
                    != StreakChallengeStatus.ONGOING) {
                continue;
            }

            LocalDate lastActiveDate =
                streakChallenge.getAppLastActiveDate();

            if (lastActiveDate == null
                    && today.isAfter(streakChallenge.getStartedAt())) {

                streakChallenge.setStatus(
                    StreakChallengeStatus.FAILED);

            } else if (lastActiveDate != null
                    && !today.isBefore(lastActiveDate.plusDays(2))) {

                streakChallenge.setStatus(
                    StreakChallengeStatus.FAILED);
            }
        }

        return streakChallenges;
    }

    @Transactional
    public void updateStreak(Long userId) {

        StreakChallenge streakChallenge =
            getStreakChallenge(userId);

        if (streakChallenge == null
                || streakChallenge.getStatus()
                    != StreakChallengeStatus.ONGOING) {
            return;
        }

        LocalDate today = LocalDate.now();

        streakChallenge.setAppLastActiveDate(today);

        LocalDate targetDate = streakChallenge.getStartedAt()
            .plusDays(streakChallenge.getAppStreakTarget() - 1);

        if (targetDate.equals(today)) {

            streakChallenge.setStatus(
                StreakChallengeStatus.COMPLETED);

            streakChallenge.setCompletedAt(today);

            xpService.updateStreakXp(
                streakChallenge.getUser(),
                today,
                streakChallenge.getAppStreakTarget()
            );
        }
    }
}
