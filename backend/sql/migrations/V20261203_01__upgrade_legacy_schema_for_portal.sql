-- Upgrade a legacy system database for the portal release.
-- Back up the selected database and pause application writes before running.
-- Unique indexes reject existing conflicts instead of changing accounts or roles.

SET @changes = CONCAT_WS(', ',
    IF(EXISTS (SELECT 1 FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'session_version'),
       NULL, 'ADD COLUMN session_version bigint NOT NULL DEFAULT 0 COMMENT ''会话版本（重置密码/改密后递增使旧会话失效）'''),
    IF(EXISTS (SELECT 1 FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'must_change_password'),
       NULL, 'ADD COLUMN must_change_password tinyint(1) NOT NULL DEFAULT 0 COMMENT ''是否强制改密（0否 1是）'''),
    IF(EXISTS (SELECT 1 FROM information_schema.STATISTICS
               WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND INDEX_NAME = 'uk_sys_user_user_name'),
       NULL, 'ADD UNIQUE KEY uk_sys_user_user_name (user_name)')
);
SET @ddl = IF(@changes = '', 'DO 0', CONCAT('ALTER TABLE sys_user ', @changes));
PREPARE schema_change FROM @ddl;
EXECUTE schema_change;
DEALLOCATE PREPARE schema_change;

SET @changes = CONCAT_WS(', ',
    IF(EXISTS (SELECT 1 FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role' AND COLUMN_NAME = 'active_role_name'),
       NULL, 'ADD COLUMN active_role_name varchar(30) GENERATED ALWAYS AS (CASE WHEN del_flag = ''0'' THEN role_name ELSE NULL END) VIRTUAL COMMENT ''有效角色名称（唯一约束用）'''),
    IF(EXISTS (SELECT 1 FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role' AND COLUMN_NAME = 'active_role_key'),
       NULL, 'ADD COLUMN active_role_key varchar(100) GENERATED ALWAYS AS (CASE WHEN del_flag = ''0'' THEN role_key ELSE NULL END) VIRTUAL COMMENT ''有效权限字符（唯一约束用）'''),
    IF(EXISTS (SELECT 1 FROM information_schema.STATISTICS
               WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role' AND INDEX_NAME = 'uk_sys_role_active_name'),
       NULL, 'ADD UNIQUE KEY uk_sys_role_active_name (active_role_name)'),
    IF(EXISTS (SELECT 1 FROM information_schema.STATISTICS
               WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_role' AND INDEX_NAME = 'uk_sys_role_active_key'),
       NULL, 'ADD UNIQUE KEY uk_sys_role_active_key (active_role_key)')
);
SET @ddl = IF(@changes = '', 'DO 0', CONCAT('ALTER TABLE sys_role ', @changes));
PREPARE schema_change FROM @ddl;
EXECUTE schema_change;
DEALLOCATE PREPARE schema_change;

CREATE TABLE IF NOT EXISTS portal_catalog_revision (
    id bigint not null primary key,
    revision bigint not null default 0,
    create_by varchar(64) not null default '',
    create_time datetime(6) not null default current_timestamp(6),
    update_by varchar(64) not null default '',
    update_time datetime(6) not null default current_timestamp(6)
) engine=innodb default charset=utf8mb4;

CREATE TABLE IF NOT EXISTS portal_asset (
    id bigint not null auto_increment primary key,
    object_key varchar(255) not null,
    purpose varchar(32) not null,
    mime_type varchar(32) not null,
    size_bytes bigint not null,
    state varchar(16) not null default 'READY',
    uploader_id bigint not null,
    del_flag char(1) not null default '0',
    create_by varchar(64) not null default '',
    create_time datetime(6) not null default current_timestamp(6),
    update_by varchar(64) not null default '',
    update_time datetime(6) not null default current_timestamp(6),
    unique key uk_portal_asset_object_key (object_key)
) engine=innodb default charset=utf8mb4;

CREATE TABLE IF NOT EXISTS portal_category (
    id bigint not null auto_increment primary key,
    parent_id bigint not null default 0,
    name varchar(50) not null,
    node_type char(1) not null,
    order_num int not null default 0,
    icon varchar(100),
    cover_asset_id bigint,
    status tinyint not null default 0,
    remark varchar(200),
    del_flag char(1) not null default '0',
    active_name varchar(50) generated always as (case when del_flag = '0' then name else null end) virtual,
    create_by varchar(64) not null default '',
    create_time datetime(6) not null default current_timestamp(6),
    update_by varchar(64) not null default '',
    update_time datetime(6) not null default current_timestamp(6),
    unique key uk_portal_category_active_name (parent_id, active_name),
    key ix_portal_category_order (parent_id, del_flag, order_num, create_time, id),
    constraint chk_portal_category_type check (node_type in ('M','C')),
    constraint chk_portal_category_status check (status in (0,1))
) engine=innodb default charset=utf8mb4;

CREATE TABLE IF NOT EXISTS portal_product (
    id bigint not null auto_increment primary key,
    category_id bigint not null,
    name varchar(100) not null,
    sub_title varchar(200),
    main_asset_id bigint not null,
    sort_num int not null default 0,
    status tinyint not null default 0,
    published_at datetime(6),
    unpublished_at datetime(6),
    remark varchar(200),
    version bigint not null default 1,
    del_flag char(1) not null default '0',
    create_by varchar(64) not null default '',
    create_time datetime(6) not null default current_timestamp(6),
    update_by varchar(64) not null default '',
    update_time datetime(6) not null default current_timestamp(6),
    key ix_portal_product_category (category_id, del_flag, status),
    key ix_portal_product_public_order (status, del_flag, sort_num, published_at, id),
    key ix_portal_product_created (del_flag, create_time, id),
    constraint chk_portal_product_status check (status in (0,1,2))
) engine=innodb default charset=utf8mb4;

CREATE TABLE IF NOT EXISTS portal_product_image (
    id bigint not null auto_increment primary key,
    product_id bigint not null,
    asset_id bigint not null,
    order_num int not null,
    del_flag char(1) not null default '0',
    create_by varchar(64) not null default '',
    create_time datetime(6) not null default current_timestamp(6),
    update_by varchar(64) not null default '',
    update_time datetime(6) not null default current_timestamp(6),
    key ix_portal_image_order (product_id, del_flag, order_num, id)
) engine=innodb default charset=utf8mb4;

CREATE TABLE IF NOT EXISTS portal_product_status_log (
    id bigint not null auto_increment primary key,
    product_id bigint not null,
    before_status tinyint not null,
    after_status tinyint not null,
    operator_id bigint not null,
    create_by varchar(64) not null default '',
    create_time datetime(6) not null default current_timestamp(6),
    update_by varchar(64) not null default '',
    update_time datetime(6) not null default current_timestamp(6),
    key ix_portal_status_product (product_id, create_time, id)
) engine=innodb default charset=utf8mb4;

CREATE TABLE IF NOT EXISTS portal_message (
    id bigint not null auto_increment primary key,
    guest_name varchar(20) not null,
    phone_ciphertext varchar(160) not null,
    phone_lookup char(64) character set ascii not null,
    masked_phone varchar(24) not null,
    company varchar(50),
    product_id bigint,
    product_name varchar(100),
    source_type varchar(16) not null,
    submit_ip varchar(50) not null,
    content varchar(500) not null,
    privacy_version varchar(50) not null,
    dept_id bigint not null,
    status tinyint not null default 0,
    handle_remark varchar(200),
    handle_by bigint,
    handle_time datetime(6),
    version bigint not null default 1,
    del_flag char(1) not null default '0',
    create_by varchar(64) not null default '',
    create_time datetime(6) not null default current_timestamp(6),
    update_by varchar(64) not null default '',
    update_time datetime(6) not null default current_timestamp(6),
    key ix_portal_message_scope (dept_id, del_flag, status, create_time, id),
    key ix_portal_message_phone (phone_lookup, create_time),
    key ix_portal_message_order (del_flag, create_time, id),
    constraint chk_portal_message_status check (status in (0,1,2))
) engine=innodb default charset=utf8mb4;

START TRANSACTION;

INSERT INTO portal_catalog_revision (id)
SELECT 1 WHERE NOT EXISTS (SELECT 1 FROM portal_catalog_revision WHERE id = 1);

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, create_by, create_time)
SELECT '产品管理', 0, 20, '/catalog', 'M', 'migration', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE parent_id = 0 AND menu_type = 'M' AND path = '/catalog');
SET @catalog_menu = (SELECT menu_id FROM sys_menu WHERE parent_id = 0 AND menu_type = 'M' AND path = '/catalog');

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, create_by, create_time)
SELECT '产品分类', @catalog_menu, 1, 'categories', 'catalog/categories/index', 'C', 'catalog:category:list', 'migration', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE parent_id = @catalog_menu AND menu_type = 'C' AND perms = 'catalog:category:list');
SET @category_menu = (SELECT menu_id FROM sys_menu WHERE parent_id = @catalog_menu AND menu_type = 'C' AND perms = 'catalog:category:list');

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, create_by, create_time)
SELECT '产品列表', @catalog_menu, 2, 'products', 'catalog/products/index', 'C', 'catalog:product:list', 'migration', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE parent_id = @catalog_menu AND menu_type = 'C' AND perms = 'catalog:product:list');
SET @product_menu = (SELECT menu_id FROM sys_menu WHERE parent_id = @catalog_menu AND menu_type = 'C' AND perms = 'catalog:product:list');

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, create_by, create_time)
SELECT '访客管理', 0, 21, '/visitor', 'M', 'migration', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE parent_id = 0 AND menu_type = 'M' AND path = '/visitor');
SET @visitor_menu = (SELECT menu_id FROM sys_menu WHERE parent_id = 0 AND menu_type = 'M' AND path = '/visitor');

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, create_by, create_time)
SELECT '访客留言', @visitor_menu, 1, 'messages', 'visitor/messages/index', 'C', 'visitor:message:list', 'migration', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE parent_id = @visitor_menu AND menu_type = 'C' AND perms = 'visitor:message:list');
SET @message_menu = (SELECT menu_id FROM sys_menu WHERE parent_id = @visitor_menu AND menu_type = 'C' AND perms = 'visitor:message:list');

INSERT INTO sys_menu (menu_name, parent_id, order_num, menu_type, perms, create_by, create_time)
SELECT seed.menu_name, seed.parent_id, seed.order_num, 'F', seed.perms, 'migration', NOW()
FROM (
    SELECT '查看分类' AS menu_name, @category_menu AS parent_id, 1 AS order_num, 'catalog:category:query' AS perms
    UNION ALL SELECT '新增分类', @category_menu, 2, 'catalog:category:add'
    UNION ALL SELECT '编辑分类', @category_menu, 3, 'catalog:category:edit'
    UNION ALL SELECT '启停分类', @category_menu, 4, 'catalog:category:status'
    UNION ALL SELECT '删除分类', @category_menu, 5, 'catalog:category:remove'
    UNION ALL SELECT '查看产品', @product_menu, 1, 'catalog:product:query'
    UNION ALL SELECT '新增产品', @product_menu, 2, 'catalog:product:add'
    UNION ALL SELECT '编辑产品', @product_menu, 3, 'catalog:product:edit'
    UNION ALL SELECT '上架产品', @product_menu, 4, 'catalog:product:publish'
    UNION ALL SELECT '下架产品', @product_menu, 5, 'catalog:product:unpublish'
    UNION ALL SELECT '删除产品', @product_menu, 6, 'catalog:product:remove'
    UNION ALL SELECT '查看留言', @message_menu, 1, 'visitor:message:query'
    UNION ALL SELECT '处理留言', @message_menu, 2, 'visitor:message:handle'
    UNION ALL SELECT '查看联系方式', @message_menu, 3, 'visitor:message:contact'
    UNION ALL SELECT '导出留言', @message_menu, 4, 'visitor:message:export'
    UNION ALL SELECT '删除留言', @message_menu, 5, 'visitor:message:remove'
) seed
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu m WHERE m.parent_id = seed.parent_id AND m.menu_type = 'F' AND m.perms = seed.perms
);

-- Apply default grants only to role templates created during this run.
INSERT INTO sys_role (role_name, role_key, role_sort, data_scope, status, create_by, create_time)
SELECT '门户运营', 'portal:operator', 20, '1', '0', 'migration', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE del_flag = '0' AND role_key = 'portal:operator');
SET @new_operator = ROW_COUNT();

INSERT INTO sys_role (role_name, role_key, role_sort, data_scope, status, create_by, create_time)
SELECT '门户内容编辑', 'portal:editor', 21, '1', '0', 'migration', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE del_flag = '0' AND role_key = 'portal:editor');
SET @new_editor = ROW_COUNT();

INSERT INTO sys_role (role_name, role_key, role_sort, data_scope, status, create_by, create_time)
SELECT '门户客服', 'portal:support', 22, '3', '0', 'migration', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE del_flag = '0' AND role_key = 'portal:support');
SET @new_support = ROW_COUNT();

INSERT INTO sys_role (role_name, role_key, role_sort, data_scope, status, create_by, create_time)
SELECT '门户只读', 'portal:viewer', 23, '3', '0', 'migration', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE del_flag = '0' AND role_key = 'portal:viewer');
SET @new_viewer = ROW_COUNT();

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
FROM sys_role r CROSS JOIN sys_menu m
WHERE r.del_flag = '0'
  AND ((@new_operator > 0 AND r.role_key = 'portal:operator' AND (m.menu_id IN (@catalog_menu, @category_menu, @product_menu)
         OR m.parent_id IN (@category_menu, @product_menu)))
   OR (@new_editor > 0 AND r.role_key = 'portal:editor' AND (m.menu_id IN (@catalog_menu, @category_menu, @product_menu)
         OR m.perms IN ('catalog:category:query', 'catalog:product:query', 'catalog:product:edit')))
   OR (@new_support > 0 AND r.role_key = 'portal:support' AND (m.menu_id IN (@visitor_menu, @message_menu)
         OR m.perms IN ('visitor:message:query', 'visitor:message:handle')))
   OR (@new_viewer > 0 AND r.role_key = 'portal:viewer' AND (m.menu_id IN (@catalog_menu, @category_menu, @product_menu, @visitor_menu, @message_menu)
         OR m.perms IN ('catalog:category:query', 'catalog:product:query', 'visitor:message:query'))));

INSERT INTO sys_dict_type (dict_name, dict_type, create_by, create_time)
SELECT seed.dict_name, seed.dict_type, 'migration', NOW()
FROM (
    SELECT '产品发布状态' AS dict_name, 'portal_product_status' AS dict_type
    UNION ALL SELECT '留言处理状态', 'portal_message_status'
) seed
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type d WHERE d.dict_type = seed.dict_type);

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, create_by, create_time)
SELECT seed.dict_sort, seed.dict_label, seed.dict_value, seed.dict_type, seed.list_class, 'migration', NOW()
FROM (
    SELECT 0 AS dict_sort, '草稿' AS dict_label, '0' AS dict_value, 'portal_product_status' AS dict_type, 'info' AS list_class
    UNION ALL SELECT 1, '已上架', '1', 'portal_product_status', 'success'
    UNION ALL SELECT 2, '已下架', '2', 'portal_product_status', 'warning'
    UNION ALL SELECT 0, '待处理', '0', 'portal_message_status', 'warning'
    UNION ALL SELECT 1, '已处理', '1', 'portal_message_status', 'success'
    UNION ALL SELECT 2, '已忽略', '2', 'portal_message_status', 'info'
) seed
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_data d WHERE d.dict_type = seed.dict_type AND d.dict_value = seed.dict_value
);

COMMIT;
