# 栖程酒店 · Qicheng Hotel

一套单店酒店预订与运营系统。住客在微信小程序选日期、订房、查看积分，前台在 PC 办理入住和退房，保洁员用同一个小程序接收任务。前台派工后，保洁员可开始清扫、上报异常或确认完成。

**[v1.0.0 演示版](https://github.com/CJQ596/qicheng-hotel/tree/v1.0.0)** 已通过 [Ubuntu 虚拟机验收](docs/testing.md#v100-虚拟机验收)。按[隔离部署指南](deploy/README.md)运行同一版本。`main` 保存发布版本，日常开发使用 [`develop`](https://github.com/CJQ596/qicheng-hotel/tree/develop)。

[微信小程序方案](docs/miniapp-migration.md) · [支付宝沙箱](docs/alipay-sandbox.md) · [架构与数据模型](docs/architecture.md) · [业务流程](docs/business.md) · [数据库](docs/database.md) · [测试](docs/testing.md)

| 游客查房 | 我的订单 | 会员中心 | 保洁工作台 |
|:---:|:---:|:---:|:---:|
| <img alt="按入住日期查房和余量" src="docs/miniapp-m1/home.png" width="190"> | <img alt="跨年两晚订单的取消与退款" src="docs/miniapp-m2b/orders.png" width="190"> | <img alt="会员积分、券包和收藏入口" src="docs/miniapp-m3/me.png" width="190"> | <img alt="保洁员本人待开始的两项任务" src="docs/miniapp-m4/tasks.png" width="190"> |

## 从哪里开始

| 入口 | 使用方式 |
|---|---|
| [微信小程序](hotel-miniapp/src/) | 住客从「订房」「订单」「我的」进入。有 `clean:task:my` 权限的员工可从「我的 → 保洁工作台」切换身份 |
| [PC 管理端](http://127.0.0.1:5174/) | 前台分房、登记入住退房、派工与重派。管理员管理房量、会员、评价、账号、权限和日志 |
| [住客网页](http://127.0.0.1:5173/rooms) | 支持查房、预订、积分抵扣、评价，以及可选的电脑端支付宝沙箱付款与退款 |

按房型逐夜扣减库存，**办理入住时才分配房号**。周五入住、周日退房，占用周五和周六两晚。退房自动生成保洁任务，清扫完成后房间恢复空闲。

<details>
<summary>查看住客网页、PC 管理端 截图</summary>

![住客网页查房](docs/images/rooms.png)

![管理端经营概览与未来七天待入住订单](docs/images/admin.png)


</details>

## 开发与验收进度

微信小程序已通过 M1 至 M5 本地演示验收。微信模拟器与 PC 管理端已核对同一笔两晚订单。**iOS 和 Android 真机、真实弱网和正式发布仍未验证。**

**商家回复的展示范围**　登录 PC 官网后，可在房型详情的「近期住客评价」查看商家回复。小程序仅展示住客评价。管理端支持发送回复，评价列表暂不显示已发回复正文，请先到官网核对，避免重复发送。

| 阶段与记录 | 已验证的场景 |
|---|---|
| [M1 游客查房](docs/miniapp-m1/README.md) · [视频](docs/miniapp-m1/demo.mp4) | 无需登录查房、跨月跨年、余量、价格排序与断网重试 |
| [M2a 本机登录](docs/miniapp-m2a/README.md) · [视频](docs/miniapp-m2a/demo.mp4) | 登录回跳、会话恢复、续期、退出与换号 |
| [M2b 预订与订单](docs/miniapp-m2b/README.md) | 逐夜库存、并发抢房、模拟支付、取消、退款和 PC 同单核对 |
| [M3 会员与评价](docs/miniapp-m3/README.md) | 昵称、积分与成长值、兑换与券包、积分抵扣、收藏、退房后本人评价 |
| [M4 保洁工作台](docs/miniapp-m4/README.md) | 本人任务、开始与完成、异常重派、撤权、历史记录和房态恢复 |
| [M5 跨角色联调](docs/miniapp-m5/README.md) | 两晚模拟支付 596 元、501 入住退房、保洁重派与房态恢复、积分与本人评价、断网重试和支付超时回查 |
| [M5.1 保洁人员管理](docs/miniapp-m5-1/README.md) | 入职、离职、复职、任务交接、旧会话撤权与迁移回退 |
| [M6 虚拟机演示](docs/testing.md#v100-虚拟机验收) | 三端联调、模拟支付与退款、入住退房、保洁交接、会员评价、容器重启与数据持久化 |
| [电脑端支付宝沙箱](docs/alipay-sandbox.md) | 沙箱买家账号付款 298 元，后端验签入账，全额退款查询成功，两端订单、库存与积分核对通过 |

### 支付方式

- **微信小程序**沿用模拟支付和退款。住客网页默认也使用模拟支付，支持每 100 积分抵 1 元。优惠券可兑换和展示，尚未接入核销。
- **住客网页**可按[沙箱配置与启动步骤](docs/alipay-sandbox.md)启用支付宝电脑网站支付。打开沙箱收银台后，该订单锁定沙箱渠道，不能再用模拟支付或积分抵扣。付款后返回订单页查结果，入住前可申请原路全额退款。已验证电脑账号付款和二维码展示，未实测手机扫码付款。
- **演示环境会写入数据。** 模拟支付也会改变订单、房量和积分。写入联调请使用数据库副本和独立 Redis 实例，核对所有客户端指向同一个隔离后端。请勿清空共享 Redis、公开演示登录或录入真实证件。正式微信登录、生产收款和正式发布尚未接入。

## 本地运行

准备 JDK 17、Maven 3.9、Node.js 22、MySQL 8 和 Redis。启动 MySQL 与 Redis 后，在仓库根目录打开 PowerShell。

| 服务 | 默认地址 | 说明 |
|---|---|---|
| MySQL | `localhost:3306` | 数据库 `hotel_db_v2`，本地账号 `root` |
| Redis | `localhost:6379` | V2 使用独立逻辑库 2 |
| 后端 | `127.0.0.1:8080` | Spring Boot 3、MyBatis-Plus、JWT |
| 两个 Web 站点 | `127.0.0.1:5173 / 5174` | Vue 3、TypeScript、Vite、Pinia、Element Plus |

### 1. 准备数据库

**已有 `hotel_db_v2`** 时跳过建表。M5 单店库升级前先在副本演练[保洁人员增量迁移与回退](docs/miniapp-m5-1/README.md#增量迁移与回退)。新服务需要 `cleaner` 表和 `clean_task.version`，须与新版 PC 和微信同步切换。若已包含 `room_type_inventory` 和 `order_room_hold`，可以先做只读检查。

```powershell
mysql -h localhost -u root -p hotel_db_v2 -e "source docs/check-inventory.sql"
```

第一组结果列出超时待支付订单。后三组用于排查间夜明细、库存和房号冲突。缺表或发现差异时，按[升级与回退说明](docs/architecture.md#升级与回退)核对数据。

仅升级 M0 原始演示数据时使用[单店迁移脚本](docs/migrate-single-hotel.sql)。先停服、备份并在还原副本演练，按[迁移及回退说明](docs/architecture.md#升级与回退)执行。已迁移的库无需再执行。

<details>
<summary><strong>首次安装</strong> · 仅在没有 hotel_db_v2 时执行</summary>

```powershell
mysql -h localhost -u root -p -e "CREATE DATABASE hotel_db_v2 CHARACTER SET utf8mb4"
mysql --default-character-set=utf8mb4 -h localhost -u root -p hotel_db_v2 -e "source docs/sql/init.sql"
```

[初始化脚本](docs/sql/init.sql)创建 26 张表和 36 个外键，写入 3 个房型、5 间客房和基础角色。请勿在已有业务数据的库上重复执行。

</details>

### 2. 启动后端

先在根目录运行 `./scripts/setup-local.ps1`。[配置脚本](scripts/setup-local.ps1)首次运行时提示输入 MySQL 密码，并生成 `hotel-server/config/application-local.yml`。已有该文件时会保留原配置。需要手动配置时可参考[配置模板](hotel-server/src/main/resources/application-local.example.yml)。请保管好密钥，不要将本机配置提交到 Git。

启动前核对私有配置的 JDBC 库名、Redis 逻辑库和任务开关。首次生成的本地配置使用 `hotel_db_v2` 和 Redis 2。公共配置要求显式提供数据源 URL（本地配置、`DB_URL` 或 `SPRING_DATASOURCE_URL`）。未覆盖 Redis 配置时使用逻辑库 0，请核对隔离实例。酒店公开资料由 `hotel.info` 提供，名称、地址和电话可用 `HOTEL_NAME`、`HOTEL_ADDRESS`、`HOTEL_PHONE` 覆盖。

**接入历史库前先检查定时任务。** 本地模板关闭任务。开启后每分钟扫描一次，自动取消超过 30 分钟的普通待支付订单并归还库存。暂停期间超时订单仍占库存，无法继续支付。核对环境后可通过 `APP_JOBS_ENABLED` 设置开关，重启后端生效。沙箱启用后有独立的对账任务，即使普通任务关闭也会运行。

核对配置后启动服务。

```powershell
$env:SPRING_PROFILES_ACTIVE = 'local'
mvn.cmd -pl hotel-server spring-boot:run
```

打开[酒店资料](http://127.0.0.1:8080/user/hotel)确认服务返回 `code=200`。接口可查阅 [Knife4j](http://127.0.0.1:8080/doc.html) 和 [OpenAPI](http://127.0.0.1:8080/v3/api-docs)。

### 3. 运行微信小程序

小程序使用 uni-app、Vue 3、TypeScript 和 Pinia，独立维护依赖与锁文件。在新的 PowerShell 终端从仓库根目录执行以下命令。首次安装或锁文件变化时运行 `npm.cmd ci`。

```powershell
Set-Location hotel-miniapp
npm.cmd ci
npm.cmd run dev:mp-weixin
```

1. 等待编译完成，保持终端运行。微信开发者工具导入 **`hotel-miniapp/dist/dev/mp-weixin`**，目录内应有 `app.json`。
2. 使用自己的小程序测试号，选择「不使用云服务」。要在重新编译后沿用测试号，可将已配置的产物 `project.config.json` 复制到 `hotel-miniapp/src/project.wx.json` 后重启编译。该文件受 Git 忽略。
3. 模拟器默认直连 `http://127.0.0.1:8080`。需要切换后端时，参考[环境示例](hotel-miniapp/.env.example)设置 `hotel-miniapp/.env.development.local` 中的 `VITE_API_BASE_URL` 并重启编译。仅在本机模拟器调试时按需关闭域名校验。
4. 先用游客身份查房。演示登录只在开发构建访问本机回环地址时开放。真机无法通过手机的 `127.0.0.1` 访问电脑，需另行准备可达的 HTTPS 测试服务和合法域名。

### 4. 启动 PC 管理后台及酒店官网

在仓库根目录执行一次 `npm.cmd ci`。如遇镜像问题，可用 `npm.cmd ci --replace-registry-host=always --registry=https://registry.npmjs.org/`。运行 `npm.cmd run dev:all` 可在同一终端启动两个站点。需要单独调试时，按下表只启动对应站点。

| 入口 | 命令 | 登录条件 |
|---|---|---|
| 用户端 | `npm.cmd run dev:web` | 游客可查房，手机号首次登录注册 |
| 管理端 | `npm.cmd run dev:admin` | 至少拥有一个管理页面对应的权限 |

## 本地演示

新库不预置管理员。用不同的虚构手机号分别登录一次用户端，生成住客、管理员和保洁员账号。验证码以本机 `app.auth.demo-code` 为准，仅用于本机演示。首次授权由数据库管理员在演示库执行下面的 SQL，先替换管理员手机号。

```sql
INSERT INTO user_role (user_id, role_id)
SELECT u.id, r.id FROM user u
JOIN role r ON r.role_name = '超级管理员'
WHERE u.phone = '替换为已注册的管理员手机号' AND u.is_deleted = 0
  AND NOT EXISTS (SELECT 1 FROM user_role ur WHERE ur.user_id = u.id AND ur.role_id = r.id);
```

1. 管理员在「保洁管理 → 保洁人员」按完整手机号查找本人已注册账号，核对工作姓名后确认入职。微信「我的」刷新工作权限后可进入工作台。离职前要完成或交接所有未完成任务，复职沿用原档案。
2. 住客在微信选择日期，下单并模拟支付。记下订单号，便于前台查找。若要测试退款，另建订单并在入住前申请，已花掉赠分且余额不足时需要人工处理。
3. 前台在 PC「前台订单」找到同一笔订单，用虚构资料办理入住并记录房号。
4. 办理退房后，前台在「保洁调度」找到该房间的新任务并派工。住客可对已完成的本人订单发布评价。
5. 员工在微信「保洁工作台」刷新任务并开始清扫。遇到问题可上报异常，由前台核实后重派。清扫完成后在 PC「实时房态」确认房间恢复空闲。

## 测试与构建

| 工作目录 | 目标 | 命令 |
|---|---|---|
| 根目录 | 后端日期、沙箱验签与订单状态单测 | `mvn.cmd -pl hotel-server test` |
| 根目录 | Docker 容器集成测试与打包 | `mvn.cmd -pl hotel-server package '-Dtest=*Test,*IT'` |
| 根目录 | 两个 Web 站点类型检查与构建 | `npm.cmd run build` |
| `hotel-miniapp` | 小程序单测 | `npm.cmd test -- --no-file-parallelism` |
| `hotel-miniapp` | 类型检查 | `npm.cmd run type-check` |
| `hotel-miniapp` | 微信发布构建 | `npm.cmd run build:mp-weixin` |

没有 Docker 时，可用[本地测试脚本](scripts/test-local.ps1)。先在单独终端设置 `HOTEL_TEST_REDIS_PORT` 指向**独立测试实例**，核对端口后再执行 `./scripts/test-local.ps1`。集成测试使用逻辑库 15，不接受 6379 端口。脚本需要 MySQL 临时建库权限，结束时删除当次创建的随机测试库。

小程序发布产物在 `hotel-miniapp/dist/build/mp-weixin`，构建通过不代表真机验收或发布完成。

后端 JAR 输出到 `hotel-server/target/`，运行时从 `hotel-server/` 目录启动以加载外部配置。前端产物分别位于两个站点的 `dist/` 目录。开发服务器将 `/gateway` 转发到后端并去掉此前缀，可用 `HOTEL_API` 修改转发目标。部署时配置等效代理或在构建前设置 `VITE_API_BASE_URL`，并让页面路由回退到 `index.html`。

## 代码与文档

| 入口 | 内容 |
|---|---|
| [微信小程序](hotel-miniapp/src/) | 订房、订单、我的与预订、会员、保洁分包 |
| [用户端](hotel-web/src/) · [管理端](hotel-admin/src/) | 各站点页面和路由 |
| [Web 共享代码](packages/shared/src/) | Web 双端的请求、登录、状态和类型 |
| [业务说明](docs/business.md) | 项目目录、依赖、权限、任务流程与验收 |
| [hotel-server/src](hotel-server/src/) | 后端业务、配置与自动化测试 |
| [开发指南](docs/architecture.md) | 架构、ER 图、状态机、交易流程、业务错误码和升级说明 |
| [接口契约](docs/openapi.yaml) | 核心接口摘录，完整接口以对应配置启动后的 `/v3/api-docs` 为准 |
| [初始化 SQL](docs/sql/init.sql) · [只读对账 SQL](docs/check-inventory.sql) | 空库建表、演示数据和库存核对 |
