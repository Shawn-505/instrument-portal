-- ============================================================================
-- Instrument Portal 空库初始化脚本（合并版）
-- 包含系统表（含会话/账号约束）、门户业务表及全部种子数据。
-- 仅用于空库：含 DROP TABLE IF EXISTS，会删除并重建同名表，请勿在已有数据库执行。
-- 已合并原 20261201_01~05 增量；需求范围外的遗留模块（岗位/公告/参数维护/字典维护/
-- 部门维护/在线用户/服务缓存监控/系统工具）不在本脚本中。
-- ============================================================================

-- ----------------------------
-- 1、部门表
-- ----------------------------
drop table if exists sys_dept;
create table sys_dept (
  dept_id           bigint(20)      not null auto_increment    comment '部门id',
  parent_id         bigint(20)      default 0                  comment '父部门id',
  ancestors         varchar(50)     default ''                 comment '祖级列表',
  dept_name         varchar(30)     default ''                 comment '部门名称',
  order_num         int(4)          default 0                  comment '显示顺序',
  leader            varchar(20)     default null               comment '负责人',
  phone             varchar(11)     default null               comment '联系电话',
  email             varchar(50)     default null               comment '邮箱',
  status            char(1)         default '0'                comment '部门状态（0正常 1停用）',
  del_flag          char(1)         default '0'                comment '删除标志（0代表存在 2代表删除）',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time 	    datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  primary key (dept_id)
) engine=innodb auto_increment=200 comment = '部门表';

insert into sys_dept values(100,  0,   '0',          '仪表设备公司',   0, '管理员', '15888888888', 'contact@example.com', '0', '0', 'admin', sysdate(), '', null);
insert into sys_dept values(101,  100, '0,100',      '深圳总公司', 1, '管理员', '15888888888', 'contact@example.com', '0', '0', 'admin', sysdate(), '', null);
insert into sys_dept values(102,  100, '0,100',      '长沙分公司', 2, '管理员', '15888888888', 'contact@example.com', '0', '0', 'admin', sysdate(), '', null);
insert into sys_dept values(103,  101, '0,100,101',  '研发部门',   1, '管理员', '15888888888', 'contact@example.com', '0', '0', 'admin', sysdate(), '', null);
insert into sys_dept values(104,  101, '0,100,101',  '市场部门',   2, '管理员', '15888888888', 'contact@example.com', '0', '0', 'admin', sysdate(), '', null);
insert into sys_dept values(105,  101, '0,100,101',  '测试部门',   3, '管理员', '15888888888', 'contact@example.com', '0', '0', 'admin', sysdate(), '', null);
insert into sys_dept values(106,  101, '0,100,101',  '财务部门',   4, '管理员', '15888888888', 'contact@example.com', '0', '0', 'admin', sysdate(), '', null);
insert into sys_dept values(107,  101, '0,100,101',  '运维部门',   5, '管理员', '15888888888', 'contact@example.com', '0', '0', 'admin', sysdate(), '', null);
insert into sys_dept values(108,  102, '0,100,102',  '市场部门',   1, '管理员', '15888888888', 'contact@example.com', '0', '0', 'admin', sysdate(), '', null);
insert into sys_dept values(109,  102, '0,100,102',  '财务部门',   2, '管理员', '15888888888', 'contact@example.com', '0', '0', 'admin', sysdate(), '', null);


-- ----------------------------
-- 2、用户信息表（含会话版本与强制改密标志、账号全局唯一约束）
-- ----------------------------
drop table if exists sys_user;
create table sys_user (
  user_id           bigint(20)      not null auto_increment    comment '用户ID',
  dept_id           bigint(20)      default null               comment '部门ID',
  user_name         varchar(30)     not null                   comment '用户账号',
  nick_name         varchar(30)     not null                   comment '用户昵称',
  user_type         varchar(2)      default '00'               comment '用户类型（00系统用户）',
  email             varchar(50)     default ''                 comment '用户邮箱',
  phonenumber       varchar(11)     default ''                 comment '手机号码',
  sex               char(1)         default '0'                comment '用户性别（0男 1女 2未知）',
  avatar            varchar(100)    default ''                 comment '头像地址',
  password          varchar(100)    default ''                 comment '密码',
  status            char(1)         default '0'                comment '账号状态（0正常 1停用）',
  del_flag          char(1)         default '0'                comment '删除标志（0代表存在 2代表删除）',
  login_ip          varchar(128)    default ''                 comment '最后登录IP',
  login_date        datetime                                   comment '最后登录时间',
  pwd_update_date   datetime                                   comment '密码最后更新时间',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  remark            varchar(500)    default null               comment '备注',
  session_version   bigint          not null default 0         comment '会话版本（重置密码/改密后递增使旧会话失效）',
  must_change_password tinyint(1)   not null default 0         comment '是否强制改密（0否 1是）',
  primary key (user_id),
  unique key uk_sys_user_user_name (user_name)
) engine=innodb auto_increment=100 comment = '用户信息表';

insert into sys_user values(1,  103, 'admin', '管理员', '00', 'admin@example.com', '15888888888', '1', '', '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0', '127.0.0.1', sysdate(), sysdate(), 'admin', sysdate(), '', null, '管理员', 0, 0);
insert into sys_user values(2,  105, 'test',   '测试用户', '00', 'test@example.com',  '15666666666', '1', '', '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0', '127.0.0.1', sysdate(), sysdate(), 'admin', sysdate(), '', null, '测试员', 0, 0);


-- ----------------------------
-- 3、角色信息表（含有效名称/权限字符生成列及唯一约束，逻辑删除后释放唯一性）
-- ----------------------------
drop table if exists sys_role;
create table sys_role (
  role_id              bigint(20)      not null auto_increment    comment '角色ID',
  role_name            varchar(30)     not null                   comment '角色名称',
  role_key             varchar(100)    not null                   comment '角色权限字符串',
  role_sort            int(4)          not null                   comment '显示顺序',
  data_scope           char(1)         default '1'                comment '数据范围（1：全部数据权限 2：自定数据权限 3：本部门数据权限 4：本部门及以下数据权限 5：仅本人数据权限）',
  menu_check_strictly  tinyint(1)      default 1                  comment '菜单树选择项是否关联显示',
  dept_check_strictly  tinyint(1)      default 1                  comment '部门树选择项是否关联显示',
  status               char(1)         not null                   comment '角色状态（0正常 1停用）',
  del_flag             char(1)         default '0'                comment '删除标志（0代表存在 2代表删除）',
  create_by            varchar(64)     default ''                 comment '创建者',
  create_time          datetime                                   comment '创建时间',
  update_by            varchar(64)     default ''                 comment '更新者',
  update_time          datetime                                   comment '更新时间',
  remark               varchar(500)    default null               comment '备注',
  active_role_name     varchar(30)     generated always as (case when del_flag = '0' then role_name else null end) virtual comment '有效角色名称（唯一约束用）',
  active_role_key      varchar(100)    generated always as (case when del_flag = '0' then role_key else null end) virtual comment '有效权限字符（唯一约束用）',
  primary key (role_id),
  unique key uk_sys_role_active_name (active_role_name),
  unique key uk_sys_role_active_key (active_role_key)
) engine=innodb auto_increment=100 comment = '角色信息表';

insert into sys_role (role_id, role_name, role_key, role_sort, data_scope, menu_check_strictly, dept_check_strictly, status, del_flag, create_by, create_time, update_by, update_time, remark)
values('1', '超级管理员', 'admin',  1, 1, 1, 1, '0', '0', 'admin', sysdate(), '', null, '超级管理员');
insert into sys_role (role_id, role_name, role_key, role_sort, data_scope, menu_check_strictly, dept_check_strictly, status, del_flag, create_by, create_time, update_by, update_time, remark)
values('2', '普通角色',   'common', 2, 2, 1, 1, '0', '0', 'admin', sysdate(), '', null, '普通角色');


-- ----------------------------
-- 4、菜单权限表
-- 仅保留需求范围内的系统管理（用户/角色/菜单）、日志查询及部门只读权限。
-- ----------------------------
drop table if exists sys_menu;
create table sys_menu (
  menu_id           bigint(20)      not null auto_increment    comment '菜单ID',
  menu_name         varchar(50)     not null                   comment '菜单名称',
  parent_id         bigint(20)      default 0                  comment '父菜单ID',
  order_num         int(4)          default 0                  comment '显示顺序',
  path              varchar(200)    default ''                 comment '路由地址',
  component         varchar(255)    default null               comment '组件路径',
  query             varchar(255)    default null               comment '路由参数',
  route_name        varchar(50)     default ''                 comment '路由名称',
  is_frame          int(1)          default 1                  comment '是否为外链（0是 1否）',
  is_cache          int(1)          default 0                  comment '是否缓存（0缓存 1不缓存）',
  menu_type         char(1)         default ''                 comment '菜单类型（M目录 C菜单 F按钮）',
  visible           char(1)         default 0                  comment '菜单状态（0显示 1隐藏）',
  status            char(1)         default 0                  comment '菜单状态（0正常 1停用）',
  perms             varchar(100)    default null               comment '权限标识',
  icon              varchar(100)    default '#'                comment '菜单图标',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  remark            varchar(500)    default ''                 comment '备注',
  primary key (menu_id)
) engine=innodb auto_increment=2000 comment = '菜单权限表';

-- 一级菜单
insert into sys_menu values('1', '系统管理', '0', '1', 'system',           null, '', '', 1, 0, 'M', '0', '0', '', 'system',   'admin', sysdate(), '', null, '系统管理目录');
-- 二级菜单
insert into sys_menu values('100',  '用户管理', '1',   '1', 'user',       'system/user/index',        '', '', 1, 0, 'C', '0', '0', 'system:user:list',        'user',          'admin', sysdate(), '', null, '用户管理菜单');
insert into sys_menu values('101',  '角色管理', '1',   '2', 'role',       'system/role/index',        '', '', 1, 0, 'C', '0', '0', 'system:role:list',        'peoples',       'admin', sysdate(), '', null, '角色管理菜单');
insert into sys_menu values('102',  '菜单管理', '1',   '3', 'menu',       'system/menu/index',        '', '', 1, 0, 'C', '0', '0', 'system:menu:list',        'tree-table',    'admin', sysdate(), '', null, '菜单管理菜单');
insert into sys_menu values('108',  '日志管理', '1',   '9', 'log',        '',                         '', '', 1, 0, 'M', '0', '0', '',                        'log',           'admin', sysdate(), '', null, '日志管理菜单');
-- 三级菜单
insert into sys_menu values('500',  '操作日志', '108', '1', 'operlog',    'monitor/operlog/index',    '', '', 1, 0, 'C', '0', '0', 'monitor:operlog:list',    'form',          'admin', sysdate(), '', null, '操作日志菜单');
insert into sys_menu values('501',  '登录日志', '108', '2', 'logininfor', 'monitor/logininfor/index', '', '', 1, 0, 'C', '0', '0', 'monitor:logininfor:list', 'logininfor',    'admin', sysdate(), '', null, '登录日志菜单');
-- 用户管理按钮
insert into sys_menu values('1000', '用户查询', '100', '1',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:user:query',          '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1001', '用户新增', '100', '2',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:user:add',            '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1002', '用户修改', '100', '3',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:user:edit',           '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1003', '用户删除', '100', '4',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:user:remove',         '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1004', '用户导出', '100', '5',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:user:export',         '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1005', '用户导入', '100', '6',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:user:import',         '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1006', '重置密码', '100', '7',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:user:resetPwd',       '#', 'admin', sysdate(), '', null, '');
-- 角色管理按钮
insert into sys_menu values('1007', '角色查询', '101', '1',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:role:query',          '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1008', '角色新增', '101', '2',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:role:add',            '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1009', '角色修改', '101', '3',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:role:edit',           '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1010', '角色删除', '101', '4',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:role:remove',         '#', 'admin', sysdate(), '', null, '');
-- 菜单管理按钮
insert into sys_menu values('1012', '菜单查询', '102', '1',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:menu:query',          '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1013', '菜单新增', '102', '2',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:menu:add',            '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1014', '菜单修改', '102', '3',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:menu:edit',           '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1015', '菜单删除', '102', '4',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:menu:remove',         '#', 'admin', sysdate(), '', null, '');
-- 操作日志按钮（仅查询与导出）
insert into sys_menu values('1039', '操作查询', '500', '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:operlog:query',      '#', 'admin', sysdate(), '', null, '');
-- 登录日志按钮（仅查询与导出）
insert into sys_menu values('1042', '登录查询', '501', '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:logininfor:query',   '#', 'admin', sysdate(), '', null, '');


-- ----------------------------
-- 5、用户和角色关联表  用户N-1角色
-- ----------------------------
drop table if exists sys_user_role;
create table sys_user_role (
  user_id   bigint(20) not null comment '用户ID',
  role_id   bigint(20) not null comment '角色ID',
  primary key(user_id, role_id)
) engine=innodb comment = '用户和角色关联表';

insert into sys_user_role values ('1', '1');
insert into sys_user_role values ('2', '2');


-- ----------------------------
-- 6、角色和菜单关联表  角色1-N菜单
-- ----------------------------
drop table if exists sys_role_menu;
create table sys_role_menu (
  role_id   bigint(20) not null comment '角色ID',
  menu_id   bigint(20) not null comment '菜单ID',
  primary key(role_id, menu_id)
) engine=innodb comment = '角色和菜单关联表';

insert into sys_role_menu values ('2', '1');
insert into sys_role_menu values ('2', '100');
insert into sys_role_menu values ('2', '101');
insert into sys_role_menu values ('2', '102');
insert into sys_role_menu values ('2', '108');
insert into sys_role_menu values ('2', '500');
insert into sys_role_menu values ('2', '501');
insert into sys_role_menu values ('2', '1000');
insert into sys_role_menu values ('2', '1001');
insert into sys_role_menu values ('2', '1002');
insert into sys_role_menu values ('2', '1003');
insert into sys_role_menu values ('2', '1004');
insert into sys_role_menu values ('2', '1005');
insert into sys_role_menu values ('2', '1006');
insert into sys_role_menu values ('2', '1007');
insert into sys_role_menu values ('2', '1008');
insert into sys_role_menu values ('2', '1009');
insert into sys_role_menu values ('2', '1010');
insert into sys_role_menu values ('2', '1012');
insert into sys_role_menu values ('2', '1013');
insert into sys_role_menu values ('2', '1014');
insert into sys_role_menu values ('2', '1015');
insert into sys_role_menu values ('2', '1039');
insert into sys_role_menu values ('2', '1042');

-- ----------------------------
-- 7、角色和部门关联表  角色1-N部门
-- ----------------------------
drop table if exists sys_role_dept;
create table sys_role_dept (
  role_id   bigint(20) not null comment '角色ID',
  dept_id   bigint(20) not null comment '部门ID',
  primary key(role_id, dept_id)
) engine=innodb comment = '角色和部门关联表';

insert into sys_role_dept values ('2', '100');
insert into sys_role_dept values ('2', '101');
insert into sys_role_dept values ('2', '105');


-- ----------------------------
-- 8、操作日志记录
-- ----------------------------
drop table if exists sys_oper_log;
create table sys_oper_log (
  oper_id           bigint(20)      not null auto_increment    comment '日志主键',
  title             varchar(50)     default ''                 comment '模块标题',
  business_type     int(2)          default 0                  comment '业务类型（0其它 1新增 2修改 3删除）',
  method            varchar(200)    default ''                 comment '方法名称',
  request_method    varchar(10)     default ''                 comment '请求方式',
  operator_type     int(1)          default 0                  comment '操作类别（0其它 1后台用户 2手机端用户）',
  oper_name         varchar(50)     default ''                 comment '操作人员',
  dept_name         varchar(50)     default ''                 comment '部门名称',
  oper_url          varchar(255)    default ''                 comment '请求URL',
  oper_ip           varchar(128)    default ''                 comment '主机地址',
  oper_location     varchar(255)    default ''                 comment '操作地点',
  oper_param        varchar(2000)   default ''                 comment '请求参数',
  json_result       varchar(2000)   default ''                 comment '返回参数',
  status            int(1)          default 0                  comment '操作状态（0正常 1异常）',
  error_msg         varchar(2000)   default ''                 comment '错误消息',
  oper_time         datetime                                   comment '操作时间',
  cost_time         bigint(20)      default 0                  comment '消耗时间',
  primary key (oper_id),
  key idx_sys_oper_log_bt (business_type),
  key idx_sys_oper_log_s  (status),
  key idx_sys_oper_log_ot (oper_time)
) engine=innodb auto_increment=100 comment = '操作日志记录';


-- ----------------------------
-- 9、字典类型表
-- ----------------------------
drop table if exists sys_dict_type;
create table sys_dict_type
(
  dict_id          bigint(20)      not null auto_increment    comment '字典主键',
  dict_name        varchar(100)    default ''                 comment '字典名称',
  dict_type        varchar(100)    default ''                 comment '字典类型',
  status           char(1)         default '0'                comment '状态（0正常 1停用）',
  create_by        varchar(64)     default ''                 comment '创建者',
  create_time      datetime                                   comment '创建时间',
  update_by        varchar(64)     default ''                 comment '更新者',
  update_time      datetime                                   comment '更新时间',
  remark           varchar(500)    default null               comment '备注',
  primary key (dict_id),
  unique (dict_type)
) engine=innodb auto_increment=100 comment = '字典类型表';

insert into sys_dict_type values(1,  '用户性别', 'sys_user_sex',        '0', 'admin', sysdate(), '', null, '用户性别列表');
insert into sys_dict_type values(2,  '菜单状态', 'sys_show_hide',       '0', 'admin', sysdate(), '', null, '菜单状态列表');
insert into sys_dict_type values(3,  '系统开关', 'sys_normal_disable',  '0', 'admin', sysdate(), '', null, '系统开关列表');
insert into sys_dict_type values(6,  '系统是否', 'sys_yes_no',          '0', 'admin', sysdate(), '', null, '系统是否列表');
insert into sys_dict_type values(9,  '操作类型', 'sys_oper_type',       '0', 'admin', sysdate(), '', null, '操作类型列表');
insert into sys_dict_type values(10, '系统状态', 'sys_common_status',   '0', 'admin', sysdate(), '', null, '登录状态列表');


-- ----------------------------
-- 10、字典数据表
-- ----------------------------
drop table if exists sys_dict_data;
create table sys_dict_data
(
  dict_code        bigint(20)      not null auto_increment    comment '字典编码',
  dict_sort        int(4)          default 0                  comment '字典排序',
  dict_label       varchar(100)    default ''                 comment '字典标签',
  dict_value       varchar(100)    default ''                 comment '字典键值',
  dict_type        varchar(100)    default ''                 comment '字典类型',
  css_class        varchar(100)    default null               comment '样式属性（其他样式扩展）',
  list_class       varchar(100)    default null               comment '表格回显样式',
  is_default       char(1)         default 'N'                comment '是否默认（Y是 N否）',
  status           char(1)         default '0'                comment '状态（0正常 1停用）',
  create_by        varchar(64)     default ''                 comment '创建者',
  create_time      datetime                                   comment '创建时间',
  update_by        varchar(64)     default ''                 comment '更新者',
  update_time      datetime                                   comment '更新时间',
  remark           varchar(500)    default null               comment '备注',
  primary key (dict_code),
  unique key uk_dict_type_value (dict_type, dict_value)
) engine=innodb auto_increment=100 comment = '字典数据表';

insert into sys_dict_data values(1,  1,  '男',       '0',       'sys_user_sex',        '',   '',        'Y', '0', 'admin', sysdate(), '', null, '性别男');
insert into sys_dict_data values(2,  2,  '女',       '1',       'sys_user_sex',        '',   '',        'N', '0', 'admin', sysdate(), '', null, '性别女');
insert into sys_dict_data values(3,  3,  '未知',     '2',       'sys_user_sex',        '',   '',        'N', '0', 'admin', sysdate(), '', null, '性别未知');
insert into sys_dict_data values(4,  1,  '显示',     '0',       'sys_show_hide',       '',   'primary', 'Y', '0', 'admin', sysdate(), '', null, '显示菜单');
insert into sys_dict_data values(5,  2,  '隐藏',     '1',       'sys_show_hide',       '',   'danger',  'N', '0', 'admin', sysdate(), '', null, '隐藏菜单');
insert into sys_dict_data values(6,  1,  '正常',     '0',       'sys_normal_disable',  '',   'primary', 'Y', '0', 'admin', sysdate(), '', null, '正常状态');
insert into sys_dict_data values(7,  2,  '停用',     '1',       'sys_normal_disable',  '',   'danger',  'N', '0', 'admin', sysdate(), '', null, '停用状态');
insert into sys_dict_data values(12, 1,  '是',       'Y',       'sys_yes_no',          '',   'primary', 'Y', '0', 'admin', sysdate(), '', null, '系统默认是');
insert into sys_dict_data values(13, 2,  '否',       'N',       'sys_yes_no',          '',   'danger',  'N', '0', 'admin', sysdate(), '', null, '系统默认否');
insert into sys_dict_data values(18, 99, '其他',     '0',       'sys_oper_type',       '',   'info',    'N', '0', 'admin', sysdate(), '', null, '其他操作');
insert into sys_dict_data values(19, 1,  '新增',     '1',       'sys_oper_type',       '',   'info',    'N', '0', 'admin', sysdate(), '', null, '新增操作');
insert into sys_dict_data values(20, 2,  '修改',     '2',       'sys_oper_type',       '',   'info',    'N', '0', 'admin', sysdate(), '', null, '修改操作');
insert into sys_dict_data values(21, 3,  '删除',     '3',       'sys_oper_type',       '',   'danger',  'N', '0', 'admin', sysdate(), '', null, '删除操作');
insert into sys_dict_data values(22, 4,  '授权',     '4',       'sys_oper_type',       '',   'primary', 'N', '0', 'admin', sysdate(), '', null, '授权操作');
insert into sys_dict_data values(23, 5,  '导出',     '5',       'sys_oper_type',       '',   'warning', 'N', '0', 'admin', sysdate(), '', null, '导出操作');
insert into sys_dict_data values(24, 6,  '导入',     '6',       'sys_oper_type',       '',   'warning', 'N', '0', 'admin', sysdate(), '', null, '导入操作');
insert into sys_dict_data values(28, 1,  '成功',     '0',       'sys_common_status',   '',   'primary', 'N', '0', 'admin', sysdate(), '', null, '正常状态');
insert into sys_dict_data values(29, 2,  '失败',     '1',       'sys_common_status',   '',   'danger',  'N', '0', 'admin', sysdate(), '', null, '停用状态');


-- ----------------------------
-- 11、参数配置表
-- ----------------------------
drop table if exists sys_config;
create table sys_config (
  config_id         int(5)          not null auto_increment    comment '参数主键',
  config_name       varchar(100)    default ''                 comment '参数名称',
  config_key        varchar(100)    default ''                 comment '参数键名',
  config_value      varchar(500)    default ''                 comment '参数键值',
  config_type       char(1)         default 'N'                comment '系统内置（Y是 N否）',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  remark            varchar(500)    default null               comment '备注',
  primary key (config_id)
) engine=innodb auto_increment=100 comment = '参数配置表';

insert into sys_config values(2, '用户管理-账号初始密码',         'sys.user.initPassword',            '123456',        'Y', 'admin', sysdate(), '', null, '初始化密码 123456' );
insert into sys_config values(4, '账号自助-验证码开关',           'sys.account.captchaEnabled',       'true',          'Y', 'admin', sysdate(), '', null, '是否开启验证码功能（true开启，false关闭）');
insert into sys_config values(6, '用户登录-黑名单列表',           'sys.login.blackIPList',            '',              'Y', 'admin', sysdate(), '', null, '设置登录IP黑名单限制，多个匹配项以;分隔，支持匹配（*通配、网段）');


-- ----------------------------
-- 12、系统访问记录
-- ----------------------------
drop table if exists sys_logininfor;
create table sys_logininfor (
  info_id        bigint(20)     not null auto_increment   comment '访问ID',
  user_name      varchar(50)    default ''                comment '用户账号',
  ipaddr         varchar(128)   default ''                comment '登录IP地址',
  login_location varchar(255)   default ''                comment '登录地点',
  browser        varchar(50)    default ''                comment '浏览器类型',
  os             varchar(50)    default ''                comment '操作系统',
  status         char(1)        default '0'               comment '登录状态（0成功 1失败）',
  msg            varchar(255)   default ''                comment '提示消息',
  login_time     datetime                                 comment '访问时间',
  primary key (info_id),
  key idx_sys_logininfor_s  (status),
  key idx_sys_logininfor_lt (login_time)
) engine=innodb auto_increment=100 comment = '系统访问记录';


-- ============================================================================
-- 门户业务表
-- ============================================================================

-- ----------------------------
-- 13、公开目录版本表（单行，用于缓存键与事务串行化）
-- ----------------------------
drop table if exists portal_catalog_revision;
create table portal_catalog_revision (
    id bigint not null primary key,
    revision bigint not null default 0,
    create_by varchar(64) not null default '',
    create_time datetime(6) not null default current_timestamp(6),
    update_by varchar(64) not null default '',
    update_time datetime(6) not null default current_timestamp(6)
) engine=innodb default charset=utf8mb4;

insert into portal_catalog_revision (id) values (1);

-- ----------------------------
-- 14、图片资源表
-- ----------------------------
drop table if exists portal_asset;
create table portal_asset (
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

-- ----------------------------
-- 15、产品分类表
-- ----------------------------
drop table if exists portal_category;
create table portal_category (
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

-- ----------------------------
-- 16、产品表
-- ----------------------------
drop table if exists portal_product;
create table portal_product (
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

-- ----------------------------
-- 17、产品详情图片关联表
-- ----------------------------
drop table if exists portal_product_image;
create table portal_product_image (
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

-- ----------------------------
-- 18、产品状态变更日志表
-- ----------------------------
drop table if exists portal_product_status_log;
create table portal_product_status_log (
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

-- ----------------------------
-- 19、访客留言表
-- ----------------------------
drop table if exists portal_message;
create table portal_message (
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


-- ============================================================================
-- 门户菜单、角色模板及字典种子
-- ============================================================================
START TRANSACTION;

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, create_by, create_time)
VALUES ('产品管理', 0, 20, '/catalog', 'M', 'migration', NOW());
SET @catalog_menu = LAST_INSERT_ID();

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, create_by, create_time)
VALUES ('产品分类', @catalog_menu, 1, 'categories', 'catalog/categories/index', 'C', 'catalog:category:list', 'migration', NOW());
SET @category_menu = LAST_INSERT_ID();

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, create_by, create_time)
VALUES ('产品列表', @catalog_menu, 2, 'products', 'catalog/products/index', 'C', 'catalog:product:list', 'migration', NOW());
SET @product_menu = LAST_INSERT_ID();

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, menu_type, create_by, create_time)
VALUES ('访客管理', 0, 21, '/visitor', 'M', 'migration', NOW());
SET @visitor_menu = LAST_INSERT_ID();

INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, menu_type, perms, create_by, create_time)
VALUES ('访客留言', @visitor_menu, 1, 'messages', 'visitor/messages/index', 'C', 'visitor:message:list', 'migration', NOW());
SET @message_menu = LAST_INSERT_ID();

INSERT INTO sys_menu (menu_name, parent_id, order_num, menu_type, perms, create_by, create_time) VALUES
    ('查看分类', @category_menu, 1, 'F', 'catalog:category:query', 'migration', NOW()),
    ('新增分类', @category_menu, 2, 'F', 'catalog:category:add', 'migration', NOW()),
    ('编辑分类', @category_menu, 3, 'F', 'catalog:category:edit', 'migration', NOW()),
    ('启停分类', @category_menu, 4, 'F', 'catalog:category:status', 'migration', NOW()),
    ('删除分类', @category_menu, 5, 'F', 'catalog:category:remove', 'migration', NOW()),
    ('查看产品', @product_menu, 1, 'F', 'catalog:product:query', 'migration', NOW()),
    ('新增产品', @product_menu, 2, 'F', 'catalog:product:add', 'migration', NOW()),
    ('编辑产品', @product_menu, 3, 'F', 'catalog:product:edit', 'migration', NOW()),
    ('上架产品', @product_menu, 4, 'F', 'catalog:product:publish', 'migration', NOW()),
    ('下架产品', @product_menu, 5, 'F', 'catalog:product:unpublish', 'migration', NOW()),
    ('删除产品', @product_menu, 6, 'F', 'catalog:product:remove', 'migration', NOW()),
    ('查看留言', @message_menu, 1, 'F', 'visitor:message:query', 'migration', NOW()),
    ('处理留言', @message_menu, 2, 'F', 'visitor:message:handle', 'migration', NOW()),
    ('查看联系方式', @message_menu, 3, 'F', 'visitor:message:contact', 'migration', NOW()),
    ('导出留言', @message_menu, 4, 'F', 'visitor:message:export', 'migration', NOW()),
    ('删除留言', @message_menu, 5, 'F', 'visitor:message:remove', 'migration', NOW());

INSERT INTO sys_role (role_name, role_key, role_sort, data_scope, status, create_by, create_time) VALUES
    ('门户运营', 'portal:operator', 20, '1', '0', 'migration', NOW()),
    ('门户内容编辑', 'portal:editor', 21, '1', '0', 'migration', NOW()),
    ('门户客服', 'portal:support', 22, '3', '0', 'migration', NOW()),
    ('门户只读', 'portal:viewer', 23, '3', '0', 'migration', NOW());

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
FROM sys_role r CROSS JOIN sys_menu m
WHERE (r.role_key = 'portal:operator' AND (m.menu_id IN (@catalog_menu, @category_menu, @product_menu)
         OR m.parent_id IN (@category_menu, @product_menu)))
   OR (r.role_key = 'portal:editor' AND (m.menu_id IN (@catalog_menu, @category_menu, @product_menu)
         OR m.perms IN ('catalog:category:query', 'catalog:product:query', 'catalog:product:edit')))
   OR (r.role_key = 'portal:support' AND (m.menu_id IN (@visitor_menu, @message_menu)
         OR m.perms IN ('visitor:message:query', 'visitor:message:handle')))
   OR (r.role_key = 'portal:viewer' AND (m.menu_id IN (@catalog_menu, @category_menu, @product_menu, @visitor_menu, @message_menu)
         OR m.perms IN ('catalog:category:query', 'catalog:product:query', 'visitor:message:query')));

INSERT INTO sys_dict_type (dict_name, dict_type, create_by, create_time) VALUES
    ('产品发布状态', 'portal_product_status', 'migration', NOW()),
    ('留言处理状态', 'portal_message_status', 'migration', NOW());

INSERT INTO sys_dict_data (dict_sort, dict_label, dict_value, dict_type, list_class, create_by, create_time) VALUES
    (0, '草稿', '0', 'portal_product_status', 'info', 'migration', NOW()),
    (1, '已上架', '1', 'portal_product_status', 'success', 'migration', NOW()),
    (2, '已下架', '2', 'portal_product_status', 'warning', 'migration', NOW()),
    (0, '待处理', '0', 'portal_message_status', 'warning', 'migration', NOW()),
    (1, '已处理', '1', 'portal_message_status', 'success', 'migration', NOW()),
    (2, '已忽略', '2', 'portal_message_status', 'info', 'migration', NOW());

COMMIT;
