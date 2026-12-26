# 测试与验收

[运行说明](../README.md#测试与构建) · [数据库检查](database.md) · [沙箱验收](alipay-sandbox.md)

## 隔离测试

在根目录运行 `mvn -pl hotel-server package`。普通打包不会覆盖全部集成测试。使用 Testcontainers 时另执行 `mvn -pl hotel-server test "-Dtest=*Test,*IT"`。本机方式需准备独立 Redis 进程，确认端口和逻辑库 15 无其他业务，再运行下列命令。脚本创建随机 MySQL 库，结束后仅删除当次临时库。

```powershell
$env:HOTEL_TEST_REDIS_PORT = '6394'
./scripts/test-local.ps1
npm.cmd run build
Push-Location hotel-miniapp
npm.cmd test
npm.cmd run type-check
npm.cmd run build:mp-weixin
Pop-Location
```

## 验收矩阵

| 场景 | 预期结果 | 历史证据 |
|---|---|---|
| 游客查房及续期 | 可查跨年库存，退出换号不串数据 | [查房](miniapp-m1/README.md)、[会话](miniapp-m2a/README.md) |
| 预订、支付、退款 | 并发不超卖，间夜、余额与流水一致 | [预订](miniapp-m2b/README.md)、[会员](miniapp-m3/README.md) |
| 跨角色同单 | 入住退房、异常重派、清扫、评价可串联 | [保洁](miniapp-m4/README.md)、[同单](miniapp-m5/README.md) |
| 任职交接 | 旧版本拒绝，离职无法派工，住客权益保留 | [人员管理](miniapp-m5-1/README.md) |
| 数据访问 | 经营查询字段稳定，校验拒绝空预订，批量点赞与评论逐条对应 | [集成测试](../hotel-server/src/test/java/com/hotel/system/booking/BookingInventoryIT.java) |

阶段截图和视频记录当时的版本。微信模拟器、真机、实际沙箱收银台和自动化网关测试分开记录。新版本验收要核对客户端连接到同一隔离后端，运行人员和库存对账，记录测试范围、未测项与回退点。旧网页设计见[历史档案](archive/portals.md)。

## M5.2 本地回归

- 后端 8 项单元测试和 26 项集成测试通过，包含并发库存、任职交接、审计回滚、经营查询、空预订校验和点赞顺序。使用临时 MySQL 库和独立 Redis，Maven 使用 `-DforkCount=0`。
- 微信 13 个测试文件共 105 项通过，类型检查与发布构建通过。官网、管理后台类型检查和构建通过，两个站点代理均可访问后端。
- 开放接口说明共 54 条路径。普通本地配置下核对 50 条路径及方法，其余 4 条沙箱路径按条件控制器核对。
- 未重新执行微信真机、模拟器全链路和人工支付宝沙箱交易。旧阶段截图不能作为本版重新实测的证据。
