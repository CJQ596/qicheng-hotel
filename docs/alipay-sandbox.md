# 住客网页支付宝沙箱

只接入电脑网站支付与入住前全额退款。沙箱入口默认关闭，微信小程序仍使用模拟支付。无需修改现有表结构。请勿为此功能重新导入建库 SQL。

## 本地启用

1. 在支付宝开放平台选择沙箱的网页/移动应用，启用公钥模式。将下列三项保存到 `hotel-server/config/alipay-sandbox.local`，每项一行。使用同一个应用的配置，密钥只保存在本机。不要在浏览器、截图、日志或 Git 中保存私钥。
2. 在后端终端设置隔离库副本的完整 JDBC 地址 `SPRING_DATASOURCE_URL` 和独立 Redis 的 `SPRING_DATA_REDIS_HOST`、`SPRING_DATA_REDIS_PORT`。使用全新的测试副本，先检查其中没有待处理的历史沙箱交易。后端会主动查询和重试。
3. 从仓库根目录启动后端。正常的 local 配置仍负责数据库凭据、登录等。若更改后端端口，另开终端设置 `HOTEL_API` 指向该服务并运行 `npm.cmd run dev:all`。前端沿用 5173、5174、5175，避免和日常服务冲突。

```properties
app.alipay.sandbox.app-id=<沙箱应用 ID>
app.alipay.sandbox.app-private-key=<应用私钥 PKCS8 单行 Base64>
app.alipay.sandbox.alipay-public-key=<支付宝公钥 X509 单行 Base64>
```

```powershell
if (!$env:SPRING_DATASOURCE_URL -or !$env:SPRING_DATA_REDIS_PORT -or !$env:SPRING_DATA_REDIS_HOST) {
    throw '请先配置并核对隔离数据库副本和独立 Redis'
}
$env:SPRING_PROFILES_ACTIVE = 'local,alipay-sandbox'
$env:APP_JOBS_ENABLED = 'false'
$env:SERVER_PORT = '8097'
$env:SERVER_ADDRESS = '127.0.0.1'
mvn.cmd -pl hotel-server spring-boot:run
```

```powershell
$env:HOTEL_API = 'http://127.0.0.1:8097'
npm.cmd run dev:all
```

## 付款与退款

- 在住客网页下单，前往「我的订单 → 支付 → 打开沙箱收银台」。核对沙箱域名、商品和金额。仅用沙箱买家账号与支付密码，选择沙箱余额。扫码时使用沙箱客户端。账号和密码只在支付宝输入。
- 服务器按订单应付价签名。首次打开后锁定沙箱渠道，不可再模拟支付或抵扣积分。重复打开沿用同一商户单号。收银台使用新窗口，返回订单页可手动查单。页面每 6 秒查询，后端每轮结束后等待 30 秒再对账。沙箱对账独立于普通定时任务。无需公网回调。
- 尚未建单时，浏览器仍可能提交有效表单。关闭收银台、停止付款，订单支付时限 30 分钟结束后，系统额外预留 1 分钟再查证释放。已建单且待付款时，主动取消会先向支付宝关单。结果不明时保留房量。
- 到账后应显示待入住并发放积分。点击「退款 → 确认退款」，后端先检查并收回赠分，积分不足时不发起退款。处理中禁止入住并保留房量，确认全额退款后才释放。重试使用同一交易号、退款请求号和金额。持续失败时保留处理状态，核对沙箱交易记录及本地配置，切勿手工改为已退款。
- 停用前处理完待付款与退款中的订单。仅启用 local 可恢复普通模式。不要在生产环境使用沙箱配置。

## 本次联调

真实沙箱账号在电脑网页支付 298.00 元，后端验签入账。住客网页全额退款后，另查支付宝退款状态得到 `REFUND_SUCCESS`，交易号、请求号和金额相符。PC 前台与住客网页均由待入住变为已退款，预订量、占用明细、赠送积分与成长值均恢复。另单确认收银台能显示二维码，未实测手机扫码付款。
