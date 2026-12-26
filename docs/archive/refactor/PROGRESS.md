# 重构进度 · hotel-ai-v2

> 执行约定：每次只实施 `docs/refactor/PLAN.md` 中一个已确认的步骤，不扩大范围；完成后运行相关测试，并在此记录修改文件、测试结果、未解决问题和下一步；遇到计划中的重大设计问题先停止，交架构会话审查。

## 2026-12-25 · 补齐本地配置并启动联调（PLAN 步骤 1–7，进行中收尾）

### 已完成

1. **步骤 1**：用 `RandomNumberGenerator` 生成 48 字节 JWT 密钥、16 字节 AES key、16 字节 AES iv，只写入本地配置，未写入文档或日志。
2. **步骤 2**：新建 `hotel-server/config/application-local.yml`（616 字节，UTF-8 无 BOM）。MySQL 密码沿用本机同用户 `D:\Javac\hotel-refactor` 项目本地配置中的 root 密码；库名为 `hotel_ai_v2`，Redis `localhost:6379` 逻辑库 0，`app.demo.enabled: true`、`app.auth.demo-code: "123456"`、`app.jobs.enabled: true`。
3. **步骤 3**：Redis 在 WSL Ubuntu 中为 `active (running)`，Windows 侧 `127.0.0.1:6379` 探测为 `True`。
4. **步骤 4**：`npm.cmd ci` 首次及第二次因 `ECONNRESET` 失败（大包下载 30s+ 后断连）；第三次加 `--prefer-offline --fetch-retries=5 --fetch-timeout=180000 --registry=https://registry.npmjs.org/` 成功，101 个包，用时约 2 分钟。
5. **步骤 5**：`mvn -pl hotel-server spring-boot:run` 启动成功，日志出现 `Started IntelliHotelApplication`，监听 8080；`/user/roomType/list` 返回 `code: 200` 与 3 个种子房型。
6. **步骤 6**：`npm.cmd run dev:all` 启动三个前端，5173/5174/5175 均返回 200；经 `http://127.0.0.1:5173/gateway/user/roomType/list` 代理访问后端返回 `code: 200`。
7. **步骤 7**：通过 `POST /api/user/login?phone=13800000000&code=123456` 验证演示验证码登录成功，返回 `accessToken`、`refreshToken`；测试账号 `13800000000`（用户0000）自动创建。按 PLAN 中的 SQL 为其分配「超级管理员」，重新登录后 `permissions` 数量为 19，包含 `clean:task:my`。

### 修改文件

- 新建 `hotel-server/config/application-local.yml`（已被 `.gitignore` 的 `application-local.yml` 规则忽略）。
- 更新 `docs/refactor/PROGRESS.md`（本记录）。
- 运行产物（均属 gitignore 范围）：`node_modules/`、各站点 `dist/`、`hotel-server/target/`。

### 测试结果

- `mvn -pl hotel-server test`：`BUILD SUCCESS`，`StayDatesTest` 2 个测试通过，0 失败 / 0 错误。
- `npm.cmd run build`：`vue-tsc --noEmit` 通过，web / admin / cleaner 三个站点均构建成功。
- 启动冒烟：后端 8080、前端 5173/5174/5175 与 `/gateway` 代理均正常；演示登录成功。
- **进程清理**：验证完成后已停止本次启动的后端与三个前端进程，8080/5173/5174/5175 均已释放，无残留 java/node 项目进程。MySQL 与 WSL 中的 Redis 未停（PLAN 列为共享前置服务）。

### 未解决问题 / 说明

- 未在浏览器中实际点击走通预约、支付、退房、保洁等完整 UI 流程；本次只做启动与接口级冒烟。
- 测试账号仅分配了「超级管理员」，「保洁人员」未自动分配，可在管理端「账号管理」给另一个测试账号分配后再验证保洁端。
- 本地库现有 1 个测试用户（`13800000000`）及 1 条 `user_role` 记录，均为 PLAN 步骤 7 的验收操作产生。
- `npm ci` 对 registry 网络较敏感，后续如重装依赖失败，优先用上述 `--prefer-offline` 重试命令。

### 下一步

- 用户确认后按 PLAN 步骤 5、6 自行启动后端与前端；如需完整业务联调，按 PLAN 步骤 7 在管理端分配角色后用浏览器逐项验收。

