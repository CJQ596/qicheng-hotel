# 栖程酒店 V2 · 会话交接

每次接手先读本文和 [小程序迁移方案](docs/miniapp-migration.md)，再核对实际文件、Git 状态和用户本次要求。docs/refactor/ 为历史记录，单店版本以当前代码、实际连接和下文为准。

## 目标和已确认决策

- 工作区为 D:\Javac\hotel-ai-v2。D:\Javac\hotel-refactor 是旧版本，勿混用启动目录、配置和历史。
- M0 与单体酒店重构已完成。一个微信小程序、一个 AppID、住客主入口，保洁放普通分包。有权限的双角色用户可切换入口。保留 Spring Boot、独立 PC Web 管理端和原住客 Web、保洁 H5 作为对照。首版不做 AI、真实支付或推送。
- M1 游客查房已完成，微信开发者工具测试号已跑通真实后端。下次只做 M2a 本地演示登录与会话管理，尚未创建 M2a 分支。正式微信登录和真实微信支付不在当前范围。

## Git 与协作约定

- [CJQ596/qicheng-hotel](https://github.com/CJQ596/qicheng-hotel) 独立历史。GitHub 默认展示 main，仍停在 M0 的 `d5981c5`，不能直接用旧代码连接单店数据库。单店重构 `3928444`、后台侧栏修复 `a54e39f`、小程序方案 `824a564` 已在 develop。
- M1 从 develop 的 `824a564` 新建 `feature/miniapp-init`。依次提交 `5436f08` 工程与类型隔离、`fb2c088` 真实查房和插画、`7188ff1` 日期排序与重试、`d03b970` 验收与演示。均已推送，已快进合入 develop。交接文档的后续提交以 Git 为准。
- 接手先执行 `git status -sb`、`git branch -vv`、`git log -10 --oneline`，同步核对 origin。按最新 develop 建分支，新功能用 feature/，重构用 refactor/。每次新建分支或提交后报告分支、提交号和同步状态，并推送到 origin。分步验证后合回并推送 develop，不强推，不自行发布 main。

## M1 游客查房与微信开发者工具

- [验收记录和截图](docs/miniapp-m1/README.md)及[演示视频](docs/miniapp-m1/demo.mp4)。工程在 [hotel-miniapp](hotel-miniapp/)，uni-app CLI、Vue 3、TypeScript、Day.js、Vitest，独立 npm 清单和锁文件。根目录类型检查只覆盖原 Web 工程和共享代码。M1 尚未引入 Pinia。
- 入口为 [首页](hotel-miniapp/src/pages/home/index.vue)。小程序 src 下的 `components/StayPicker.vue` 和 `utils/stay.ts` 按上海日期查 1 至 30 晚，退房最远为今天加 90 天。可跨月、单改退房日、切换价格排序、下拉刷新。房型显示整段最低余量，`components/RoomCard.vue` 在封面为空或失败时使用本地插画。
- `api/request.ts`、`api/rooms.ts` 使用 uni.request 匿名读取 `GET /user/hotel` 和 `GET /user/roomType/list`。`utils/resource.ts` 仅采纳最新响应。开发默认直连 `http://127.0.0.1:8080`，不用 Web 的 /gateway。按需在 `hotel-miniapp/.env.development.local` 设置 VITE_API_BASE_URL，发布构建需单独配置 HTTPS 服务地址。
- 已实测微信开发者工具 2.02.2612020、基础库 3.18.1、uni-app 编译器 5.39。用户已扫码登录并授权开启「设置 → 安全设置 → 服务端口」。CLI 在 `E:\SoftWares\微信web开发者工具\cli.bat`。本次 CLI 监听本机 23279，自动化使用 9420。端口和进程可能变化，先用 PowerShell 执行 `& 'E:\SoftWares\微信web开发者工具\cli.bat' islogin` 核对。自动化用过临时目录中的 miniprogram-automator 0.13.0，未作为工程依赖提交。
- 本机已配置小程序测试号，选择「不使用云服务」。工具拒绝 touristappid。测试号保存在受 Git 忽略的 `hotel-miniapp/src/project.wx.json`，已核对与开发产物一致。仓库 manifest.json 留空 AppID。保留本机覆盖文件，勿写入仓库或提示词。仅本机模拟器的 `dist/dev/mp-weixin/project.private.config.json` 设置 urlCheck 为 false，发布配置保留域名校验。

### 重新打开与核验

1. 按下文本机说明核对后端与 Redis。先访问 `http://127.0.0.1:8080/user/hotel`。检查是否已有 `uni -p mp-weixin` 监听进程，避免重复启动。M1 末次开发编译在后台运行，重启机器后需重新核对。
2. 在 `hotel-miniapp` 目录首次安装或锁文件变化后执行 `npm.cmd ci`。若尚未监听，执行 `npm.cmd run dev:mp-weixin`，保持进程运行。微信工具直接打开已有栖程酒店项目，或导入含 app.json 的 `hotel-miniapp/dist/dev/mp-weixin`。源码与发布产物目录不用于本地联调。
3. 仅当本机测试号文件丢失时，在导入窗口点 AppID 旁的「测试号」，选小程序、不使用云服务。确认导入后，将开发产物的 project.config.json 复制到 `hotel-miniapp/src/project.wx.json` 并重启编译。若本地请求失败，检查后端、端口和工具「详情 → 本地设置」中的域名校验选项。
4. M1 小程序目录的 `npm.cmd test` 通过 16 项，`npm.cmd run type-check`、`npm.cmd run build:mp-weixin` 和根目录 `npm.cmd run build` 通过。模拟器从 12 月 31 日查到次年 1 月 2 日，共 2 晚。真实接口按价格降序返回 428、328、298 元，分别余 1、2、2 间。模拟满房与空列表，另用不可达端口验证断网提示，恢复后重试保留日期和排序。未改库存，未验收真机或生产发布。

## 单体酒店重构

- 移除餐品管理、送餐订单、住客点餐及多酒店管理。后台 11 个页面按业务分组。房型、订单、保洁和库存无需酒店 ID，楼层和全店唯一房号标识客房。保留入住登记 hotel_customer。GET /user/hotel 只读 hotel.info 中的名称、地址和电话，后两项沿用原第一家酒店的示例资料。文件删除使用 file:delete，默认只分配给超级管理员。
- 移除 Redisson、阿里云 OSS、FastJSON、未使用的 Spring Cache 配置及单条异步日志入口。保留本地上传、Spring Data Redis 会话与权限缓存、JWT、BCrypt、Knife4j 和 Spring Security 的 HTTP 防火墙、响应头与跨域处理。日志批次使用事务，日志参数只收集数值标识。
- [单店增量迁移](docs/migrate-single-hotel.sql)已应用于 hotel_db_v2。禁止重跑，禁止再次导入 docs/hotel_db.sql。修改前已将整库和 SHA-256 校验文件保存在本机用户目录 qicheng-backups 下，已验证还原副本全部 29 张表的校验值。回退需恢复到新空库并使用匹配的代码与配置，见 [升级与回退](docs/architecture.md#升级与回退)。两个旧库不变，勿覆盖。
- MySQL 8.0.46，localhost:3306/hotel_db_v2。现有 25 表、35 外键、3 房型、5 间房（501、502、1001、1002、1003）。迁移验收时 3 个用户、2 条角色关联、0 房单、0 保洁任务，四项对账均无异常。新库初始化与迁移后结构、角色、权限和房间一致。

## 后端、Web 启动与历史验证

- 私有配置 hotel-server/config/application-local.yml 受 Git 忽略，本次未改动。密钥、数据库密码和验证码只从本地配置读取。模板 application-local.example.yml 指向单店演示库，逻辑库 2，任务关闭。公共 application.yaml 仍有旧库默认值，启动前必须确认使用 local 配置。保持 app.jobs.enabled=false，超时关单、年末积分过期及评论点赞同步均暂停。不要向公网开放本地演示登录。
- Redis 在 WSL Ubuntu 的 localhost:6379，V2 独占逻辑库 2。不能清空共享实例。若 WSL 已退出，运行 `wsl.exe -d Ubuntu` 并保持终端，用 `redis-cli -n 2 ping` 核对。必要时执行 `sudo service redis-server start`。
- Windows PowerShell，JDK 17、Maven 3.9.4、Node 22.22.3、npm 10.9.8。核对端口后，在根目录分终端执行 `mvn -pl hotel-server spring-boot:run` 和 `npm.cmd run dev:all`。本轮已恢复本机演示服务，后端 127.0.0.1:8080，Web 经 /gateway 代理。后续会话需复核进程。旧浏览器会话需退出再登录。

| 入口 | 演示账号 | 验证结果 |
|---|---|---|
| 住客 Web | 13800002001 | 普通住客，无员工权限。查房返回 3 个房型，打开详情、登录回到我的订单 |
| 管理 Web | 13800002002 | 超级管理员，18 项权限。经营概览、账号搜索、保洁授权成功 |
| 保洁 H5 | 13800002003 | 保洁人员，仅 clean:task:my。本人任务、刷新、完成记录均返回正常空列表 |

- `npm.cmd run build` 含类型检查和三端构建，全部通过。使用暂存区独立副本运行 scripts/test-local.ps1，临时 MySQL 库和独立 Redis 6392 的逻辑库 15，17 项集成测试和 2 项单元测试通过。覆盖并发库存、取消退款、跨夜回滚、角色和任务归属、异常重派、会话、跨域、响应头、文件权限及日志事务。临时实例已停止。不要在已有数据的 Redis 15 上直接运行测试。
- 通过 Playwright 在隔离还原库完成三端流程。住客预订、模拟支付、前台办理 501 入住和退房、自动建任务、派工、保洁接单和完成、前台确认空闲，全部成功。11 个管理页面访问正常。副本已清理，实际演示库已核对真实查房、三个账号登录退出和权限。以上交易和登录验证限于 Web。

## 下次第一步 · M2a 尚未开始

1. 从最新 develop 创建并推送 `feature/miniapp-auth`。先复验 M1 游客查房，再对照迁移方案第 6.2 节、[LoginController](hotel-server/src/main/java/com/hotel/system/controller/LoginController.java) 和 [SessionService](hotel-server/src/main/java/com/hotel/system/service/SessionService.java) 扩展小程序请求层，选与当前 Vue 兼容的 Pinia。仅开放「订房」「我的」及登录页。
2. 本地演示登录 `POST /api/user/login` 传 phone、code，续期 `POST /api/token/refresh` 传 refreshToken，均用表单编码。退出 `POST /api/logout` 携带 Bearer 令牌。退出成功的响应为 code 200、data 为空，现有查房 GET 要求 data 非空，须分开处理。验证码仅从服务端私有配置读取，不写入客户端、日志或文档。
3. 同一会话收到 40101 时并发只刷新一次，轮换令牌与权限，鉴权失败的原请求最多重试一次。401 清理失效会话，403 不循环登录。验收冷启动恢复、回跳保留查房日期、退出、切账号、续期期间退出及旧响应隔离。重跑小程序单测、类型检查、双构建及原 Web 构建，使用模拟器实际演示。M2b 订单、M3 会员、M4 保洁留待后续。

## 下一会话提示词

请先读根目录 agent.md、docs/miniapp-migration.md 和 docs/miniapp-m1/README.md，核对 Git 与本机环境，从最新 develop 新建 feature/miniapp-auth，只做 M2a。保留游客查房，接入本地手机号验证码演示登录，完成「我的」、登录回跳、会话恢复、并发续期、权限更新、退出和切换账号。沿用微信测试号与本地私有配置，不重导数据库、不清空 Redis，不做正式微信登录、支付、订单或保洁业务。分步开发、测试、提交并推送，每次建分支和提交都报告同步状态。用微信开发者工具演示登录、退出、换号和游客查房回归，验证通过后合入并推送 develop，保持 main 不变。

## 当用户说“更新agent.md”

直接在项目根目录更新本文件，无需用户重复背景。先读旧内容、检查本会话修改及实际状态，保留仍有效的约束，替换过时信息。不要把计划写成已完成。

每次更新都应包含当前目标与已确认决策、本次完成事项及关键文件、实际分支和提交或无 Git 状态、执行过的验证与未测范围、风险和待确认项、下次第一步。敏感值只记录配置位置。用户明确要求更新交接时，撰写符合最新进度的一段开场白。保存并核对后，在回复中给出文件链接和同一段可以直接复制到新会话的开场白。单独更新交接文档不代表需要启动、部署或推送项目。
