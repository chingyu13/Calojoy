-- 20 users total
-- Password for all users: helloworld

INSERT INTO users (email, password_hash, created_at, updated_at)
VALUES
('alice@alice.com',     '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('bob@bob.com',         '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('charlie@charlie.com', '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('david@david.com',     '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('emma@emma.com',       '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('frank@frank.com',     '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('grace@grace.com',     '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('henry@henry.com',     '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('isabel@isabel.com',   '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('jack@jack.com',       '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('kelly@kelly.com',     '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('liam@liam.com',       '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('mia@mia.com',         '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('noah@noah.com',       '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('olivia@olivia.com',   '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('peter@peter.com',     '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('quinn@quinn.com',     '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('ruby@ruby.com',       '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('sam@sam.com',         '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('tina@tina.com',       '{bcrypt}$2a$10$Pnv5LTLQkWWmg5QZr9sU4uw/m6iWqDncuPg.U2YR3kXBKZY/v0dKG', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO friendships (
    requester_id,
    receiver_id,
    status,
    created_at
)
SELECT
    u1.user_id,
    u2.user_id,
    'ACCEPTED',
    CURRENT_TIMESTAMP
FROM (
    VALUES
        ('alice@alice.com', 'charlie@charlie.com'),
        ('alice@alice.com', 'david@david.com'),
        ('charlie@charlie.com', 'david@david.com'),
        ('charlie@charlie.com', 'emma@emma.com'),
        ('david@david.com', 'emma@emma.com'),
        ('emma@emma.com', 'frank@frank.com'),
        ('frank@frank.com', 'grace@grace.com'),
        ('grace@grace.com', 'henry@henry.com'),
        ('henry@henry.com', 'isabel@isabel.com'),
        ('isabel@isabel.com', 'jack@jack.com'),
        ('jack@jack.com', 'charlie@charlie.com'),
        ('david@david.com', 'frank@frank.com')
) AS pairs(email1, email2)
JOIN users u1 ON u1.email = pairs.email1
JOIN users u2 ON u2.email = pairs.email2
WHERE NOT EXISTS (
    SELECT 1
    FROM friendships f
    WHERE (
        f.requester_id = u1.user_id
        AND f.receiver_id = u2.user_id
    )
    OR (
        f.requester_id = u2.user_id
        AND f.receiver_id = u1.user_id
    )
);