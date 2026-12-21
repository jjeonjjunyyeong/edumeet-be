SELECT 'member' AS table_name, COUNT(*) AS row_count FROM member
UNION ALL SELECT 'refresh_token', COUNT(*) FROM refresh_token
UNION ALL SELECT 'class_room', COUNT(*) FROM class_room
UNION ALL SELECT 'class_room_tags', COUNT(*) FROM class_room_tags
UNION ALL SELECT 'class_member', COUNT(*) FROM class_member
UNION ALL SELECT 'class_invite', COUNT(*) FROM class_invite
UNION ALL SELECT 'board_category', COUNT(*) FROM board_category
UNION ALL SELECT 'board', COUNT(*) FROM board
UNION ALL SELECT 'board_file_upload', COUNT(*) FROM board_file_upload
UNION ALL SELECT 'reply', COUNT(*) FROM reply
UNION ALL SELECT 'meeting', COUNT(*) FROM meeting
UNION ALL SELECT 'assignment', COUNT(*) FROM assignment
UNION ALL SELECT 'assignment_file_upload', COUNT(*) FROM assignment_file_upload
UNION ALL SELECT 'student_submission_status', COUNT(*) FROM student_submission_status
UNION ALL SELECT 'submission', COUNT(*) FROM submission
UNION ALL SELECT 'submission_file_upload', COUNT(*) FROM submission_file_upload;
