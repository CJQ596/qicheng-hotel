# 数据库与升级

[项目首页](../README.md) · [库存设计](architecture.md#按日库存) · [人员设计与 ER 图](cleaner-staff-design.md)

使用 MySQL 8。执行 UTF-8 脚本时，mysql 客户端显式指定 `--default-character-set=utf8mb4`，避免中文角色名比较产生误报。当前单店结构共 26 表、203 列、36 个外键。业务关联使用主键和权限标识，旧库升级后的权限 ID 可能和新库不同。

| 领域 | 表 | 关键约束 |
|---|---|---|
| 用户与实名 | user、user_identity | 手机号唯一，证件数据使用原有密钥 |
| 访问控制 | role、permission、role_permission、user_role | 角色与权限按关系表关联 |
| 房量 | room_type、room、room_type_inventory、order_room_hold | 同一房型每天一行库存，每个订单每晚一条占用 |
| 交易 | room_order、hotel_customer、payment | 入住分配房号，支付结果与业务单核对 |
| 会员 | member_level、user_member、points_record、coupon | 余额变化有流水，成长值和可用积分分开 |
| 社区 | comment、comment_reply、comment_like、comment_report、collect、collect_tag | 每单最多一条评价 |
| 保洁与日志 | cleaner、clean_task、sys_log | 账号与工号各自唯一，任务和档案独立校验版本 |

## 先核对库版本

- 空库使用 [init.sql](sql/init.sql)。脚本创建表、房型、样例客房、会员等级和角色权限。首次授权见首页。
- M0 双店演示库专用 [单店迁移](migrate-single-hotel.sql)。只接受原始演示数据，先读[适用条件](architecture.md#升级与回退)。
- 已有逐夜库存的 25 表单店库使用 [人员增量迁移](migrate-cleaner-staff.sql)。停止写入，备份并在新库恢复，逐表校验，核对保洁专属角色和未完成任务。按[同一连接批处理顺序](miniapp-m5-1/README.md#增量迁移与回退)演练后再切换。
- 已有 cleaner 和 clean_task.version 时，先执行[人员对账](check-cleaner-staff.sql)与[库存对账](check-inventory.sql)。人员首组是核名清单，其余异常结果应为空。首批迁入档案需核实工作姓名，未知入职日期留空。完整流程可在隔离库使用[同单检查](sql/check-booking-flow.sql)。

## 故障处理

DDL 可能隐式提交。未开放写入时，[撤销人员管理授权](rollback-cleaner-staff.sql)仅适用于本轮新增授权且没有后续任职事件的场景，保留档案、日志及表结构。发生业务写入后须冻结相关操作、保留增量、核对交易和人员状态，优先前向修复。如需恢复，在新库还原备份并补齐增量，核对后再切换。禁止覆盖原库或清空共享 Redis。
