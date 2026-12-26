# 栖程酒店开发指南

[返回首页](../README.md) · [核心接口](openapi.yaml) · [表结构与演示数据](sql/init.sql) · [库存对账](check-inventory.sql)

## 从一次预订看系统分工

```mermaid
flowchart LR
    V[PC 官网 / PC 管理后台 / 微信双角色小程序] -->|HTTP JSON| W[Spring MVC]
    W --> A[身份与权限拦截器]
    A --> S[订单和库存服务]
    A --> R[(Redis 会话)]
    S --> Q[MyBatis-Plus 与 MyBatis XML]
    Q --> M[(MySQL 订单与日库存)]
    T[每分钟扫描超时订单] --> S
    S --> R
```

前端通过 `/gateway` 请求后端。开发环境的 Vite 代理会移除该前缀。MySQL 保存订单、支付流水和逐日库存，Redis 保存会话、订单号序列和部分业务缓存。库存扣减由 MySQL 事务保证。

| 修改目标 | 代码入口 |
|---|---|
| 房型列表与预订页面 | [页面](../hotel-web/src/views/) · [请求封装](../packages/shared/src/api/http.ts) · [日期校验](../packages/shared/src/utils/stay.ts) |
| 登录与权限 | [路由守卫](../hotel-web/src/router/index.ts) · [会话服务](../hotel-server/src/main/java/com/hotel/system/service/SessionService.java) · [拦截器](../hotel-server/src/main/java/com/hotel/system/interceptor/) |
| 查房与下单 | [余房计算](../hotel-server/src/main/java/com/hotel/system/service/impl/RoomInventoryServiceImpl.java) · [订单事务](../hotel-server/src/main/java/com/hotel/system/service/impl/RoomOrderServiceImpl.java) |
| 日期、房间容量和入住 | [预订领域代码](../hotel-server/src/main/java/com/hotel/system/booking/) · [库存 SQL](../hotel-server/src/main/java/com/hotel/system/mapper/RoomTypeInventoryMapper.java) |
| 定时任务与回归测试 | [任务调度](../hotel-server/src/main/java/com/hotel/system/task/TaskSchedule.java) · [单元及集成测试](../hotel-server/src/test/java/com/hotel/system/booking/) |

## 订单与房间

```mermaid
stateDiagram-v2
    state "1 待支付" as Pending
    state "2 待入住" as Paid
    state "4 入住中" as Staying
    state "5 已完成" as Finished
    state "6 已取消" as Cancelled
    [*] --> Pending
    Pending --> Cancelled: 主动取消或超时
    Pending --> Paid: 模拟支付
    state "7 已退款" as Refunded
    Paid --> Refunded: 模拟退款并释放库存
    Refunded --> [*]
    Paid --> Staying: 到店分房
    Staying --> Finished: 退房
    Cancelled --> [*]
    Finished --> [*]
```

- 普通支付使用下单时确定的应付金额。会员折扣和积分抵扣沿用已有规则。只有待支付订单能取消。
- 支付完成后保留房型配额。前台仅可在入住区间内为已支付订单分房，兼容状态为 3 的旧确认单和已预分房记录。
- 办理入住会锁定订单和房间，同一笔事务登记 1 至 10 位住客。证件号加密存储，不随住客接口返回。
- 退房时结束该订单的全部在住记录，房间转为待清扫，同事务创建待分配任务。清扫完成后才能再次入住。提前退房仍保留原订单间夜，不自动退款。

## 按日库存

以 5 月 10 日入住、5 月 13 日退房为例，订单占用 10、11、12 日三个间夜。若每天余房分别为 3、1、2 间，页面显示整段可订 1 间。退房当天的库存不受这笔预订影响。

```mermaid
flowchart TD
    A[校验身份、日期和房型] --> B[按日期升序逐晚占用]
    B --> C{每晚均有余量}
    C -->|否| D[回滚整单并返回冲突日期]
    C -->|是| E[写入订单、占用明细与待支付流水]
    E --> F[提交事务]
    F --> G{待支付状态条件更新}
    G -->|取消或超时| H[逐日归还并删除占用明细]
    G -->|模拟支付| I[记录支付流水]
    G -->|状态已变化| J[拒绝重复操作]
```

| 场景 | 约束 |
|---|---|
| 日期校验 | 按上海时间，允许当天入住。每单 1 至 30 晚，最晚退房日为今天加 90 天 |
| 余房查询 | 缺少日库存记录时按未删除且非维修的房间数计算，浏览不写库。下单时重新检查余量 |
| 并发下单 | `booked < total` 时才允许加一。任一晚失败，整单回滚 |
| 取消和超时 | 以订单号查出逐日明细，同一事务内归还库存。超时扫描逐单提交，某一笔失败不会中断后续订单 |
| 维修及删房 | 房型容量变更与下单通过房型行锁协调。新容量低于已售数量时拒绝变更 |

### 核心数据关系

```mermaid
erDiagram
    ROOM_TYPE ||--o{ ROOM : contains
    ROOM_TYPE ||--o{ ROOM_TYPE_INVENTORY : capacity
    USER ||--o{ ROOM_ORDER : places
    ROOM_TYPE ||--o{ ROOM_ORDER : reserved
    ROOM o|--o{ ROOM_ORDER : assigned
    ROOM_ORDER ||--o{ ORDER_ROOM_HOLD : nights
    ROOM_ORDER ||--o{ PAYMENT : attempts
    ROOM_ORDER ||--o{ HOTEL_CUSTOMER : guests
```

`room_type_inventory` 以房型和营业日唯一标识一行，`order_room_hold` 以订单号和营业日唯一标识一行。全店房号唯一，分房使用 `room_id`。支付流水通过 `transaction_id` 去重。

## 接口与会话

游客可以查询酒店和房型。登录返回用户资料、访问令牌和刷新令牌。调用受保护接口时发送 `Authorization: Bearer <accessToken>`。访问令牌有效期 30 分钟，刷新令牌有效期 7 天且每次刷新后更换。退出会撤销本次登录的会话。

前台操作需要 `order:manage`。住客只能查询、支付或取消自己的订单。后端返回 `code`、`message` 和 `data`，客户端应检查业务码，即使 HTTP 状态为 200。

| 业务码 | 含义与处理 |
|---|---|
| 200 | 成功，读取 data |
| 400 | 检查日期、参数和表单内容 |
| 401 / 40101 | 会话不可用或访问令牌失效。可刷新时尝试一次，失败后重新登录 |
| 403 | 缺少权限或演示功能未开启 |
| 404 | 记录不存在或当前用户不可见 |
| 409 | 库存不足、房态冲突或订单状态已改变。刷新后核对当前状态 |

## 升级与回退

### M5 单店库升级到 M5.1

先阅读[保洁人员迁移与回退步骤](miniapp-m5-1/README.md#增量迁移与回退)。[人员服务](../hotel-server/src/main/java/com/hotel/system/service/CleanerStaffService.java)按账号锁定档案，并在同一事务写入任职状态、角色关系和操作日志。调度与本人写操作按用户 ID 升序锁定相关账号、档案，再锁房间和任务，以负责人、状态和版本校验更新。任务的 cleaner_id 仍指向 user.id。状态 2、3 可交接，状态 5 核实后重派，均回到 2。状态 4 只读。

权限拦截器聚合角色权限后，按数据库结果重算人员管理、调度和本人工作权限。只有账号可用、档案在职且专属角色配置正确的员工进入候选。离职不删除住客会话。角色权限变更提交后删除对应缓存，缓存异常需恢复服务再试。参见[设计及 ER 图](cleaner-staff-design.md)。

### M0 原始演示库升级到单店版

以下步骤仅适用于 M0 原始演示库。单店只保存客房和房型，公开资料从 `hotel.info` 配置读取，文件删除使用独立的 `file:delete` 权限。支付状态、积分流水和库存变更仍由 MySQL 事务共同提交。

1. 停止前后端写入，备份现库与外部配置，保留原密钥。在独立空库恢复备份，核对全部表的行数与校验值。副本名使用 `hotel_test_` 加 32 个小写十六进制字符。
2. 在还原副本上用 MySQL 8 批处理模式执行 [增量脚本](migrate-single-hotel.sql)。脚本要求初始两家酒店和五间样例房，无房单、保洁任务与餐饮数据。禁止使用 `--force`。任何检查失败均应停下核对，不在有业务订单的数据库上执行。
3. 验证后，在停服且与备份一致的 `hotel_db_v2` 上执行同一脚本。以下命令使用 PowerShell 7 和 mysql 客户端的批处理模式，需在仓库根目录运行，非零退出码表示迁移未完成。

~~~powershell
Get-Content -Raw -Encoding utf8 docs/migrate-single-hotel.sql | mysql --default-character-set=utf8mb4 -h localhost -u root -p hotel_db_v2
~~~

4. 确认 25 表、35 外键，原五层两间房改为 501、502，十层 1001 至 1003 不变。执行[只读对账](check-inventory.sql)，核对用户及角色，重启单店版本并重新登录。权限缓存使用独立前缀，不清空共享 Redis。
5. MySQL 结构变更会隐式提交。需要回退时保持停服，保留故障库和新增交易，在新空库恢复原备份，切回对应旧版本与配置。核对新增交易及库存后再恢复服务。

## 回归范围

[日期测试](../hotel-server/src/test/java/com/hotel/system/booking/StayDatesTest.java) 覆盖入住和退房边界。[集成测试](../hotel-server/src/test/java/com/hotel/system/booking/BookingInventoryIT.java) 使用真实 MySQL 和 Redis，覆盖 200 线程抢 10 间房、跨夜回滚、重复取消、日库存对账、维修容量、并发分房、多人退房、单店房号唯一性、退款和积分回滚、派工归属、异常重派、房态恢复、分页及会话失效。

浏览器演示步骤见[本地演示](../README.md#本地演示)。并发测试验证库存正确性，不代表生产吞吐量。

## 数据访问与客户端边界

官网和后台共用 packages/shared 下的 Axios、会话、登录和类型。微信工程独立安装依赖，主包承载登录与查房，预订、会员和保洁各自分包。浏览器通过 /gateway 转发，微信使用独立 API 地址。

服务层负责事务。普通单表访问使用 MyBatis-Plus，经营统计、档案筛选、审计、任务更新等 SQL 位于 [Mapper XML](../hotel-server/src/main/resources/mapper/)。库存的原子扣减与归还保留在 [库存 Mapper](../hotel-server/src/main/java/com/hotel/system/mapper/RoomTypeInventoryMapper.java)。测试通过独立 JDBC 查询核对持久化结果。

人员交接先按 ID 顺序锁定涉及的账号，再锁定档案。任务变更先锁房间再锁任务，核对负责人、状态与版本，更新必须影响一行。加锁查询清除本地缓存，审计写入加入同一事务。评价列表按分页顺序批量发送 Redis 点赞查询。

参见[业务规则](business.md)、[库版本与恢复](database.md)及[测试矩阵](testing.md)。
