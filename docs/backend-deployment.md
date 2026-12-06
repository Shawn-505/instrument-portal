# Instrument Portal 后端云部署手册

当前项目可以用 **Linux 云服务器 + Docker Compose** 上线。后端运行 `backend/admin/target/admin.jar`，业务数据存入 MySQL，后台会话、验证码和部分缓存使用 Redis。门户图片保存在服务器本地的 `portal-assets` 目录。容器通过持久挂载读写该目录。公网入口可用 Caddy 或 Nginx，统一提供 HTTPS，并让官网和管理端同源调用后端。

## 1. 选哪种部署方式

| 方式 | 适用阶段 | 运维特点 |
| --- | --- | --- |
| 一台云服务器 + Compose，应用、MySQL、Redis、网关同机 | 演示、试运行、访问量较低的首次上线 | 部署步骤少。整台机器故障会同时影响应用和数据服务，需要异机备份和恢复演练。 |
| 云服务器 + 应用容器 + 云 MySQL、云 Redis | 正式运营，尤其是需要托管备份、监控或故障切换时 | 应用镜像保持一致，数据库和缓存走 VPC 私网。图片保存在应用服务器的持久磁盘。 |
| 容器服务 + 镜像仓库 + 托管数据服务 | 已有容器平台或需要多实例、滚动发布时 | 负载均衡连多个应用实例。上线前要处理图片共享、密钥一致性和数据库变更兼容性。 |
| Linux 上直接运行 JAR + systemd + 网关 | 团队已有主机部署标准时 | 应用由 systemd 启停。Java 运行时、目录权限和依赖服务由运维单独维护。 |

本手册按 **Ubuntu 云主机、Compose V2、Caddy、MySQL 8.4 LTS、Redis 7.4、Java 17** 编写示例。先跑通单机，正式运营可把 MySQL 和 Redis 平移到云托管。固定验证过的镜像版本或 digest，定期验证并发布补丁。Compose 可以用于单机生产，单机方案的可用性取决于主机和恢复时间。 [Docker Compose 生产部署](https://docs.docker.com/compose/how-tos/production/) · [MySQL LTS 发布系列](https://dev.mysql.com/doc/refman/8.4/en/mysql-releases.html)

```mermaid
flowchart LR
    browser[浏览器] -->|HTTPS 443| gateway[Caddy]
    gateway -->|网页静态文件| frontend[可选 Vue dist]
    gateway -->|API 8080| backend[Spring Boot admin.jar]
    backend --> database[(MySQL)]
    backend --> cache[(Redis)]
    backend --> files[持久化图片目录]
```

## 2. 准备云服务器和发布产物

1. 在云控制台创建 Ubuntu 24.04 LTS 服务器，前台门户、管理端和数据库同机时，可先按 **2 vCPU、8 GiB 内存、60 GiB SSD** 估算试运行资源。正式规格按并发、图片容量、数据增长和备份空间评估。应用服务器和托管服务尽量放在同地域同 VPC。
2. 使用 SSH 密钥登录。云安全组仅从运维 IP 或堡垒机放行 TCP `22`。公网发布阶段开放 TCP `80`、`443`。`8080`、`3306`、`6379` 保持公网关闭。域名 `A` 记录指向公网 IPv4，有可用的 IPv6 时再配置 `AAAA`。
3. 网站部署在中国内地节点时，按接入商和所在地要求完成 ICP 备案及适用的公安联网备案流程，安排对外开放时间。 [阿里云 ICP 备案流程](https://help.aliyun.com/zh/icp-filing/basic-icp-service/user-guide/icp-filing-application-overview)
4. 新 Ubuntu 主机可按下列步骤添加 Docker 的 APT 仓库并安装 Compose 插件。已有 Docker 的主机先检查安装来源及版本，按现有运维方式更新。下面云端命令在 Bash 中运行，Docker 命令以 `sudo` 执行。 [Ubuntu 安装 Docker Engine](https://docs.docker.com/engine/install/ubuntu/)

```bash
sudo apt-get update
sudo apt-get install -y ca-certificates curl openssl
sudo install -d -m 0755 /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc
ubuntu_suite=$(. /etc/os-release && printf '%s' "${UBUNTU_CODENAME:-$VERSION_CODENAME}")
sudo tee /etc/apt/sources.list.d/docker.sources > /dev/null <<EOF
Types: deb
URIs: https://download.docker.com/linux/ubuntu
Suites: $ubuntu_suite
Components: stable
Architectures: $(dpkg --print-architecture)
Signed-By: /etc/apt/keyrings/docker.asc
EOF
sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo systemctl enable --now docker
sudo docker version
sudo docker compose version
```

在开发机或 CI 上，从完整检出的仓库根目录构建并记录发布对应的 Git 提交。接口契约测试会读取仓库的 `docs/instrument-portal.openapi.json`。

```bash
mvn -f backend/pom.xml clean verify
```

发布产物是 `backend/admin/target/admin.jar`。`application-dev.yml` 在打包时排除。可用 `jar tf backend/admin/target/admin.jar` 检查其中包含 `BOOT-INF/`。单独记录产物 SHA-256，上传后核对。长期发布可由 CI 构建镜像并推送到私有镜像仓库，云服务器按版本或 digest 拉取。

如果 Windows 上已有进程正在使用 `admin.jar`，可从独立构建目录验证和打包，以免 `clean` 因文件占用而失败。

在云主机创建部署目录。主机可以检出发布版本，也可以按下面的步骤上传配置和构建产物。`data/` 下的应用目录须允许容器用户 UID `10001` 写入。

```bash
sudo install -d -m 0755 -o "$(id -un)" -g "$(id -gn)" /opt/instrument-portal
cd /opt/instrument-portal
install -d -m 0755 backend/admin/target backend/sql config frontend gateway
sudo install -d -m 0755 data
sudo install -d -m 0750 -o 10001 -g 10001 data/uploads data/portal-assets data/logs
```

在构建机从仓库根目录执行以下命令。将 `deploy@SERVER_IP` 替换为实际 SSH 用户和地址。若主机已经检出发布版本，只需传缺少的构建产物。

```bash
scp compose.yaml .env.example deploy@SERVER_IP:/opt/instrument-portal/
scp backend/Dockerfile deploy@SERVER_IP:/opt/instrument-portal/backend/
scp backend/sql/instrument_portal_init.sql deploy@SERVER_IP:/opt/instrument-portal/backend/sql/
scp backend/admin/target/admin.jar deploy@SERVER_IP:/opt/instrument-portal/backend/admin/target/
scp config/application-prod.yml deploy@SERVER_IP:/opt/instrument-portal/config/
scp gateway/Caddyfile deploy@SERVER_IP:/opt/instrument-portal/gateway/
```

`instrument_portal_init.sql` 由 MySQL 镜像在全新数据卷首次初始化时导入。脚本含 `DROP TABLE IF EXISTS`，已有库通过恢复备份或执行对应的版本化迁移升级。部署凭据、日志和真实上传文件保存在发布主机或密钥服务中。

已有部署切换图片目录时，先暂停上传，将旧目录的图片按原文件名复制到 `data/portal-assets`，确认应用可读写，再切换容器挂载和 `portal.assets.storage-path`。

## 3. 配置镜像、密钥和 Compose

以下配置相对于部署目录 `/opt/instrument-portal`。

### 3.1 后端镜像

Compose 使用 [Dockerfile](../backend/Dockerfile) 和 `backend/admin/target/admin.jar` 构建后端镜像。镜像使用 Java 17，以 UID `10001` 运行，内置健康检查所需的 `curl` 和生成验证码所需的字体。 [Eclipse Temurin 官方镜像](https://hub.docker.com/_/eclipse-temurin)

在装有 Docker 的构建机上，从仓库根目录执行以下命令可直接构建镜像。

```bash
docker build -f backend/Dockerfile -t instrument-portal-backend:local backend/admin/target
```

### 3.2 密钥和生产配置

在新环境按 [.env.example](../.env.example) 填写 `.env`，或用以下命令生成凭据。该命令只在文件不存在时写入。发布标签和域名按实际值修改。

```bash
(
  set -e
  set -o noclobber
  umask 077
  cat > .env <<EOF
APP_IMAGE=instrument-portal-backend:v20261202-01
SITE_DOMAIN=portal.example.com
MYSQL_ROOT_PASSWORD=$(openssl rand -hex 32)
MYSQL_APP_PASSWORD=$(openssl rand -hex 32)
REDIS_PASSWORD=$(openssl rand -hex 32)
JWT_SECRET=$(openssl rand -hex 48)
INSTRUMENT_INITIAL_PASSWORD=$(openssl rand -base64 12)Aa1!
MESSAGE_ENCRYPTION_KEY=$(openssl rand -base64 32)
MESSAGE_LOOKUP_KEY=$(openssl rand -base64 32)
EOF
)
chmod 600 .env
```

两个留言密钥各自是 32 字节随机值的 Base64 编码。JWT 密钥更换会导致旧令牌失效。留言加密密钥及查找密钥随数据长期保存，恢复留言库时使用原值。留言密钥缺失时提交可能返回 `503`。部署主机上的 Docker 管理员可读取容器环境变量，应限制 Docker 权限和配置输出。发布后更新 `.env` 要按对应服务的改密流程协调，尤其是 MySQL 官方镜像的初始化变量只在首次建库时生效。 [MySQL 官方镜像初始化变量](https://github.com/docker-library/docs/tree/master/mysql)

Compose 将 [application-prod.yml](../config/application-prod.yml) 以只读方式挂载，并通过环境变量传入连接参数。`instrument.profile` 对应 `/profile/` 资源，门户图片通过检查权限和公开状态的 API 读取。文件日志写入宿主机 `data/logs/`。JDBC 示例用于同机隔离网络，连接云数据库见第 8 节。 [Spring Boot 外部配置](https://docs.spring.io/spring-boot/reference/features/external-config.html)

### 3.3 Compose 服务

根目录的 [compose.yaml](../compose.yaml) 已定义 MySQL、Redis、后端和 Caddy。项目名固定为 `instrument-portal`，后续发布沿用数据卷和挂载目录。Caddy 使用 `public` profile，便于公网发布前验收。后端 `127.0.0.1:8080` 用于服务器本机和 SSH 隧道，MySQL 和 Redis 只在内部容器网络监听。

MySQL 空卷首次启动时创建应用库 `instrument_portal` 和独立应用账号 `instrument_app`（仅授予该库权限），再导入初始化 SQL。后端和 MySQL 健康检查均使用 `instrument_app` 和 `.env` 中的 `MYSQL_APP_PASSWORD`；`root`（`MYSQL_ROOT_PASSWORD`）保留给备份、增量 SQL 等运维操作，通过容器内 `docker compose exec` 访问。MySQL 端口仅供该容器网络使用。Redis 启用认证、AOF 和持久卷。按压测调整 JVM、MySQL 和 Redis 内存，为操作系统、备份和故障期间的峰值留出余量。 [MySQL 镜像初始化行为](https://github.com/docker-library/docs/tree/master/mysql) · [Redis Docker 部署](https://redis.io/docs/latest/operate/oss_and_stack/install/install-stack/docker/)

## 4. 首次启动与账号初始化

在 `/opt/instrument-portal` 执行下面的命令。先检查 Compose 能解析配置，再启动数据服务。

```bash
sudo docker compose --profile public config --quiet
sudo docker compose up -d --wait mysql redis
sudo docker compose ps
sudo docker compose logs --tail=80 mysql redis
```

如果 MySQL 首次初始化失败，先看日志并检查当前卷是否留下部分表。只有确认环境可丢弃并备份需要的数据后，才能重建新卷重新初始化。有业务数据时走恢复流程。

新库里 `admin` 和 `test` 的预置口令均为 `admin123`。先保持网关关闭。启动后端前，以 MySQL 管理账号检查表和种子用户，停用未使用的 `test`。管理员重置密码和批量导入新用户使用 `.env` 中的 `INSTRUMENT_INITIAL_PASSWORD`，未配置或留空时使用 `123456`。用户下次登录须先改密。

```bash
sudo docker compose exec -e MYSQL_HISTFILE=/dev/null mysql \
  mysql -uroot -p --default-character-set=utf8mb4 instrument_portal
```

```sql
SHOW TABLES;
SELECT username, status FROM sys_user WHERE username IN ('admin', 'test');
UPDATE sys_user SET status = 1 WHERE id = 2 AND username = 'test';
```

启动后端后，首次使用预置管理员登录即修改密码。用户自行设置的新密码须为 8–20 位、无空白，大小写字母、数字及特殊符号中至少三类。 [初始化脚本](../backend/sql/instrument_portal_init.sql) · [应用密码规则](../backend/common/src/main/java/com/instrument/common/utils/PasswordPolicy.java)

```bash
sudo docker compose build --pull backend
sudo docker compose up -d --no-build --wait backend
sudo docker compose ps
sudo docker compose logs --tail=100 backend
curl -fsS http://127.0.0.1:8080/api/public/categories
curl -fsS http://127.0.0.1:8080/api/admin/captchaImage
```

分类接口应返回 JSON 且 `code=200`，空目录可以返回空列表。验证码会走 Redis，接口应返回 `code=200` 并给出 `data.captchaEnabled`。启用验证码时还有 `data.uuid` 和 Base64 图片 `data.img`。业务探测只覆盖部分依赖，仍需完成实际登录、图片和留言验收。

### 4.1 局域验收与管理员改密

在运维机打开 SSH 隧道，保持终端连接。在本机 API 客户端用 `http://127.0.0.1:18080` 访问后端。验证码可在本地解码 `data.img` 查看；数学验证码填写图中算式的答案。若本机已有前端开发环境，也可以把 Vite 上游设为 `http://127.0.0.1:18080`，从后台页面登录和改密。

```bash
ssh -N -L 127.0.0.1:18080:127.0.0.1:8080 deploy@SERVER_IP
```

| 顺序 | 请求 | 检查项 |
| --- | --- | --- |
| 1 | `GET /api/admin/captchaImage` | 验证码状态及当前会话的 `uuid`。 |
| 2 | `POST /api/admin/login` | JSON 提交 `username`、`password`。验证码启用时加 `code` 和 `uuid`。从 `data.token` 取令牌。 |
| 3 | `PUT /api/admin/system/user/profile/updatePwd` | 带 `Authorization: Bearer <token>`，JSON 提交 `oldPassword`、`newPassword`，将种子管理员密码更新为独立强密码。 |
| 4 | 重新登录，`GET /api/admin/getInfo`、`GET /api/admin/getRouters` | 获取新令牌后核对用户、权限和菜单。 |

有实际业务账号时，给日常运营人员分配对应角色，验证未授权 API 返回 `401` 或 `403`。完成改密和角色检查后再打开公网入口。 [OpenAPI 契约](instrument-portal.openapi.json)

## 5. 域名、HTTPS 与前端接入

在 `.env` 填写真实 `SITE_DOMAIN`。公网 DNS 和安全组就绪后，Caddy 可自动签发证书，并将 HTTP 重定向到 HTTPS。Caddy `/data` 卷保存证书和证书状态。以下网关把 API 路径原样转发。验证码和留言按请求来源限速，单层公网网关使用 Caddy 默认转发头和后端 Tomcat 的 `native` 解析。增加 CDN 或负载均衡时，应在受控代理链上配置可信代理，并从不同客户端确认后端识别到真实来源。 [Caddy 自动 HTTPS](https://caddyserver.com/docs/automatic-https) · [Caddy 反向代理请求头](https://caddyserver.com/docs/caddyfile/directives/reverse_proxy#defaults)

仓库的 [Caddyfile](../gateway/Caddyfile) 将 `/api`、`/monitor`、`/profile` 转发给后端，其他路径由前端静态目录提供。缺少对应静态文件时回退到 `index.html`，支持直接访问或刷新 `/admin`。 [Caddy 路由规则](https://caddyserver.com/docs/caddyfile/directives/handle)

在构建机生成前端产物，并上传到服务器，确认 `/opt/instrument-portal/frontend/dist/index.html` 存在。

```bash
npm --prefix frontend ci
npm --prefix frontend run build
scp -r frontend/dist deploy@SERVER_IP:/opt/instrument-portal/frontend/
```

```bash
sudo docker compose --profile public run --rm --no-deps gateway \
  caddy validate --config /etc/caddy/Caddyfile --adapter caddyfile
sudo docker compose --profile public up -d --no-build --wait gateway
sudo docker compose --profile public logs --tail=80 gateway
curl -fsS https://portal.example.com/api/public/categories
```

把 `portal.example.com` 换成实际域名，首次签发期间可观察网关日志并在证书就绪后重新探测。网关配置更新后先验证，再执行 `sudo docker compose --profile public exec gateway caddy reload --config /etc/caddy/Caddyfile --adapter caddyfile`。若使用已有 Nginx、ALB 或云网关，按以上路径设置反代、TLS 和 SPA 回退。Nginx 等网关应给 multipart 请求保留足够的请求体上限，当前 Spring 单文件上限 10 MB、请求上限 20 MB，产品图片接口另有限制 5 MiB。

## 6. 上线验收

- 从公网验证 HTTPS 和证书，确认 HTTP 跳转。访问 `/api/public/categories` 得到 JSON。前端一起上线时，直接打开并刷新 `/admin`、分类和产品详情页。
- 执行验证码、登录、用户信息及菜单链路，检查 `/monitor/operlog/list`、`/monitor/logininfor/list` 的授权用户访问情况。确认匿名访问管理接口会被拒绝。
- 新建测试分类和产品、上传主图、发布后从官网打开图片；下架后验证已失去公开关联的图片随即撤回。CDN 或边缘缓存应遵循接口缓存策略，避免继续提供已撤回图片。
- 分别从两个客户端检查验证码限流及登录审计中的来源地址。验证勾选隐私说明后可提交留言。用不同部门且有留言权限的后台账号检查同一条留言的手机号脱敏和处理状态。
- 重启后端再次检查图片和业务数据。若部署时没有开启 Redis 持久化或迁移到新 Redis，已有会话和验证码可能失效，应验证重新登录。
- 查看 `sudo docker compose --profile public ps`、`sudo docker compose --profile public logs --tail=100` 和宿主机磁盘使用量，并从外部确认公网仅启用了计划中的端口。

## 7. 更新、回滚与备份

### 发布新版本

从仅 root 连库的配置切换回双账号时，保留已有 MySQL 数据卷，沿用数据库实际的 `MYSQL_ROOT_PASSWORD`。Compose 的初始化变量只在空卷启动时生效，已有卷不会自动创建 `instrument_app`。先在 `.env` 生成 `MYSQL_APP_PASSWORD`，再通过第 4 节的 root 交互命令（带 `MYSQL_HISTFILE=/dev/null`）建账号并授权：

```sql
CREATE USER 'instrument_app'@'%' IDENTIFIED BY 'MYSQL_APP_PASSWORD 的实际值';
GRANT ALL PRIVILEGES ON instrument_portal.* TO 'instrument_app'@'%';
```

确认后端以新账号连接成功后再完成发布。全新环境由镜像在空卷首次启动时自动创建应用库和账号，无需手动步骤。

升级已有数据库时，暂停应用写入，按顺序执行尚未应用的 [V20261206_01](../backend/sql/migrations/V20261206_01__share_visitor_message_inbox.sql) 和 [V20261206_02](../backend/sql/migrations/V20261206_02__drop_unused_visitor_message_fields.sql)，再同步发布新版前后端。第二个脚本删除三列的历史值并保留留言记录。回滚到依赖这些列的旧版前，从升级前备份恢复兼容的结构和数据，并评估升级后新增或修改的留言。

1. 记录正在运行的应用镜像版本和部署配置，保留旧镜像或仓库中的对应 digest。先在测试环境构建、升级并验收。生产库和图片先做可恢复的备份。
2. 按需通过 `.env` 为新版后端设置 `INSTRUMENT_INITIAL_PASSWORD`。已有库暂停应用写入并验证备份可恢复，再按 [后端开发指南中的顺序](../backend/README.md#1-准备依赖和数据库) 执行尚未应用的增量脚本。执行 `V20261205_03` 后，从应用使用的 Redis 库删除旧缓存键 `sys_config:sys.user.initPassword`。
3. 替换 `backend/admin/target/admin.jar` 并将 `.env` 中的 `APP_IMAGE` 改成新标签，再构建镜像并重新创建应用容器。若镜像由 CI 产出，将 `APP_IMAGE` 设为实际镜像仓库路径，使用 `sudo docker compose pull backend` 获取。沿用数据卷和挂载目录。

```bash
sudo docker compose build --pull backend
sudo docker compose up -d --no-deps --no-build --wait backend
sudo docker compose logs --tail=100 backend
curl -fsS http://127.0.0.1:8080/api/public/categories
```

已有库的增量 SQL 可通过标准输入导入。按发布要求选定执行窗口和文件，用实际路径替换示例路径。示例使用容器现有的数据库管理员凭据，成功后记录执行时间、版本和结果。

```bash
sudo docker compose exec -T mysql sh -ec \
  'exec mysql -uroot --password="$MYSQL_ROOT_PASSWORD" --default-character-set=utf8mb4 "$MYSQL_DATABASE"' \
  < /path/to/V20261201_01__remove_unused_admin_permissions.sql
```

单实例切换会短暂中断。旧版应用仍兼容当前数据库结构和数据时，回滚可将 `APP_IMAGE` 改回旧标签，然后执行同一条 `up -d --no-deps --no-build --wait backend`。配套前端如有变更，也切回同一发布版本。若迁移已产生旧版无法读取的数据，按迁移方案回退或恢复升级前备份，并评估恢复点之后的写入。

### 备份与恢复

要一起保留 MySQL 数据、`data/uploads`、`data/portal-assets`、镜像版本和部署配置。密钥单独存入受保护的保险库并记录它们适用的数据版本。Redis 若需要保留会话和限流状态，使用 Redis 支持的快照或托管备份策略。Caddy 的证书卷也可纳入主机迁移。 [Redis 持久化](https://redis.io/docs/latest/operate/oss_and_stack/management/persistence/)

以下为同机 MySQL 和图片备份示例。在维护窗口用 `sudo docker compose stop backend` 暂停应用，确认没有其他写入者，再备份数据库和图片。备份完成后用 `sudo docker compose up -d --no-build --wait backend` 恢复应用。这些操作会短暂中断访问，可在业务低峰进行。

```bash
(
  set -euo pipefail
  umask 077
  backup="$PWD/backups/$(date +%Y%m%d-%H%M%S)"
  mkdir -p "$backup"
  sudo docker compose exec -T mysql sh -ec \
    'exec mysqldump -uroot --password="$MYSQL_ROOT_PASSWORD" --single-transaction --no-tablespaces --set-gtid-purged=OFF --default-character-set=utf8mb4 "$MYSQL_DATABASE"' \
    | gzip > "$backup/mysql.sql.gz"
  sudo tar -C "$PWD" -czf - data/uploads data/portal-assets > "$backup/files.tar.gz"
  gzip -t "$backup/mysql.sql.gz"
  tar -tzf "$backup/files.tar.gz" > /dev/null
  printf '%s\n' "$backup"
)
```

将验证过的备份复制到加密的异机存储，保留多个恢复点。恢复演练使用隔离的新主机或新 Compose 项目与数据卷，先准备空应用库并导入备份，再恢复图片目录和 UID `10001` 的写权限，配回原留言密钥，启动相同版本并检查登录、图片和留言。示例 SQL dump 已包含表结构，恢复环境应先移除 MySQL 的初始化 SQL 挂载，再启动空库并恢复数据。托管 MySQL 可用供应商提供的快照或时间点恢复到新实例后验证。 [MySQL mysqldump](https://dev.mysql.com/doc/refman/8.4/en/mysqldump.html) · [Amazon RDS 备份与恢复](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/USER_WorkingWithAutomatedBackups.html)

## 8. 正式云环境与其他部署方式

### 托管 MySQL 和 Redis

1. 在云控制台创建兼容的 MySQL 与 Redis，选应用主机可达的私网子网和访问白名单。启用自动备份、监控、适用的 TLS 和数据库账号分权。在设备和访问规模扩大前，用当前版本先做一轮预发验证。
2. 新库用初始化账号建库并导入 `instrument_portal_init.sql`；迁移已有环境则从备份恢复，按发布要求执行增量。授予应用账号对应用库所需权限。Redis 先确认鉴权方式、TLS 端口和是否支持当前应用的单实例连接配置及逻辑库 `0`。供应商要求 ACL 用户名时，在外部 YAML 加 `spring.data.redis.username`。
3. 从部署配置中移除本地 `mysql`、`redis` 服务以及 `backend.depends_on` 对这两个服务的引用。后端保留能访问 VPC 的普通网络，例如 `edge`。将 `APP_JDBC_URL`、`APP_DB_USER`、`APP_DB_PASSWORD` 改为托管实例参数，`APP_REDIS_HOST`、`APP_REDIS_PORT`、`APP_REDIS_PASSWORD` 改为托管缓存参数。需要 TLS 时将 `APP_REDIS_TLS` 设为 `true`，并按云厂商要求将 CA 加入 JVM 信任库。
4. MySQL JDBC 可按供应商说明使用类似 `jdbc:mysql://mysql.internal.example:3306/instrument_portal?serverTimezone=Asia/Shanghai&sslMode=VERIFY_IDENTITY` 的连接串，提供可验证 CA 和匹配的主机名。进行私网连通性、TLS、登录、上传及留言验收，再切流。保留原数据卷直到迁移验收和回滚窗口结束。 [MySQL Connector/J TLS 配置](https://dev.mysql.com/doc/connector-j/en/connector-j-connp-props-security.html)

### 容器平台与多实例

常见生产链路是 CI 用 Maven 验证并构建镜像，推送私有仓库，容器平台拉取指定版本，负载均衡对外提供 HTTPS。可以选云厂商的应用容器平台、AWS ECS/Fargate，或团队已经运维的托管 Kubernetes。应用实例共用 MySQL、Redis、JWT 密钥和留言密钥。产品图片及 `/profile/` 所用文件要挂载到各实例可访问的共享文件系统。多实例前要验证上传、预览、下架撤回和滚动升级期间的新旧版本兼容性。 [Amazon ECS on Fargate](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/AWS_Fargate.html)

### JAR 与 systemd

已有 Linux Java 主机时，也可以让 systemd 直接托管同一个 JAR。创建专用用户 `instrument`，安装 Java 17 运行时，将 JAR 放到 `/opt/instrument-portal/admin.jar`，沿用外部生产 YAML 和托管或本机私网依赖。把 YAML 的两个存储路径指向主机可持久化目录，目录和 `/home/instrument/logs` 由服务用户可写。新建权限为 `0600` 的 `/etc/instrument-portal.env`，从上述配置填入 `INSTRUMENT_INITIAL_PASSWORD` 和各 `APP_*` 环境变量，JDBC 和 Redis 使用主机可达地址。

在 `/etc/systemd/system/instrument-portal.service` 创建单元。示例网关在同一宿主机上，反代到 `127.0.0.1:8080`。

```ini
[Unit]
Description=Instrument Portal backend
Wants=network-online.target
After=network-online.target

[Service]
User=instrument
Group=instrument
WorkingDirectory=/opt/instrument-portal
EnvironmentFile=/etc/instrument-portal.env
Environment=INSTRUMENT_LOG_DIR=/home/instrument/logs
ExecStart=/usr/bin/java -Duser.timezone=Asia/Shanghai -jar /opt/instrument-portal/admin.jar --server.address=127.0.0.1 --spring.profiles.active=druid,prod --spring.config.additional-location=file:/opt/instrument-portal/config/application-prod.yml
Restart=on-failure
RestartSec=5

[Install]
WantedBy=multi-user.target
```

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now instrument-portal
sudo journalctl -u instrument-portal -n 100
curl -fsS http://127.0.0.1:8080/api/public/categories
```

## 9. 常见问题

| 现象 | 检查方向 |
| --- | --- |
| 容器连接 MySQL 或 Redis 失败 | 同机 Compose 用服务名 `mysql`、`redis`，`localhost` 指向应用容器自身。检查健康状态、数据库认证、账号权限和 TLS 参数。 |
| 修改 `.env` 后认证失败 | MySQL 现存数据卷上的账号密码需通过数据库改密流程修改。校准应用配置后重建容器并验证连接。 |
| 验证码正常但登录失败 | 核对 `uuid` 和验证码答案、账号状态、账号密码与 Redis 会话。如果改过 JWT 密钥，先获取新令牌。 |
| 公网返回 `502` 或前端收到 HTML | `502` 先检查网关到后端的连通性。API 收到 HTML 时核对路由匹配、路径前缀和 SPA 回退顺序。 |
| 代理后不同访客共用限流额度 | 核对可信代理与 `X-Forwarded-For` 传递，用两条独立来源检查请求 IP。 |
| 图片写入失败或重启后图片丢失 | 检查两个目录的挂载、UID `10001` 写权限、磁盘容量和备份恢复范围。 |
| 留言提交返回 `503` | 核对两个留言密钥和相关依赖。 |
| 域名 HTTPS 证书签发失败 | 检查 DNS A/AAAA、`80`/`443` 的安全组、云端实例监听和 Caddy 日志。 |

运行期间持续监控公网业务探测、5xx、内存和磁盘余量。Compose 的健康状态可用于告警和发布等待，`restart: unless-stopped` 处理进程退出。容器标记为 `unhealthy` 时，由监控告警并诊断对应依赖。 [Docker Compose 服务健康检查](https://docs.docker.com/reference/compose-file/services/#healthcheck)
