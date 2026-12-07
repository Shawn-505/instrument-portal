-- Apply after V20261203_01 with application writes paused. Run in a MySQL
-- client that stops on the first error. Back up the selected database first.

CREATE TEMPORARY TABLE admin_field_conflicts (problem varchar(120) NOT NULL PRIMARY KEY);
INSERT INTO admin_field_conflicts (problem)
SELECT 'sys_user: missing department or invalid sex/status' WHERE EXISTS (
    SELECT 1 FROM sys_user u LEFT JOIN sys_dept d ON d.dept_id = u.dept_id
    WHERE d.dept_id IS NULL OR u.sex NOT IN ('0','1','2') OR u.status NOT IN ('0','1')
)
UNION ALL
SELECT 'sys_user: remark exceeds 200 characters' WHERE EXISTS (
    SELECT 1 FROM sys_user WHERE char_length(remark) > 200
)
UNION ALL
SELECT 'sys_role: duplicate role name including deleted rows' WHERE EXISTS (
    SELECT role_name FROM sys_role GROUP BY role_name HAVING count(*) > 1
)
UNION ALL
SELECT 'sys_role: duplicate role key including deleted rows' WHERE EXISTS (
    SELECT role_key FROM sys_role GROUP BY role_key HAVING count(*) > 1
)
UNION ALL
SELECT 'sys_role: invalid field length, order, data scope or status' WHERE EXISTS (
    SELECT 1 FROM sys_role WHERE char_length(role_key) > 50 OR char_length(remark) > 200
        OR role_sort < 0 OR data_scope NOT IN ('1','2','3','4','5') OR status NOT IN ('0','1')
)
UNION ALL
SELECT 'sys_menu: duplicate sibling name' WHERE EXISTS (
    SELECT coalesce(parent_id, 0), menu_name FROM sys_menu GROUP BY coalesce(parent_id, 0), menu_name HAVING count(*) > 1
)
UNION ALL
SELECT 'sys_menu: duplicate non-empty permission' WHERE EXISTS (
    SELECT perms FROM sys_menu WHERE nullif(perms, '') IS NOT NULL GROUP BY perms HAVING count(*) > 1
)
UNION ALL
SELECT 'sys_menu: invalid route, order, menu type or flag' WHERE EXISTS (
    SELECT 1 FROM sys_menu
    WHERE order_num < 0 OR menu_type NOT IN ('M','C','F') OR menu_type IS NULL
        OR is_cache NOT IN (0,1) OR visible NOT IN ('0','1') OR status NOT IN ('0','1')
        OR (menu_type IN ('M','C') AND (
            path IS NULL OR trim(path) = '' OR trim(path) LIKE '//%'
            OR char_length(trim(path)) + (trim(path) NOT LIKE '/%') > 200
            OR regexp_like(trim(path), '[[:space:]:?#]') OR locate(char(92), path) > 0
            OR (menu_type = 'C' AND nullif(trim(component), '') IS NULL)
        ))
)
UNION ALL
SELECT 'system lookup tables or login logs: invalid status code' WHERE
    EXISTS (SELECT 1 FROM sys_dept WHERE status NOT IN ('0','1'))
    OR EXISTS (SELECT 1 FROM sys_dict_type WHERE status NOT IN ('0','1'))
    OR EXISTS (SELECT 1 FROM sys_dict_data WHERE status NOT IN ('0','1'))
    OR EXISTS (SELECT 1 FROM sys_logininfor WHERE status NOT IN ('0','1'))
UNION ALL
SELECT 'portal_category: referenced cover asset missing' WHERE EXISTS (
    SELECT 1 FROM portal_category c LEFT JOIN portal_asset a ON a.id = c.cover_asset_id
    WHERE c.cover_asset_id IS NOT NULL AND a.id IS NULL
)
UNION ALL
SELECT 'portal_product: referenced main image asset missing' WHERE EXISTS (
    SELECT 1 FROM portal_product p LEFT JOIN portal_asset a ON a.id = p.main_asset_id
    WHERE a.id IS NULL
)
UNION ALL
SELECT 'portal catalog: negative category or product sort value' WHERE
    EXISTS (SELECT 1 FROM portal_category WHERE order_num < 0)
    OR EXISTS (SELECT 1 FROM portal_product WHERE sort_num < 0)
UNION ALL
SELECT 'portal_message: unsupported source or missing source product ID' WHERE EXISTS (
    SELECT 1 FROM portal_message WHERE source_type NOT IN ('CONTACT','PRODUCT_DETAIL')
        OR (source_type = 'PRODUCT_DETAIL' AND product_id IS NULL)
);

SELECT problem FROM admin_field_conflicts ORDER BY problem;
CREATE TEMPORARY TABLE admin_field_preflight (
    conflicts int NOT NULL,
    CONSTRAINT chk_admin_field_preflight_passed CHECK (conflicts = 0)
);
INSERT INTO admin_field_preflight SELECT count(*) FROM admin_field_conflicts;
DROP TEMPORARY TABLE admin_field_preflight, admin_field_conflicts;

UPDATE sys_user SET sex = coalesce(sex, '2'), status = coalesce(status, '0'),
    update_time = coalesce(update_time, create_time, current_timestamp),
    create_time = coalesce(create_time, current_timestamp);
ALTER TABLE sys_user
    RENAME COLUMN user_id TO id,
    RENAME COLUMN user_name TO username,
    RENAME COLUMN nick_name TO nickname,
    RENAME COLUMN phonenumber TO mobile,
    RENAME INDEX uk_sys_user_user_name TO uk_sys_user_username,
    MODIFY COLUMN dept_id bigint NOT NULL COMMENT '部门ID',
    MODIFY COLUMN sex tinyint NOT NULL DEFAULT 2 COMMENT '性别（0男 1女 2未知）',
    MODIFY COLUMN avatar varchar(255) DEFAULT '' COMMENT '头像地址',
    MODIFY COLUMN password varchar(100) NOT NULL COMMENT '密码',
    MODIFY COLUMN status tinyint NOT NULL DEFAULT 0 COMMENT '账号状态（0启用 1停用）',
    MODIFY COLUMN remark varchar(200) DEFAULT NULL COMMENT '备注',
    MODIFY COLUMN create_time datetime NOT NULL DEFAULT current_timestamp COMMENT '创建时间',
    MODIFY COLUMN update_time datetime NOT NULL DEFAULT current_timestamp COMMENT '更新时间',
    ADD CONSTRAINT chk_sys_user_sex CHECK (sex IN (0,1,2)),
    ADD CONSTRAINT chk_sys_user_status CHECK (status IN (0,1));

UPDATE sys_role SET data_scope = coalesce(data_scope, '1'),
    update_time = coalesce(update_time, create_time, current_timestamp),
    create_time = coalesce(create_time, current_timestamp);
ALTER TABLE sys_role
    RENAME COLUMN role_id TO id,
    DROP INDEX uk_sys_role_active_name,
    DROP INDEX uk_sys_role_active_key,
    DROP COLUMN active_role_name,
    DROP COLUMN active_role_key,
    MODIFY COLUMN role_key varchar(50) NOT NULL COMMENT '角色权限字符串',
    MODIFY COLUMN role_sort int NOT NULL DEFAULT 0 COMMENT '显示顺序',
    MODIFY COLUMN data_scope tinyint NOT NULL DEFAULT 1 COMMENT '数据范围（1—5）',
    MODIFY COLUMN status tinyint NOT NULL DEFAULT 0 COMMENT '角色状态（0启用 1停用）',
    MODIFY COLUMN remark varchar(200) DEFAULT NULL COMMENT '备注',
    MODIFY COLUMN create_time datetime NOT NULL DEFAULT current_timestamp COMMENT '创建时间',
    MODIFY COLUMN update_time datetime NOT NULL DEFAULT current_timestamp COMMENT '更新时间',
    ADD UNIQUE KEY uk_sys_role_name (role_name),
    ADD UNIQUE KEY uk_sys_role_key (role_key),
    ADD CONSTRAINT chk_sys_role_sort CHECK (role_sort >= 0),
    ADD CONSTRAINT chk_sys_role_scope CHECK (data_scope IN (1,2,3,4,5)),
    ADD CONSTRAINT chk_sys_role_status CHECK (status IN (0,1));

UPDATE sys_menu
SET path = CASE WHEN menu_type = 'F' THEN '' WHEN trim(path) LIKE '/%' THEN trim(path) ELSE concat('/', trim(path)) END,
    component = CASE WHEN menu_type = 'C' THEN component ELSE NULL END,
    parent_id = coalesce(parent_id, 0), order_num = coalesce(order_num, 0),
    is_cache = coalesce(is_cache, 0), visible = coalesce(visible, '0'), status = coalesce(status, '0'),
    update_time = coalesce(update_time, create_time, current_timestamp),
    create_time = coalesce(create_time, current_timestamp);
ALTER TABLE sys_menu
    RENAME COLUMN menu_id TO id,
    MODIFY COLUMN parent_id bigint NOT NULL DEFAULT 0 COMMENT '父菜单ID',
    MODIFY COLUMN order_num int NOT NULL DEFAULT 0 COMMENT '显示顺序',
    MODIFY COLUMN is_cache tinyint NOT NULL DEFAULT 0 COMMENT '是否缓存（0缓存 1不缓存）',
    MODIFY COLUMN menu_type char(1) NOT NULL DEFAULT 'C' COMMENT '菜单类型（M目录 C菜单 F按钮）',
    MODIFY COLUMN visible tinyint NOT NULL DEFAULT 0 COMMENT '菜单状态（0显示 1隐藏）',
    MODIFY COLUMN status tinyint NOT NULL DEFAULT 0 COMMENT '菜单状态（0启用 1停用）',
    MODIFY COLUMN icon varchar(100) DEFAULT NULL COMMENT '菜单图标',
    MODIFY COLUMN create_time datetime NOT NULL DEFAULT current_timestamp COMMENT '创建时间',
    MODIFY COLUMN update_time datetime NOT NULL DEFAULT current_timestamp COMMENT '更新时间',
    ADD UNIQUE KEY uk_sys_menu_sibling_name (parent_id, menu_name),
    ADD UNIQUE KEY uk_sys_menu_perms ((nullif(perms, ''))),
    ADD CONSTRAINT chk_sys_menu_order CHECK (order_num >= 0),
    ADD CONSTRAINT chk_sys_menu_type CHECK (menu_type IN ('M','C','F')),
    ADD CONSTRAINT chk_sys_menu_flags CHECK (is_cache IN (0,1) AND visible IN (0,1) AND status IN (0,1));

ALTER TABLE sys_dept RENAME COLUMN dept_id TO id, MODIFY COLUMN status tinyint DEFAULT 0 COMMENT '部门状态（0正常 1停用）';
ALTER TABLE sys_dict_type RENAME COLUMN dict_id TO id, MODIFY COLUMN status tinyint DEFAULT 0 COMMENT '状态（0正常 1停用）';
ALTER TABLE sys_dict_data RENAME COLUMN dict_code TO id, MODIFY COLUMN status tinyint DEFAULT 0 COMMENT '状态（0正常 1停用）';
ALTER TABLE sys_config CHANGE COLUMN config_id id bigint NOT NULL AUTO_INCREMENT COMMENT '参数主键';

ALTER TABLE sys_user_role DROP PRIMARY KEY, ADD COLUMN id bigint NOT NULL AUTO_INCREMENT PRIMARY KEY FIRST,
    ADD UNIQUE KEY uk_sys_user_role (user_id, role_id),
    ADD COLUMN create_by varchar(64) NOT NULL DEFAULT '',
    ADD COLUMN create_time datetime NOT NULL DEFAULT current_timestamp,
    ADD COLUMN update_by varchar(64) NOT NULL DEFAULT '',
    ADD COLUMN update_time datetime NOT NULL DEFAULT current_timestamp;
ALTER TABLE sys_role_menu DROP PRIMARY KEY, ADD COLUMN id bigint NOT NULL AUTO_INCREMENT PRIMARY KEY FIRST,
    ADD UNIQUE KEY uk_sys_role_menu (role_id, menu_id),
    ADD COLUMN create_by varchar(64) NOT NULL DEFAULT '',
    ADD COLUMN create_time datetime NOT NULL DEFAULT current_timestamp,
    ADD COLUMN update_by varchar(64) NOT NULL DEFAULT '',
    ADD COLUMN update_time datetime NOT NULL DEFAULT current_timestamp;
ALTER TABLE sys_role_dept DROP PRIMARY KEY, ADD COLUMN id bigint NOT NULL AUTO_INCREMENT PRIMARY KEY FIRST,
    ADD UNIQUE KEY uk_sys_role_dept (role_id, dept_id),
    ADD COLUMN create_by varchar(64) NOT NULL DEFAULT '',
    ADD COLUMN create_time datetime NOT NULL DEFAULT current_timestamp,
    ADD COLUMN update_by varchar(64) NOT NULL DEFAULT '',
    ADD COLUMN update_time datetime NOT NULL DEFAULT current_timestamp;

ALTER TABLE sys_oper_log RENAME COLUMN oper_id TO id,
    ADD COLUMN create_by varchar(64) NOT NULL DEFAULT '',
    ADD COLUMN create_time datetime NOT NULL DEFAULT current_timestamp,
    ADD COLUMN update_by varchar(64) NOT NULL DEFAULT '',
    ADD COLUMN update_time datetime NOT NULL DEFAULT current_timestamp;
UPDATE sys_oper_log SET create_by = coalesce(oper_name, ''), create_time = coalesce(oper_time, create_time),
    update_time = create_time;
ALTER TABLE sys_logininfor RENAME COLUMN info_id TO id,
    MODIFY COLUMN status tinyint DEFAULT 0 COMMENT '登录状态（0成功 1失败）',
    ADD COLUMN create_by varchar(64) NOT NULL DEFAULT '',
    ADD COLUMN create_time datetime NOT NULL DEFAULT current_timestamp,
    ADD COLUMN update_by varchar(64) NOT NULL DEFAULT '',
    ADD COLUMN update_time datetime NOT NULL DEFAULT current_timestamp;
UPDATE sys_logininfor SET create_by = coalesce(user_name, ''), create_time = coalesce(login_time, create_time),
    update_time = create_time;

ALTER TABLE portal_catalog_revision MODIFY COLUMN id bigint NOT NULL AUTO_INCREMENT;
ALTER TABLE portal_category
    MODIFY COLUMN node_type char(1) NOT NULL DEFAULT 'C',
    ADD CONSTRAINT chk_portal_category_order CHECK (order_num >= 0),
    ADD COLUMN cover_image varchar(255) AFTER icon;
UPDATE portal_category c JOIN portal_asset a ON a.id = c.cover_asset_id SET c.cover_image = a.object_key;
ALTER TABLE portal_category DROP INDEX uk_portal_category_active_name, DROP COLUMN active_name,
    RENAME COLUMN name TO category_name, DROP COLUMN cover_asset_id, ADD KEY ix_portal_category_cover (cover_image);
ALTER TABLE portal_category
    ADD COLUMN active_name varchar(50)
        GENERATED ALWAYS AS (CASE WHEN del_flag = '0' THEN category_name ELSE NULL END) VIRTUAL AFTER del_flag,
    ADD UNIQUE KEY uk_portal_category_active_name (parent_id, active_name);

ALTER TABLE portal_product ADD COLUMN product_image varchar(255) AFTER sub_title;
UPDATE portal_product p JOIN portal_asset a ON a.id = p.main_asset_id SET p.product_image = a.object_key;
ALTER TABLE portal_product MODIFY COLUMN product_image varchar(255) NOT NULL, DROP COLUMN main_asset_id,
    ADD KEY ix_portal_product_image (product_image),
    ADD CONSTRAINT chk_portal_product_sort CHECK (sort_num >= 0);

ALTER TABLE portal_message
    CHANGE COLUMN phone_ciphertext mobile varchar(160) NOT NULL COMMENT '加密联系电话，原始输入最多20字符',
    ADD COLUMN source_page varchar(200) NOT NULL DEFAULT '/contact' AFTER product_name,
    ADD COLUMN handler_username varchar(30) AFTER handle_by;
UPDATE portal_message SET source_page = concat('/products/', product_id) WHERE source_type = 'PRODUCT_DETAIL';
UPDATE portal_message m LEFT JOIN sys_user u ON u.id = m.handle_by
SET m.handler_username = coalesce(u.username, concat('#', m.handle_by)) WHERE m.handle_by IS NOT NULL;
ALTER TABLE portal_message
    DROP COLUMN source_type, DROP COLUMN handle_by, RENAME COLUMN handler_username TO handle_by;
