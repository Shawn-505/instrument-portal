# Instrument Portal

Instrument Portal 面向仪表设备公司，规划建设产品官网和内部管理端。典型业务流程是运营在后台发布产品，访客在官网查询产品并提交咨询，客服在后台处理留言。

## 当前进度

- `/api/admin` 提供管理会话、系统管理、分类、产品发布、图片和访客留言处理接口，是管理端唯一的接口面。「系统管理 → 部门管理」由内置超级管理员维护部门树。需求范围外的若依遗留接口（岗位、公告、参数/字典维护、注册、在线用户、服务/缓存监控、通用上传下载、演示入口等）已移除。
- `/monitor/operlog/list` 和 `/monitor/logininfor/list` 提供操作日志与登录日志的授权分页查询，供运维审计。
- `/api/public` 提供匿名分类树、首页产品分组、产品查询、已公开图片及在线留言。当前图片使用本地存储。
- `frontend/` 提供 Vue 3 官网和管理端。官网位于 `/`，管理端位于 `/admin`。两端通过同源代理使用现有后端接口。公司资料、联系方式、资质和地图预留在原型对应位置。

## 仓库结构

| 路径 | 内容 |
| --- | --- |
| [backend/](backend/) | Java 17、Spring Boot 3 后端，包含 `admin`、`framework`、`system`、`common` 和 `portal` |
| [frontend/](frontend/) | Vue 3、Vue Router 和 Vite 前端，包含门户、管理后台和接口请求 |
| [compose.yaml](compose.yaml) | 单机部署配置，管理后端、MySQL、Redis 和 Caddy |
| [prototype/](prototype/) | 官网及后台交互原型和页面参考资源 |
| [backend/sql/instrument_portal_init.sql](backend/sql/instrument_portal_init.sql) | MySQL 建库初始化脚本（系统表 + 门户表 + 种子数据，空库一次执行） |
| [docs/](docs/) | 官网及后台需求、后端实现方案和 OpenAPI 契约 |

需要随前端发布的 Logo、图标等静态资源放在 `frontend/public/`。本地后端从仓库根目录启动时，日志和运行时文件默认写入 `logs/`、`uploads/` 和 `portal-assets/`，这些目录由 Git 忽略。

## 开发入口

准备 JDK 17 或更高版本、Maven 3.9+、MySQL 8 和 Redis。本地连接配置放在 Git 忽略的 `config/application-dev.yml`。数据库初始化、构建和启动步骤见 [后端开发指南](backend/README.md)。

生产部署使用 [compose.yaml](compose.yaml)、[环境变量模板](.env.example)、Maven 生成的 `admin.jar` 和前端 `dist/`。默认单机 Compose 部署的后端使用 `.env` 中的 `MYSQL_ROOT_PASSWORD` 连接内部网络上的 MySQL。服务器准备、配置密钥、首次启动和公网发布见 [云部署手册](docs/backend-deployment.md)。

### 前端运行

准备 Node.js 20.19+ 或 22.12+。从仓库根目录执行以下命令。

```powershell
npm --prefix frontend ci
npm --prefix frontend run dev
```

默认启动地址为 `http://127.0.0.1:5173`。Vite 将 `/api/`、`/monitor/` 和 `/profile/` 转发至 `http://127.0.0.1:8080`。后端使用其他端口时，可在启动 Vite 前设置 `$env:BACKEND_ORIGIN = 'http://127.0.0.1:8081'`，也可以在 Git 忽略的 `frontend/.env.local` 中配置 `BACKEND_ORIGIN`。

`npm --prefix frontend run build` 生成 `frontend/dist/`。生产环境由同源网关将 API、审计日志和头像路径转发给后端，其他前端页面路径在静态资源不存在时回退到 `index.html`。

### 前后端联调

1. 使用已初始化的本地库和 Redis 启动后端，确认后台图形验证码可用。
2. 使用有产品发布权限的测试账号新增启用的末级分类和产品，上传主图后上架。到官网检查分类、搜索结果和产品详情。下架后重新打开详情地址，确认页面提示已下架。
3. 按后端开发指南配置访客留言密钥。从产品详情点击「立即咨询」，填写测试留言并勾选同意隐私说明。使用有留言权限的后台账号检查来源、脱敏手机号和处理状态。

## 项目资料

- [仪表设备公司主页需求说明书](docs/仪表设备公司主页需求说明书.docx)
- [后台管理端需求说明书](docs/后台管理端需求说明书.docx)
- [后台管理数据库字段与扩展说明](docs/admin-database-field-spec.md)
- [后端实现方案](docs/backend-implementation-plan.md)
- [后端代码审查与改动记录](docs/backend-code-review.md)
- [OpenAPI 联调契约](docs/instrument-portal.openapi.json)
- [测试驱动开发方案](docs/tdd-test-plan.md)
- [测试用例](docs/test-cases.md)
- [仓库协作指南](AGENTS.md)

## 许可

后台基础代码源自 RuoYi-Vue，原始 MIT 许可及版权声明见 [LICENSE](backend/LICENSE)。
