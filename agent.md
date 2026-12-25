# 栖程酒店 V2 · 会话交接

每次接手先读本文，再核对实际文件和用户本次要求。本文记录项目进度，历史会话中的运行状态和测试结果不自动适用于这个目录。

## 当前进度

- 工作目录为 D:\Javac\hotel-ai-v2。另一个目录 D:\Javac\hotel-refactor 是旧版本，勿混用配置、启动目录和 Git 历史。
- 用户希望把住客端和保洁端做成小程序，保留 PC Web 管理端和 Spring Boot 后端。不需要 AI 功能。用户偏好先看方案、目录和依赖，再按阶段实现、验证、提交。
- 已完成环境核对和[小程序迁移方案](docs/miniapp-migration.md)。用户已安装微信开发者工具并扫码登录，本机检测到工具进程。AppID 与开发权限尚未核验。未创建小程序工程，未改业务代码或配置，未启动或测试应用。
- 推荐 uni-app CLI + Vue 3 + TypeScript，先采用一个微信小程序、住客主入口和保洁业务分包。仅为建议，未最终确认。仓库建议名 qicheng-hotel，由用户在 GitHub 创建。
- 已使用 docs/hotel_db.sql 新建并初始化 hotel_db_v2，核验 29 表、40 外键、2 家酒店、3 个房型、5 间房、0 用户，对账无异常。不要重复导入，旧库未改动。

## 环境与代码

| 项目 | 上次核验结果 |
|---|---|
| Git | V2 根目录没有 .git，git status 报非仓库。历史远端 https://github.com/CJQ596/hotel-ai.git ，历史分支 codex/hotel-refactor。V2 基线未确认，无本次提交 |
| 工具 | Windows PowerShell，Node 22.22.3，npm 10.9.8。后端需要 JDK 17、Maven |
| MySQL | localhost:3306。目标 hotel_db_v2 已就绪，当前应用默认配置和私有配置仍为 hotel_ai_v2。旧库 hotel_db、hotel_ai_v2 均需保留。切库时核对 Redis 隔离及任务开关 |
| Redis | 预期 localhost:6379，逻辑库 0。启动前确认实际配置，避免不同项目共享会话和缓存 |
| 配置 | hotel-server/config/application-local.yml 已存在，受 Git 忽略。保留原文件及密钥，勿复制到文档或客户端。运行前检查定时任务，避免误关存量订单 |
| Web | hotel-web 5173、hotel-admin 5174、hotel-cleaner 5175。根目录 npm.cmd run dev:all 启动现有 Web 三端，npm.cmd run check 检查类型，npm.cmd run build 构建。均非小程序命令 |
| 后端 | hotel-server，默认 8080。根目录 mvn -pl hotel-server spring-boot:run。先核对本地配置和端口 |
| 文档 | README.md、docs/portals.md、docs/architecture.md、docs/openapi.yaml。docs/refactor/PLAN.md 和 PROGRESS.md 记录此前的环境准备。以当前源码和实测为准 |

## 接下来怎么做

1. 先读 docs/miniapp-migration.md。按 M0 确认新仓库地址、是否继承历史和小程序方案，保留本地独有改动。先核对 Redis 隔离和定时任务，再切本地配置到 hotel_db_v2。新库没有旧账号。
2. 明确是否独立发布。先提供小程序目录、依赖、路由、接口映射、登录流程、角色边界与验收清单。迁移期间保留已有 Web 页面作为对照。
3. 建立最小工程，先跑通一个真实查房请求，再接登录和订单。现有 packages/shared/src 中可复用纯类型、日期和金额逻辑。Element Plus、浏览器存储、Vue Router、Axios 和 /gateway 代理需评估平台适配。开发者工具模拟器、真机和生产环境分开配置地址，真机的 localhost 指向手机自身。
4. 住客端先做房型、预订、订单、模拟支付和退款，再补会员、收藏、评价、点餐。微信身份接入与真实支付单独规划。保洁端接入本人任务、开始、上报、完成、历史。后端继续校验 clean:task:my 和任务归属，管理端用 clean:task:manage 派工。双角色账号需要能切换入口。
5. 在隔离数据上验证预订、入住、退房自动建单、派工、异常重派、清扫完成和房态恢复。覆盖跨员工越权与跨店同号。分别记录编译、模拟器和真机结果，不把 Web 测试当作小程序验收。

参考 [微信开发者工具下载](https://developers.weixin.qq.com/miniprogram/dev/devtools/download.html) 和 [uni-app CLI](https://uniapp.dcloud.net.cn/quickstart-cli.html)。采用 CLI 后，按实际工程脚本构建 mp-weixin，向微信工具导入编译产物。

## 当用户说“更新agent.md”

直接在项目根目录更新本文件，无需用户重复背景。先读旧内容、检查本会话修改及实际状态，保留仍有效的约束，替换过时信息。不要把计划写成已完成。

每次更新都应包含当前目标与已确认决策、本次完成事项及关键文件、实际分支和提交或无 Git 状态、执行过的验证与未测范围、风险和待确认项、下次第一步。敏感值只记录配置位置。将下面的开场白改为符合最新进度的一段话。保存并核对后，在回复中给出文件链接和同一段可以直接复制到新会话的开场白。单独更新交接文档不代表需要启动、部署或推送项目。

## 下次会话开场白

请先读根目录 agent.md 和 docs/miniapp-migration.md，继续栖程酒店 V2，只做 M0 环境准备。微信开发者工具已安装并登录，推荐新仓库 qicheng-hotel。先确认仓库地址、是否保留旧历史和一个微信小程序双角色的方案。hotel_db_v2 已初始化，不要重复导入。核对 Redis 隔离和定时任务，保留本地密钥，将 V2 私有配置切到新库，验证后端和原 Web 三端。先不写小程序业务代码，完成后更新 agent.md 并给我下一会话提示词。
