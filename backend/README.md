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
SOURCE instrument_portal_init.sql;
```

[初始化脚本](../instrument_portal_init.sql)（位于项目根目录）是唯一的建库脚本，一次执行即完成全部初始化，包含：

- 系统表：部门、用户（含会话版本、强制改密标志、账号全局唯一约束）、角色（含有效名称/权限字符唯一约束）、菜单、用户角色/角色菜单/角色部门关联、操作日志、字典、参数、登录日志。
- 门户业务表：目录版本、图片资源、产品分类、产品、产品详情图片、产品状态日志、访客留言。
- 种子数据：管理员与测试账号、系统管理菜单及权限码、门户菜单与运营/内容编辑/客服/只读四个角色模板、系统与门户字典、初始密码等参数。

脚本含 `DROP TABLE IF EXISTS`，会删除并重建同名表，**只能在本地空库执行**。需求范围外的若依遗留模块（岗位、公告、参数/字典/部门维护、在线用户、服务/缓存监控、系统工具等）不在脚本中。角色模板由管理员按岗位绑定，客服默认具有本部门的留言查询及处理权限。

已有库先备份并暂停应用写入，再按文件名版本顺序执行尚未应用的 [增量脚本](sql/migrations/)。

1. [V20261201_01](sql/migrations/V20261201_01__remove_unused_admin_permissions.sql) 清理已退役的部门列表和日志导出权限。
2. [V20261203_01](sql/migrations/V20261203_01__upgrade_legacy_schema_for_portal.sql) 补齐旧库的门户表、用户会话和角色约束，以及门户菜单、角色模板和字典。执行前检查账号名、有效角色名称和权限字符是否有重复，唯一索引遇到冲突会中止。

用当前初始化脚本创建的空库已包含这些调整。

### 2. 配置本地连接

创建 `backend/admin/src/main/resources/application-dev.yml`。把示例中的数据库用户名、密码和 JWT 密钥替换为本机配置，Redis 启用认证时填写其密码。上传目录默认是工作目录下的 `uploads/`，也可用 `INSTRUMENT_UPLOAD_DIR` 指定。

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
    department-id: 103
    privacy-version: "2026-11-v1"
```

门户图片目录须与 `instrument.profile` 分开。未显式指定时使用它的同级 `portal-objects` 目录。通过授权接口预览原图，通过官网接口读取已公开图片。产品下架或分类停用后，失去全部有效公开关联的图片会随即撤回。

启用访客留言前，把 `department-id` 设为接收留言的启用部门，并为上述两个环境变量各生成一个独立的 32 字节随机密钥，以 Base64 表示。留空时留言服务返回 503。备案的隐私说明版本须与 `privacy-version` 一致。可用 `portal.messages.blocked-words` 配置逗号分隔的敏感词，用 `portal.messages.captcha-per-minute` 配置每个来源每分钟获取验证码的次数。

`application-dev.yml` 由 Git 忽略，并从 Maven 资源复制中排除。它通过外部配置路径加载。默认配置位于 `admin/src/main/resources/` 下的 [application.yml](admin/src/main/resources/application.yml) 和 [application-druid.yml](admin/src/main/resources/application-druid.yml)。

后端启动前须在本地配置中填写 `token.secret`，或设置环境变量 `INSTRUMENT_TOKEN_SECRET`。使用独立生成的随机密钥。切换签名密钥后，已登录的用户须重新登录。

默认的 [Logback 配置](admin/src/main/resources/logback.xml) 将文件日志写入工作目录下的 `logs/`。也可用 `INSTRUMENT_LOG_DIR` 指定其他可写目录。

### 3. 构建、启动与验证

在仓库根目录执行以下命令。

```powershell
mvn -f backend/pom.xml clean verify
./backend/start-local.ps1
```

在 IDEA 中，运行 `InstrumentApplication`，将工作目录设为仓库根目录，并把上面的两个 `--spring` 参数填入 **Program arguments**。数据库凭据在 `application-dev.yml` 中维护。

默认监听 `http://localhost:8080`。管理端接口统一位于 `/api/admin` 前缀下。启动后可在另一个终端请求验证码接口，检查服务和验证码配置。

```powershell
curl.exe http://localhost:8080/api/admin/captchaImage
```

用 `username` 和 `password` 请求 `POST /api/admin/login`。验证码启用时，一并提交验证码答案 `code` 和验证码接口返回的 `uuid`。登录成功后，取响应 `data.token` 中的令牌，用 `Authorization: Bearer <token>` 请求 `GET /api/admin/getInfo` 和 `GET /api/admin/getRouters`，检查用户信息和菜单。

管理员重置密码后，原会话失效，使用初始凭据登录的用户须通过 `PUT /api/admin/system/user/profile/updatePwd` 改密，再用新密码登录。运维可按权限通过 `GET /monitor/operlog/list` 和 `GET /monitor/logininfor/list` 分页查询审计记录。管理端表单通过用户部门树和角色授权部门树选择部门。

业务接口及权限见 [OpenAPI 文件](../docs/instrument-portal.openapi.json)。验收步骤见 [测试用例](../docs/test-cases.md)。

## 许可

本项目基于 RuoYi-Vue（MIT License）二次开发，原始许可与版权声明见 [LICENSE](LICENSE)。
