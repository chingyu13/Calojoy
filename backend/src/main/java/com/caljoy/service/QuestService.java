package com.caljoy.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.dto.QuestRequest;
import com.caljoy.dto.QuestResponse;
import com.caljoy.model.Quest;
import com.caljoy.model.QuestTarget;
import com.caljoy.model.User;
import com.caljoy.model.XpTransaction;
import com.caljoy.model.enums.QuestAction;
import com.caljoy.model.enums.XpSourceType;
import com.caljoy.repository.ActivityLogRepository;
import com.caljoy.repository.QuestRepository;
import com.caljoy.repository.QuestTargetRepository;
import com.caljoy.repository.UserRepository;
import com.caljoy.repository.XpTransactionRepository;

@Service
public class QuestService {

    private final QuestRepository questRepository;
    private final QuestTargetRepository questTargetRepository;
    private final UserRepository userRepository;
    private final ActivityLogRepository activityLogRepository;
    private final XpTransactionRepository xpTransactionRepository;
    private final JdbcTemplate jdbc;

    public QuestService(
            QuestRepository questRepository,
            QuestTargetRepository questTargetRepository,
            UserRepository userRepository,
            ActivityLogRepository activityLogRepository,
            XpTransactionRepository xpTransactionRepository,
            JdbcTemplate jdbc) {
        this.questRepository = questRepository;
        this.questTargetRepository = questTargetRepository;
        this.userRepository = userRepository;
        this.activityLogRepository = activityLogRepository;
        this.xpTransactionRepository = xpTransactionRepository;
        this.jdbc = jdbc;
    }

    @Transactional
    public QuestResponse send(QuestRequest request) {
        List<User> users = request.targetSql() == null || request.targetSql().isBlank()
            ? userRepository.findByNameIsNotNull()
            : userRepository.findAllById(userIdsFrom(request.targetSql()));

        if (users.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No users matched.");
        }

        LocalDateTime now = LocalDateTime.now();
        Quest quest = new Quest();
        quest.setAction(request.action());
        quest.setPoints(request.points());
        quest.setCreatedAt(now);
        quest.setExpiresAt(now.plusMinutes(request.minutes()));
        questRepository.save(quest);

        for (User user : users) {
            QuestTarget target = new QuestTarget();
            target.setQuest(quest);
            target.setUser(user);
            questTargetRepository.save(target);
        }

        return QuestResponse.from(quest, (long) users.size(), 0L);
    }

    // The admin's own query; the first column must be user ids
    private List<Long> userIdsFrom(String sql) {
        if (!sql.trim().toLowerCase().startsWith("select")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only a SELECT query is allowed.");
        }
        try {
            return jdbc.queryForList(sql, Long.class);
        } catch (DataAccessException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Query failed: " + e.getMostSpecificCause().getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<QuestResponse> recent() {
        return questRepository.findTop20ByOrderByCreatedAtDesc().stream()
            .map(quest -> QuestResponse.from(
                quest,
                questTargetRepository.countByQuestId(quest.getId()),
                questTargetRepository.countByQuestIdAndCompletedAtIsNotNull(quest.getId())))
            .toList();
    }

    // Quests the user can still claim
    @Transactional(readOnly = true)
    public List<QuestResponse> open(Long userId) {
        return questTargetRepository
            .findByUserIdAndCompletedAtIsNullAndQuestExpiresAtAfter(userId, LocalDateTime.now())
            .stream()
            .map(target -> QuestResponse.from(target.getQuest(), null, null))
            .toList();
    }

    @Transactional
    public QuestResponse claim(Long userId, Long questId) {
        QuestTarget target = questTargetRepository.findByQuestIdAndUserId(questId, userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quest not found."));
        Quest quest = target.getQuest();
        LocalDateTime now = LocalDateTime.now();

        if (target.getCompletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You already claimed this quest.");
        }
        if (now.isAfter(quest.getExpiresAt())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This quest has expired.");
        }
        if (quest.getAction() == QuestAction.WALK_30_MIN
                && !activityLogRepository.existsByUserIdAndActivityReferenceActivityNameAndDetail2ValueGreaterThanEqualAndCreatedAtBetweenAndDeletedAtIsNull(
                    userId, "walking", 30.0, quest.getCreatedAt(), quest.getExpiresAt())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Log a walk of at least 30 minutes first.");
        }

        target.setCompletedAt(now);

        XpTransaction reward = new XpTransaction();
        reward.setUser(target.getUser());
        reward.setSourceType(XpSourceType.SUGGESTION_BONUS);
        reward.setPoints(quest.getPoints());
        reward.setEventDate(LocalDate.now());
        xpTransactionRepository.save(reward);

        return QuestResponse.from(quest, null, null);
    }
}
