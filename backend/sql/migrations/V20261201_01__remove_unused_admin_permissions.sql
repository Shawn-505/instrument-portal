-- Remove menu entries for retired department and audit export endpoints.
START TRANSACTION;

DELETE rm
FROM sys_role_menu rm
JOIN sys_menu m ON m.menu_id = rm.menu_id
WHERE m.menu_type = 'F'
  AND m.perms IN ('system:dept:list', 'monitor:operlog:export', 'monitor:logininfor:export');

DELETE FROM sys_menu
WHERE menu_type = 'F'
  AND perms IN ('system:dept:list', 'monitor:operlog:export', 'monitor:logininfor:export');

COMMIT;
