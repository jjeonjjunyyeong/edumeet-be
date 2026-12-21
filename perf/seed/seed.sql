-- 측정용 시드. 난수 대신 id에서 값을 계산해 매번 같은 데이터를 만든다.
-- 회원 비밀번호는 모두 perf1234!

SET NAMES utf8mb4;

DROP TABLE IF EXISTS seed_digit, seed_n;
CREATE TABLE seed_digit (d INT PRIMARY KEY);
INSERT INTO seed_digit VALUES (0), (1), (2), (3), (4), (5), (6), (7), (8), (9);
CREATE TABLE seed_n (n INT PRIMARY KEY);
INSERT INTO seed_n (n)
SELECT d1.d + d2.d * 10 + d3.d * 100 + d4.d * 1000 + d5.d * 10000 + d6.d * 100000 + 1
FROM seed_digit d1, seed_digit d2, seed_digit d3, seed_digit d4, seed_digit d5, seed_digit d6
WHERE d1.d + d2.d * 10 + d3.d * 100 + d4.d * 1000 + d5.d * 10000 + d6.d * 100000 < 200000;

-- 회원 10,000: 방장 1~20, 학생 21~620(클래스마다 30명), 나머지 621~10000
INSERT INTO member (id, email, nickname, password, reg_date, mod_date)
SELECT n,
       CASE
           WHEN n <= 20 THEN CONCAT('owner', LPAD(n, 2, '0'), '@perf.edumeet.local')
           WHEN n <= 620 THEN CONCAT('student', LPAD(n - 20, 3, '0'), '@perf.edumeet.local')
           ELSE CONCAT(ELT(n % 20 + 1, 'kim', 'lee', 'park', 'choi', 'jung', 'kang', 'cho', 'yoon', 'jang', 'lim',
                           'han', 'oh', 'seo', 'shin', 'kwon', 'hwang', 'ahn', 'song', 'jeon', 'hong'),
                       LPAD(n, 5, '0'), '@perf.edumeet.local')
           END,
       CASE
           WHEN n <= 20 THEN CONCAT('방장', LPAD(n, 2, '0'))
           WHEN n <= 620 THEN CONCAT('학생', LPAD(n - 20, 3, '0'))
           ELSE CONCAT(ELT(n % 10 + 1, '민준', '서연', '도윤', '지우', '하준', '서윤', '은우', '하은', '시우', '지아'), n)
           END,
       '{bcrypt}$2a$10$n1/.Mk8ozjRFnTynDXLTG.JWpowtfgRPeiaahaPW2hPnX7.CiHOIK',
       '2026-01-01 09:00:00' + INTERVAL n MINUTE,
       '2026-01-01 09:00:00' + INTERVAL n MINUTE
FROM seed_n
WHERE n <= 10000;

-- 클래스 20. 클래스 c의 방장은 회원 c
INSERT INTO class_room (class_room_id, member_id, title, description, participant_limit, is_deleted, reg_date, mod_date)
SELECT n, n, CONCAT('클래스 ', LPAD(n, 2, '0')), CONCAT('측정용 클래스 ', n), 30, FALSE,
       '2026-01-02 09:00:00', '2026-01-02 09:00:00'
FROM seed_n
WHERE n <= 20;

UPDATE class_room_seq SET next_val = 1000;

INSERT INTO class_member (class_room_id, member_id)
SELECT (n - 1) DIV 30 + 1, n + 20
FROM seed_n
WHERE n <= 600
ORDER BY n;

-- 카테고리: 클래스마다 루트 3, 하위 7
INSERT INTO board_category (id, class_id, parent_id, category_name, sort_order, recommend_threshold, is_active,
                            created_by, reg_date, mod_date)
SELECT n,
       (n - 1) DIV 10 + 1,
       CASE WHEN (n - 1) % 10 < 3 THEN NULL ELSE ((n - 1) DIV 10) * 10 + ((n - 1) % 10 - 3) % 3 + 1 END,
       CASE
           WHEN (n - 1) % 10 < 3 THEN ELT((n - 1) % 10 + 1, '공지', '자료실', '질문')
           ELSE CONCAT(ELT(((n - 1) % 10 - 3) % 3 + 1, '공지', '자료실', '질문'), ' ', (n - 1) % 10 - 2)
           END,
       (n - 1) % 10 + 1,
       10,
       TRUE,
       CONCAT('owner', LPAD((n - 1) DIV 10 + 1, 2, '0'), '@perf.edumeet.local'),
       '2026-01-02 09:00:00',
       '2026-01-02 09:00:00'
FROM seed_n
WHERE n <= 200
ORDER BY n;

-- 게시글 200,000: 클래스마다 10,000. 측정용 글은 1~100(클래스 1)
INSERT INTO board (id, class_id, category_id, title, content, writer, view, favorite, dislike, board_type, reg_date,
                   mod_date)
SELECT n,
       (n - 1) DIV 10000 + 1,
       ((n - 1) DIV 10000) * 10 + n * 7 % 10 + 1,
       CONCAT(ELT(n % 12 + 1, '과제', '시험', '공지', '질문', '자료', '수업', '발표', '프로젝트', '복습', '토론', '실습', '퀴즈'), ' ',
              ELT(n DIV 12 % 8 + 1, '안내', '정리', '요청', '공유', '후기', '일정', '변경', '참고'), ' ',
              (n - 1) % 10000 + 1),
       CONCAT_WS(' ',
                 ELT(n % 7 + 1, '오늘 수업에서 다룬 내용을 정리했습니다.', '다음 주 일정이 바뀌었습니다.',
                     '자료를 첨부하니 확인해 주세요.', '질문이 있으면 댓글로 남겨 주세요.', '발표 순서를 공유합니다.',
                     '실습 환경 설정 방법입니다.', '시험 범위를 알려 드립니다.'),
                 ELT(n DIV 7 % 6 + 1, '수어 통역 영상도 함께 올렸습니다.', '자막 파일은 자료실에 있습니다.',
                     '지난 시간 복습 문제를 풀어 보세요.', '과제 제출 기한을 지켜 주세요.', '토론 주제는 아래와 같습니다.',
                     '참고 도서 목록입니다.'),
                 ELT(n DIV 42 % 5 + 1, '감사합니다.', '수고하셨습니다.', '다음 시간에 뵙겠습니다.', '궁금한 점은 언제든 물어보세요.',
                     '모두 힘내세요.')),
       CONCAT('student', LPAD(((n - 1) DIV 10000) * 30 + n * 11 % 30 + 1, 3, '0'), '@perf.edumeet.local'),
       0, 0, 0, 'NORMAL',
       '2026-01-03 09:00:00' + INTERVAL n MINUTE,
       '2026-01-03 09:00:00' + INTERVAL n MINUTE
FROM seed_n
ORDER BY n;

-- 게시글 첨부: 측정용 글 51~100에 2개씩
INSERT INTO board_file_upload (board_id, reference_id, ord, img, uuid, file_name, file_size, content_type,
                               uploaded_by, reg_date, mod_date)
SELECT b.id, b.id, (s.n - 1) % 2, FALSE,
       CONCAT('00000000-0000-4000-8000-', LPAD(s.n, 12, '0')),
       CONCAT('attachment-', b.id, '-', (s.n - 1) % 2, '.pdf'),
       102400, 'application/pdf', b.writer, b.reg_date, b.reg_date
FROM seed_n s
         JOIN board b ON b.id = 51 + (s.n - 1) DIV 2
WHERE s.n <= 100
ORDER BY s.n;

-- 댓글: 측정용 글 1~100에 최상위 50, 대댓글 50. 댓글 id는 (글 id - 1) * 100 + 1 ~ 100
INSERT INTO reply (id, board_id, parent_id, depth, reply_text, replayer, reg_date, mod_date)
SELECT (b.id - 1) * 100 + k.n, b.id, NULL, 0,
       CONCAT('댓글 ', k.n),
       CONCAT('student', LPAD((b.id + k.n) % 30 + 1, 3, '0'), '@perf.edumeet.local'),
       b.reg_date + INTERVAL k.n MINUTE,
       b.reg_date + INTERVAL k.n MINUTE
FROM board b
         JOIN seed_n k ON k.n <= 50
WHERE b.id <= 100
ORDER BY b.id, k.n;

INSERT INTO reply (id, board_id, parent_id, depth, reply_text, replayer, reg_date, mod_date)
SELECT (b.id - 1) * 100 + 50 + k.n, b.id, (b.id - 1) * 100 + k.n, 1,
       CONCAT('대댓글 ', k.n),
       CONCAT('student', LPAD((b.id + k.n + 7) % 30 + 1, 3, '0'), '@perf.edumeet.local'),
       b.reg_date + INTERVAL (50 + k.n) MINUTE,
       b.reg_date + INTERVAL (50 + k.n) MINUTE
FROM board b
         JOIN seed_n k ON k.n <= 50
WHERE b.id <= 100
ORDER BY b.id, k.n;

-- 나머지 글은 0~6개, 평균 3개
INSERT INTO reply (board_id, parent_id, depth, reply_text, replayer, reg_date, mod_date)
SELECT b.id, NULL, 0,
       CONCAT('댓글 ', k.n),
       CONCAT('student', LPAD(((b.id - 1) DIV 10000) * 30 + (b.id + k.n) % 30 + 1, 3, '0'), '@perf.edumeet.local'),
       b.reg_date + INTERVAL k.n MINUTE,
       b.reg_date + INTERVAL k.n MINUTE
FROM board b
         JOIN seed_n k ON k.n <= b.id * 13 % 7
WHERE b.id > 100
ORDER BY b.id, k.n;

INSERT INTO meeting (class_room_id, title, description, start_time, end_time)
SELECT (n - 1) DIV 50 + 1,
       CONCAT('강의 ', (n - 1) % 50 + 1),
       CONCAT('클래스 ', (n - 1) DIV 50 + 1, '의 ', (n - 1) % 50 + 1, '번째 강의'),
       '2026-03-02 10:00:00' + INTERVAL ((n - 1) % 50) DAY,
       '2026-03-02 11:00:00' + INTERVAL ((n - 1) % 50) DAY
FROM seed_n
WHERE n <= 1000
ORDER BY n;

DROP TABLE seed_n, seed_digit;
