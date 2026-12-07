# Instrument Portal 后端

仪表设备公司门户的 Java 后端。当前提供管理后台基础 API，官网公开 API 和门户业务的设计见 [后端实现方案](../docs/backend-implementation-plan.md)。

生产环境的镜像构建、云服务器上线和备份回滚见 [后端云部署手册](../docs/backend-deployment.md)。

## 模块

| 模块 | 职责 |
| --- | --- |
| `admin` | Spring Boot 启动入口 `com.instrument.InstrumentApplication`、Controller 与运行配置 |
| `framework` | Spring Security、JWT 与 Redis 会话、权限、切面与运行时配置 |
| `system` | 用户、角色、菜单、部门、字典、日志等系统管理业务和 MyBatis Mapper |
| `portal` | 产品目录、发布、图片资源、访客留言及 MyBatis Mapper |
| `common` | 通用工具、注解、响应与分页对象 |

## 本地运行

### 1. 准备依赖和数据库

使用 JDK 17 或更高版本（建议 JDK 21）、Maven 3.9+、MySQL 8 和 Redis。启动 MySQL 与 Redis 后，从仓库根目录用 `mysql --default-character-set=utf8mb4 -u <用户名> -p` 登录 MySQL。用有建库权限的本地账号执行以下命令。

```sql
CREATE DATABASE instrument_portal DEFAULT CHARACTER SET utf8mb4;
USE instrument_portal;
SOURCE backend/sql/instrument_portal_init.sql;
```

[初始化脚本](sql/instrument_portal_init.sql)（位于 `backend/sql/`，与增量脚本同级）是唯一的建库脚本，一次执行即完成全部初始化，包含：

- 系统表：部门、用户（含会话版本、强制改密标志、账号全局唯一约束）、角色（含有效名称/权限字符唯一约束）、菜单、用户角色/角色菜单/角色部门关联、操作日志、字典、参数、登录日志。
- 门户业务表：目录版本、图片资源、产品分类、产品、产品详情图片、产品状态日志、访客留言。
- 种子数据：三个一级部门、管理员与测试账号、系统管理菜单及权限码、门户菜单与运营/内容编辑/客服/只读四个角色模板、系统与门户字典、登录参数。

| 部门 | ID | 人员归属 |
| --- | --- | --- |
| 系统管理部 | `1` | 系统负责人，预置管理员 `admin` |
| 产品运营部 | `2` | 运营管理员、内容编辑，预置测试账号 `test` 使用门户运营角色 |
| 客户服务部 | `3` | 销售和客服人员 |

只读访客归属其实际部门，按需分配只读角色。

脚本含 `DROP TABLE IF EXISTS`，会删除并重建同名表，**只能在本地空库执行**。需求范围外的若依遗留模块（岗位、公告、参数/字典维护、在线用户、服务/缓存监控、系统工具等）不在脚本中。管理员按职责为用户分配角色。访客留言使用共享收件箱，客服角色默认可查询和处理留言，完整联系方式、导出和删除分别授权。

已有库先备份并暂停应用写入，再按文件名版本顺序执行尚未应用的 [增量脚本](sql/migrations/)。

1. [V20261201_01](sql/migrations/V20261201_01__remove_unused_admin_permissions.sql) 清理已退役的部门列表和日志导出权限。
2. [V20261203_01](sql/migrations/V20261203_01__upgrade_legacy_schema_for_portal.sql) 补齐旧库的门户表、用户会话和角色约束，以及门户菜单、角色模板和字典。执行前检查账号名、有效角色名称和权限字符是否有重复，唯一索引遇到冲突会中止。
3. [V20261204_01](sql/migrations/V20261204_01__align_admin_requirement_fields.sql) 对齐后台管理端需求规定的物理列、默认值、约束和审计字段。用遇错即停止的 MySQL 客户端执行。预检报出数据冲突时，修正后再重跑。见[数据库字段与扩展说明](../docs/admin-database-field-spec.md)。
4. [V20261205_01](sql/migrations/V20261205_01__remove_legacy_posts.sql) 删除遗留的岗位表 `sys_post`、用户岗位关联表 `sys_user_post`，并清理岗位菜单及其角色授权。
5. [V20261205_02](sql/migrations/V20261205_02__remove_legacy_notices.sql) 删除遗留的公告表 `sys_notice` 和已读记录表 `sys_notice_read`，并清理公告菜单及其角色授权。
6. [V20261205_03](sql/migrations/V20261205_03__remove_legacy_initial_password.sql) 清理旧库中的初始密码参数。执行后从应用使用的 Redis 库删除旧缓存键 `sys_config:sys.user.initPassword`，再启动新版后端。
7. [V20261206_01](sql/migrations/V20261206_01__share_visitor_message_inbox.sql) 更新共享收件箱的留言索引，允许留言的旧部门字段为空。
8. [V20261206_02](sql/migrations/V20261206_02__drop_unused_visitor_message_fields.sql) 移除留言的部门、并发版本和隐私说明版本列，保留原留言记录和其余字段。
9. [V20261207_01](sql/migrations/V20261207_01__dept_management_grantable.sql) 部门管理改为权限码授权，补齐部门新增/编辑按钮权限；超级管理员可将部门管理分配给其他角色。

用当前初始化脚本创建的空库已包含这些调整。

#### 导入产品示例数据

[产品示例 SQL](sql/seed/portal_product_samples.sql)包含 12 条示例产品及其分类、图片资源记录和详情图关联。先用当前初始化脚本建库，或将已有库升级到 V20261204_01，再在连接到目标库的 MySQL 客户端中执行以下命令。导入保留示例 ID，目标库中已有相同 ID 时会停止。请使用遇错即停止的客户端。

```sql
SOURCE backend/sql/seed/portal_product_samples.sql
```

上述路径相对于仓库根目录。图片文件位于 `portal-assets/`。导入到其他环境时，将 SQL 中 `portal_asset.object_key` 对应的文件按原文件名复制到目标图片存储目录。

### 2. 配置本地连接

在仓库根目录的 `config/` 下创建 `application-dev.yml`。把示例中的数据库用户名、密码和 JWT 密钥替换为本机配置，Redis 启用认证时填写其密码。上传目录默认是工作目录下的 `uploads/`，也可用 `INSTRUMENT_UPLOAD_DIR` 指定。

```yaml
spring:
  datasource:
    druid:
      master:
        url: "jdbc:mysql://localhost:3306/instrument_portal?serverTimezone=Asia/Shanghai"
        username: "your_mysql_user"
        password: "your_mysql_password"
  data:
    redis:
      host: localhost
      port: 6379
      database: 0
      password: ""
token:
  secret: "replace_with_a_random_local_secret"
portal:
  messages:
    encryption-key: ""
    lookup-key: ""
```

门户图片存放在服务器本地。通过 `portal.assets.storage-path` 可指定存储目录，未配置时使用 `instrument.profile` 的同级 `portal-assets` 目录。升级使用旧默认目录的环境时，暂停图片上传，并将 `portal-objects` 中的文件按原名复制到 `portal-assets` 后再启动新版。通过授权接口预览原图，通过官网接口读取已公开图片。产品下架或分类停用后，失去全部有效公开关联的图片会随即撤回。

启用访客留言前，为 `encryption-key` 和 `lookup-key` 各生成一个独立的 32 字节随机密钥，以 Base64 表示。留空时留言服务返回 503。访客须勾选同意隐私说明后才能提交。可用 `portal.messages.blocked-words` 配置逗号分隔的敏感词，用 `portal.messages.captcha-per-minute` 配置每个来源每分钟获取验证码的次数。

`config/application-dev.yml` 由 Git 忽略。以仓库根目录为工作目录启用 `dev` profile 时，Spring Boot 会自动加载这个 JAR 外部文件。默认配置位于 `admin/src/main/resources/` 下的 [application.yml](admin/src/main/resources/application.yml) 和 [application-druid.yml](admin/src/main/resources/application-druid.yml)。

后端启动前须在本地配置中填写 `token.secret`，或设置环境变量 `INSTRUMENT_TOKEN_SECRET`。使用独立生成的随机密钥。切换签名密钥后，已登录的用户须重新登录。

数据源默认值可用 `INSTRUMENT_DB_URL`、`INSTRUMENT_DB_USER`、`INSTRUMENT_DB_PASSWORD` 覆盖。接口文档默认关闭，开发时可用 `INSTRUMENT_API_DOCS=true` 和 `INSTRUMENT_SWAGGER=true` 开启。跨域默认关闭（Caddy/vite 代理的同源部署），确需跨域时用 `INSTRUMENT_CORS_ORIGINS` 配置逗号分隔的来源白名单。

默认的 [Logback 配置](admin/src/main/resources/logback.xml) 将文件日志写入工作目录下的 `logs/`。也可用 `INSTRUMENT_LOG_DIR` 指定其他可写目录。

管理员重置密码和批量导入新用户使用系统初始密码。部署时可通过 `INSTRUMENT_INITIAL_PASSWORD` 指定 5–20 位口令，未配置或留空时使用 `123456`。用户使用初始密码登录后须先改密，新密码按常规密码规则校验。

### 3. 构建、启动与验证

在仓库根目录执行以下命令。

```powershell
mvn -f backend/pom.xml clean verify
java -jar backend/admin/target/admin.jar --spring.profiles.active=druid,dev
```

在 IDEA 中，运行 `InstrumentApplication`，将工作目录设为仓库根目录，并把 `--spring.profiles.active=druid,dev` 填入 **Program arguments**。如果运行配置还带有指向资源目录的 `--spring.config.additional-location`，删除该参数。数据库凭据在 `config/application-dev.yml` 中维护。

默认监听 `http://localhost:8080`。管理端接口统一位于 `/api/admin` 前缀下。启动后可在另一个终端请求验证码接口，检查服务和验证码配置。

```powershell
curl.exe http://localhost:8080/api/admin/captchaImage
```

后台登录默认使用 4 位字符图形验证码（`instrument.captchaType: char`），输入时不区分大小写。

用 `username` 和 `password` 请求 `POST /api/admin/login`。验证码启用时，一并提交验证码答案 `code` 和验证码接口返回的 `uuid`。登录成功后，取响应 `data.token` 中的令牌，用 `Authorization: Bearer <token>` 请求 `GET /api/admin/getInfo` 和 `GET /api/admin/getRouters`，检查用户信息和菜单。

管理员重置密码后，原会话失效，使用初始凭据登录的用户须通过 `PUT /api/admin/system/user/profile/updatePwd` 改密，再用新密码登录。运维可按权限通过 `GET /monitor/operlog/list` 和 `GET /monitor/logininfor/list` 分页查询审计记录。内置超级管理员在「系统管理 → 部门管理」维护部门树。用户归属和角色授权表单从部门树选择部门。

业务接口及权限见 [OpenAPI 文件](../docs/instrument-portal.openapi.json)。验收步骤见 [测试用例](../docs/test-cases.md)。

## 许可

本项目基于 RuoYi-Vue（MIT License）二次开发，原始许可与版权声明见 [LICENSE](LICENSE)。
