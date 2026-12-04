# 仓库协作指南

## 项目入口

- 从 [README.md](README.md) 了解项目进度，按 [后端开发指南](backend/README.md) 配置并运行服务。
- Maven 聚合入口在 `backend/pom.xml`，Java 基础包名为 `com.instrument`，应用入口为 `com.instrument.InstrumentApplication`。保留 Java 17 编译目标。
- [后端实现方案](docs/backend-implementation-plan.md) 和 [OpenAPI 契约](docs/instrument-portal.openapi.json) 描述目标行为。确认当前实现时，核对 Controller 映射、Service 和 SQL。

## 模块职责

系统管理的模块依赖方向为 `admin → framework → system → common`，门户业务为 `admin → portal → common`。

| 模块 | 修改入口 |
| --- | --- |
| `admin` | 启动配置、Controller 和接口参数转换。系统接口位于 `com.instrument.web.controller.system` |
| `framework` | Spring Security、JWT 与 Redis 会话、权限校验、数据范围切面、异常处理和基础设施配置 |
| `system` | 用户、角色、菜单、部门、字典等系统业务，包含 Service、Mapper 接口及 `src/main/resources/mapper/system/` 下的对应 XML |
| `portal` | 产品目录、资源与访客业务的领域对象、Service 和 Mapper |
| `common` | 跨模块复用的注解、异常、工具类、实体和响应对象 |

## 修改约定

- 沿用现有模块名和 `com.instrument` 命名空间。业务校验和事务放在 Service，SQL 与 Mapper 放在业务所属模块。
- 修改现有系统接口时，保留调用方依赖的路径、鉴权和响应字段。普通接口复用 `AjaxResult`，现有分页接口复用 `BaseController.startPage()` 和 `getDataTable()`，返回 `rows` 和 `total`。新增门户接口按对应 OpenAPI 契约实现。
- 修改权限相关功能时，核对 Controller 的 `@PreAuthorize`、菜单权限码、Service 的数据范围及 Mapper 查询。涉及列表、详情、导出或批量操作的改动，检查各入口是否执行同一授权规则。
- 表结构或种子数据变更维护项目根目录的 `instrument_portal_init.sql`（空库初始化脚本，含 `DROP TABLE IF EXISTS`）。已有库的变更使用独立的版本化增量 SQL，并记录执行顺序。
- 环境专用配置通过环境变量注入，或放在 Git 忽略的 `backend/admin/src/main/resources/application-dev.yml`。提交中避免包含真实连接凭据、JWT 密钥、日志和上传文件。保留 `backend/LICENSE` 中的原始许可和版权声明。
- 接口契约发生变化时，同步对应 OpenAPI 和联调文档。调整启动步骤、配置项或仓库结构时，同步 README。

## 验证

- 从仓库根目录运行 `mvn -f backend/pom.xml clean verify`。单模块修改可先用 `mvn -f backend/pom.xml -pl system -am verify` 验证，按改动替换模块名。
- 涉及登录、权限、持久化或缓存时，用本地 MySQL 和 Redis 验证受影响的接口。登录链路可依次检查 `GET /captchaImage`、`POST /login`、`GET /getInfo` 和 `GET /getRouters`。
