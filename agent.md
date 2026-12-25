# 栖程酒店 V2 · 会话交接

每次接手先读本文和 [小程序迁移方案](docs/miniapp-migration.md)，再核对实际文件、Git 状态和用户本次要求。迁移方案第二节和 docs/refactor/ 记录此前的状态，M0 结果见下文。

## 目标和已确认决策

- 工作区为 D:\Javac\hotel-ai-v2。D:\Javac\hotel-refactor 是旧版本，勿混用启动目录、配置和历史。
- M0 环境准备已完成。一个微信小程序、一个 AppID、住客主入口，保洁放普通分包。有权限的双角色用户可切换入口。保留 Spring Boot、独立 PC Web 管理端和原住客 Web、保洁 H5 作为对照。首版不做 AI、真实支付或推送。
- 用户偏好先看方案、目录和依赖，确认后分阶段实现、验证和提交。微信开发者工具已安装，用户已扫码登录。AppID、开发权限和真机条件未核验。仍未创建小程序工程，M0 未改业务代码。

## Git 基线与分支

- 新仓库 [CJQ596/qicheng-hotel](https://github.com/CJQ596/qicheng-hotel)，origin 为 https://github.com/CJQ596/qicheng-hotel.git 。本次 git ls-remote 成功，未返回分支或标签。V2 独立初始化，不继承旧仓库历史。根提交 `8a9e5c1` 保存后端、Web 三端及原工作区基线。本次交接提交为 `docs: 记录 M0 环境验证和分支约定`，用 `git log -2 --oneline` 核对。仅本地提交，未推送，未验证远端写权限。
- `main` 为稳定分支，`develop` 为日常开发分支。M0 交接后两者指向同一提交，当前在 `develop`。后续从 develop 按需创建功能分支，验证后合回 develop，稳定版本再合入 main。未提前创建功能分支。
- 功能分支按用户指定命名，依次为 `feature/miniapp-init`、`feature/miniapp-auth`、`feature/miniapp-booking`、`feature/miniapp-member`、`feature/miniapp-cleaner`、`feature/admin-refactor`。本次没有开展管理端重构。发布与推送另行确认。

## M0 本机环境与启动

- 只改了 [V2 私有配置](hotel-server/config/application-local.yml) 中的 JDBC 库名、Redis 逻辑库和 app.jobs.enabled，按字段比对确认其他值不变。数据库凭据、JWT、AES 和演示验证码沿用原文件。该文件受 .gitignore 忽略，未进入版本库。勿打印、提交或复制密钥到客户端。后端公共默认值仍指向旧库 hotel_ai_v2 和 Redis 0，缺少私有配置时不要直接启动。
- MySQL 8.0.46，localhost:3306/hotel_db_v2。已初始化，禁止重复导入 docs/hotel_db.sql。旧库 hotel_db、hotel_ai_v2 未改动。只读复核 29 表、40 外键、2 酒店、3 房型、5 间房。三端验证后有 3 个用户、2 条角色关联、0 房单、0 保洁任务。docs/check-inventory.sql 前后四项对账均无异常。
- Redis 在 WSL Ubuntu，localhost:6379。0、14、15 已有数据，15 也是 scripts/test-local.ps1 使用的库。选择原先为空且无其他连接的逻辑库 2。已核对 RedissonConfig 与 Spring Data Redis 读取 spring.data.redis.database，实测登录和退出时客户端连接均在 2，退出后剩两条限时权限缓存。未清库。逻辑库共用实例，不做全局清理。
- 本机 local 配置显式设置 app.jobs.enabled=false。启动条件报告确认 TaskSchedule 未加载，暂停超时未支付订单关闭、年末积分过期及评论点赞同步。需测自动超时前先复核隔离及开关。保留本地演示登录，服务只监听回环地址，不暴露公网。
- Windows PowerShell，JDK 17.0.1、Maven 3.9.4、Node 22.22.3、npm 10.9.8。启动前先查 Git 状态、端口和实际配置。WSL 可能在空闲时退出，可单独打开 `wsl.exe -d Ubuntu` 并保持该终端，用 `redis-cli -n 2 ping` 核对；若服务未启动，在 Ubuntu 中运行 `sudo service redis-server start`。再从 Windows 确认 127.0.0.1:6379 可达。
- 在 V2 根目录分终端运行 `mvn -pl hotel-server spring-boot:run` 和 `npm.cmd run dev:all`。后端 127.0.0.1:8080，住客 5173、管理 5174、保洁 5175。Web 通过 /gateway 代理。使用独立浏览器上下文，避免旧登录态。验证结束已释放上述四个应用端口并结束本次 WSL 保活进程，未主动停止共享服务。

## M0 验证与账号

按用户要求保留下列本地虚构账号。通过住客 Web 自动注册，按 README.md 首次授权 SQL 仅为管理员授予超级管理员，再由管理端「账号管理」为保洁员分配角色。验证码仅从本机私有配置 app.auth.demo-code 读取。

| 入口 | 演示账号 | 验证结果 |
|---|---|---|
| 住客 Web | 13800002001 | 普通住客，无员工权限。查房返回 3 个房型，打开详情、登录回到我的订单 |
| 管理 Web | 13800002002 | 超级管理员，19 项权限。经营概览、账号搜索、保洁授权成功 |
| 保洁 H5 | 13800002003 | 保洁人员，仅 clean:task:my。本人任务、刷新、完成记录均返回正常空列表 |

- `mvn -pl hotel-server clean test` 通过 StayDatesTest 2 项。Spring Boot local 启动成功，实测连接池使用 hotel_db_v2，GET /user/roomType/list 业务码 200。核对角色关联、权限数与 Redis 会话变化。
- `npm.cmd run build` 含 vue-tsc 类型检查，三端均构建成功。Playwright 使用本机 Chrome 独立上下文验证上述页面、未登录拦截、登录和退出，最终复测无页面异常或本地 HTTP 错误。
- 未跑 BookingInventoryIT、完整预订到退房派工闭环、跨员工和跨店校验。未验证小程序构建、模拟器、真机、微信登录及支付。未部署。原 docs/refactor/PROGRESS.md 末尾已有空行，基线检查提示一处格式问题，原文件保留。

## 下次第一步

核对 `git status -sb`、`git log -2 --oneline`、`git branch -avv` 和 origin。从 develop 开始 M1。先展示独立 uni-app CLI + Vue 3 + TypeScript 工程设计、依赖兼容性、路由、接口映射、登录流程、权限边界与验收清单，按用户确认范围实施。沿用 packages/shared/src 内可复用的纯逻辑，单独处理平台请求和存储。小程序使用独立 API 根地址，真机 localhost 指向手机。

M1 仅验收无需登录的真实查房、3 个房型、日期切换、门店筛选、无房及断网重试。微信工具导入实际 mp-weixin 编译产物。后续住客交易、会员和保洁按迁移方案分期。保洁分包不承担授权，后端继续校验 clean:task:my、本人归属和派工权限 clean:task:manage。

## 当用户说“更新agent.md”

直接在项目根目录更新本文件，无需用户重复背景。先读旧内容、检查本会话修改及实际状态，保留仍有效的约束，替换过时信息。不要把计划写成已完成。

每次更新都应包含当前目标与已确认决策、本次完成事项及关键文件、实际分支和提交或无 Git 状态、执行过的验证与未测范围、风险和待确认项、下次第一步。敏感值只记录配置位置。将下面的开场白改为符合最新进度的一段话。保存并核对后，在回复中给出文件链接和同一段可以直接复制到新会话的开场白。单独更新交接文档不代表需要启动、部署或推送项目。

## 下次会话开场白

请先读根目录 agent.md 和 docs/miniapp-migration.md，核对工作区后继续栖程酒店 V2，只做 M1 最小查房。M0 已完成，按 main / develop / feature 分支模式，从 develop 新建或续用 feature/miniapp-init。已确认一个微信小程序、住客主入口、保洁分包和独立 PC 管理端。先给我看 uni-app CLI + Vue 3 + TypeScript 的目录、依赖、路由、接口映射、角色边界和验收清单，确认后再建工程，接真实查房接口并验证微信开发者工具。保留 Web 三端、私有密钥和现有演示账号，不重复导入 hotel_db_v2，不清空 Redis，沿用逻辑库 2 和关闭定时任务的配置。先不做登录、下单和保洁业务，不推送。完成后更新 agent.md 并给我下一会话提示词。
