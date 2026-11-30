# Instrument Portal 后端

仪表设备公司门户后台，基于 Spring Boot 3 / Java 17，提供管理端 API 与官网公开 API。

## 模块

| 模块 | 职责 |
| --- | --- |
| admin | 启动入口、控制器与运行配置 |
| framework | Spring Security、JWT 会话、切面与运行时配置 |
| system | 用户、角色、菜单、部门、字典、日志等系统管理 |
| common | 通用工具、注解、响应与分页对象 |

## 构建与运行

- 环境：JDK 17+（建议 21）、Maven 3.9+、MySQL 8、Redis
- 初始化数据库：执行 `sql/ry_20261117.sql`
- 构建：`mvn clean package -DskipTests`
- 运行：`java -jar admin/target/admin.jar`

设计详见 [后端实现方案](../docs/backend-implementation-plan.md)。

## 许可

本项目基于 RuoYi-Vue（MIT License）二次开发，原始许可与版权声明见 [LICENSE](LICENSE)。
