-- Remove the retired RuoYi post module from existing databases.
-- Back up the selected database and pause application writes before running.
DROP TABLE IF EXISTS sys_user_post;
DROP TABLE IF EXISTS sys_post;

START TRANSACTION;

DELETE rm
FROM sys_role_menu rm
JOIN sys_menu m ON m.id = rm.menu_id
WHERE m.perms LIKE 'system:post:%' OR m.component = 'system/post/index';

DELETE FROM sys_menu
WHERE perms LIKE 'system:post:%' OR component = 'system/post/index';

COMMIT;
