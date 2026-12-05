-- Remove the retired RuoYi notice module from existing databases.
-- Back up the selected database and pause application writes before running.
DROP TABLE IF EXISTS sys_notice_read;
DROP TABLE IF EXISTS sys_notice;

START TRANSACTION;

DELETE rm
FROM sys_role_menu rm
JOIN sys_menu m ON m.id = rm.menu_id
WHERE m.perms LIKE 'system:notice:%' OR m.component = 'system/notice/index';

DELETE FROM sys_menu
WHERE perms LIKE 'system:notice:%' OR component = 'system/notice/index';

COMMIT;
