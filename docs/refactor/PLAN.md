# 本地开发启动方案：补齐 application-local.yml

> 本文件当前只包含“补齐本地配置、正常启动前后端联调”这一项。
> 不修改业务代码，不执行 `scripts/setup-local.ps1`。
> 执行约定：按步骤完成后，把结果写入 `docs/refactor/PROGRESS.md`；发现新阻塞先停下，不要扩大范围。

## 目标

让 `hotel-server` 在本地 `local` profile 下直接启动，并与三个 Vue 前端联合联调，不再依赖 `scripts/setup-local.ps1` 生成配置。

## 现状

| 项 | 状态 |
|---|---|
| MySQL | 服务运行中，`hotel_ai_v2` 已建库并导入 29 张表、40 个外键 |
| 本地配置 | `hotel-server/config/application-local.yml` 不存在，`hotel-server/config/` 目录也不存在 |
| 配置加载方式 | `application.yaml` 默认 `spring.profiles.active=local`，其中的 `${JWT_SECRET}`、`${AES_KEY}`、`${AES_IV}`、`${DB_PASSWORD}` 必须由本地配置补齐 |
| Redis | WSL Ubuntu 中已安装 Redis 7.0.15；从 Windows 访问 `127.0.0.1:6379` 已实测可达 |
| 前端依赖 | `node_modules` 不存在，首次启动前需要安装 |
| 端口 | 8080、5173、5174、5175 空闲 |
| 工具 | JDK 17、Maven 3.9.4、Node 22、npm 10 已可用 |

## 涉及文件

| 文件 | 动作 | 说明 |
|---|---|---|
| `hotel-server/config/application-local.yml` | 新建 | 本机私有配置，存放 MySQL 密码、Redis 地址、JWT 和 AES 密钥；已被 `.gitignore` 的 `application-local.yml` 规则忽略，禁止提交 |
| `docs/refactor/PROGRESS.md` | 追加记录 | 记录每一步的实际执行结果 |
| `docs/refactor/PLAN.md` | 本文件 | 本步骤方案 |

不修改 `application.yaml`、Java 代码、前端代码或数据库结构。

## 前置依赖

1. MySQL 3306 可用，数据库 `hotel_ai_v2` 存在（当前已满足）。
2. Redis 6379 可用（当前已满足；若重启机器后失效，执行步骤 3）。
3. JDK 17、Maven、Node 22 可用（当前已满足）。

## 实施步骤

### 步骤 1：生成三份本地密钥（只生成一次）

在 PowerShell 中执行，记录生成的三个值：

```powershell
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
$jwt = New-Object byte[] 48
$key = New-Object byte[] 16
$iv  = New-Object byte[] 16
$rng.GetBytes($jwt); $rng.GetBytes($key); $rng.GetBytes($iv); $rng.Dispose()

Write-Output "JWT secret = $([Convert]::ToBase64String($jwt))"
Write-Output "AES key    = $([Convert]::ToBase64String($key))"
Write-Output "AES iv     = $([Convert]::ToBase64String($iv))"
```

说明：

- `jwt.secret` 被 `JwtUtil` 按 UTF-8 字节直接作为 HMAC 密钥，48 字节随机值可满足签名密钥长度要求。
- `aes-key`、`aes-iv` 会被 `AesUtil` 做 Base64 解码；key 需要 16 字节，iv 必须是 16 字节。
- 三个值只写入本地配置，不要写进 PLAN、PROGRESS 或提交到版本库。
- 如果后续接入了真实住客证件密文，必须保留同一套 AES key/iv，不要重新生成。

### 步骤 2：手工创建本地配置文件

新建 `hotel-server/config/application-local.yml`，内容如下（替换占位符）：

```yaml
server:
  address: 127.0.0.1
  port: 8080

spring:
  datasource:
    url: 'jdbc:mysql://localhost:3306/hotel_ai_v2?useUnicode=true&characterEncoding=utf-8&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai'
    username: root
    password: '替换为本机 MySQL root 密码'
  data:
    redis:
      host: localhost
      port: 6379
      database: 0

jwt:
  secret: '替换为步骤 1 生成的 JWT secret'

hotel:
  security:
    aes-key: '替换为步骤 1 生成的 AES key'
    aes-iv: '替换为步骤 1 生成的 AES iv'

app:
  demo:
    enabled: true
  auth:
    demo-code: "123456"
  jobs:
    enabled: true
```

说明：

- `spring.profiles.active` 在 `application.yaml` 中默认就是 `local`，本地文件不需要再写 profile。
- 本地文件里的 `spring.datasource.*` 会覆盖 `application.yaml` 的默认库名和 `${DB_PASSWORD}` 占位符，因此不需要再设置 `DB_PASSWORD`、`DB_URL` 环境变量。
- `app.demo.enabled: true` 与 `app.auth.demo-code` 是手机号验证码登录的开关，缺失时登录会返回 403。
- `app.jobs.enabled` 控制每分钟超时关单等定时任务。新库可保持 `true`；需要暂停时改为 `false` 并重启后端。
- 如果 MySQL 密码包含特殊字符，统一用单引号包围；密码中的单引号写成两个单引号。
- 确认文件路径是 `hotel-server/config/application-local.yml`，不是 `hotel-server/src/main/resources/`。

### 步骤 3：确认 Redis

当前 Redis 已可用，无需操作。若重启机器后 `6379` 不通，在 PowerShell 执行：

```powershell
wsl -d Ubuntu -u root -- service redis-server start
Test-NetConnection -ComputerName 127.0.0.1 -Port 6379 -InformationLevel Quiet
```

期望最后一条输出 `True`。Redis 无密码，逻辑库使用 0。

### 步骤 4：安装前端依赖（首次一次）

在仓库根目录执行：

```powershell
npm.cmd ci
```

如果镜像下载失败，使用 README 的替代命令：

```powershell
npm.cmd ci --replace-registry-host=always --registry=https://registry.npmjs.org/
```

### 步骤 5：启动后端

在仓库根目录执行：

```powershell
mvn -pl hotel-server spring-boot:run
```

或进入模块目录执行：

```powershell
cd hotel-server
mvn spring-boot:run
```

说明：

- Spring Boot Maven 插件以 `hotel-server` 目录为工作目录，因此会加载 `hotel-server/config/application-local.yml`。
- 如果使用 IDEA 启动 `IntelliHotelApplication`，把工作目录设置为 `D:\Javac\hotel-ai-v2\hotel-server`，Active profiles 保持 `local`（或留空使用默认值）。
- 启动成功的标志是日志出现 `Started IntelliHotelApplication` 且服务监听 8080。
- 快速验证：

```powershell
Invoke-RestMethod 'http://127.0.0.1:8080/user/roomType/list'
```

期望返回 JSON 且 `code` 为 `200`。接口文档地址为 `http://127.0.0.1:8080/doc.html`。

### 步骤 6：启动前端（与后端联合联调）

保持后端终端运行，在仓库根目录另开终端：

```powershell
npm.cmd run dev:all
```

或者按需单独启动：

```powershell
npm.cmd run dev:web      # 用户端  http://127.0.0.1:5173
npm.cmd run dev:admin    # 管理端  http://127.0.0.1:5174
npm.cmd run dev:cleaner  # 保洁端  http://127.0.0.1:5175
```

前端开发服务器会把 `/gateway` 代理到 `http://127.0.0.1:8080`。如果后端改过端口，启动前端前先设置：

```powershell
$env:HOTEL_API = 'http://127.0.0.1:8080'
npm.cmd run dev:all
```

### 步骤 7：首次登录与角色授权

新库没有预置用户。用任意合法手机号在用户端登录一次（验证码 `123456`）会自动创建账号；此后若要进入管理端或保洁端，需要分配角色。

用数据库管理员账号执行（把手机号替换为刚登录的手机号）：

```sql
INSERT INTO user_role (user_id, role_id)
SELECT u.id, r.id FROM user u
JOIN role r ON r.role_name = '超级管理员'
WHERE u.phone = '替换为已注册的手机号' AND u.is_deleted = 0
  AND NOT EXISTS (
    SELECT 1 FROM user_role ur WHERE ur.user_id = u.id AND ur.role_id = r.id
  );
```

然后退出并重新登录，权限会在登录响应中刷新。保洁人员角色可在管理端「账号管理」中分配。

## 验收标准

| 验收项 | 操作 | 期望结果 |
|---|---|---|
| 本地配置被加载 | 启动后端 | 日志出现 `Started IntelliHotelApplication`，无数据库、Redis、密钥占位符相关异常 |
| 数据库连接 | 调用 `/user/roomType/list` | 返回 `code: 200`，能查到种子房型 |
| Redis 连接 | 登录一次 | 登录成功并返回 `accessToken`、`refreshToken`；无条件 500 |
| 用户端联调 | 打开 5173，查房、登录、下单、支付、取消、退款、评价 | 全部走通，日期余量与订单状态正确 |
| 管理端联调 | 授权后登录 5174 | 能看到经营概览、前台订单、房态、保洁调度、评价等菜单 |
| 保洁端联调 | 分配「保洁人员」后登录 5175 | 能看到本人任务，可开始清扫、上报异常、完成清扫 |
| 前后端代理 | 浏览器 Network 查看请求 | 请求走 `/gateway`，Vite 代理到 8080，无 CORS 报错 |
| 配置安全 | 查看 `.gitignore` | `application-local.yml` 处于忽略规则内，不会被提交 |

## 回退方法

- 停止前后端进程，删除 `hotel-server/config/application-local.yml` 即回到本步骤之前的状态。
- 本步骤不修改数据库结构和业务代码，不需要数据回退。
- 如果已经保存了 AES 密文数据，回退前先备份本地配置中的 `aes-key`、`aes-iv`，丢失后旧密文无法解密。
- Redis 是共享本地服务，如确认不再需要，可执行 `wsl -d Ubuntu -u root -- service redis-server stop`。

## 常见问题排查

| 现象 | 原因与处理 |
|---|---|
| `Access denied for user 'root'@'localhost'` | 配置中的 MySQL 密码不正确，核对步骤 2 的 `password` |
| `Unknown database 'hotel_ai_v2'` | 库不存在，按 README 重新建库并导入 `docs/hotel_db.sql` |
| `Unable to connect to Redis` 或登录 500 | Redis 未启动，执行步骤 3 |
| `The signing key's size is ... bits ... not secure enough` | `jwt.secret` 过短，使用步骤 1 生成的 48 字节值 |
| `AES解密失败`、`IllegalArgumentException` | `aes-key`/`aes-iv` 不是 Base64 或长度不对；iv 必须 16 字节 |
| 配置没生效 | 确认工作目录是 `hotel-server`，或使用 `mvn -pl hotel-server spring-boot:run`；确认 active profile 为 `local` |
| 8080 或 5173–5175 被占用 | 修改本地配置中的 `server.port`，并按步骤 6 设置 `HOTEL_API` |
| PowerShell 无法执行 `npm` | 使用 `npm.cmd` |
| 登录返回 403「验证码演示登录未启用」 | 本题本地配置缺少或未正确填写 `app.demo.enabled: true` 与 `app.auth.demo-code` |

## 不在本方案范围

- 不执行 `scripts/setup-local.ps1`，也不要求把脚本改成非交互式。
- 不修改 `application.yaml`、Java 代码、Vue 代码或 SQL 初始化脚本。
- 不包含后续的小程序迁移、功能裁剪或重构阶段。
