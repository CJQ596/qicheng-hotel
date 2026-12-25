# M1 游客查房验收

[查看微信模拟器截图演示视频](demo.mp4)（约 19 秒）。前六幅为真实查房，末两幅为模拟的满房和空列表。

本机使用 Node 22.22.3、npm 10.9.8、uni-app 编译器 5.39、微信开发者工具 2.02.2612020 和基础库 3.18.1。依赖按 [vite-ts 模板](https://github.com/dcloudio/uni-preset-vue/tree/3e36c8165af5ab615ab331bc550a9c6fabcaf11e) 精简并锁定。

## 复演

1. 确认单店后端运行在 `127.0.0.1:8080`，使用现有 `hotel_db_v2`，无需导入 SQL。可先访问 `/user/hotel` 核对。
2. 在 `hotel-miniapp` 内首次运行 `npm.cmd ci`，再运行 `npm.cmd run dev:mp-weixin`。微信开发者工具导入 `hotel-miniapp/dist/dev/mp-weixin`。新机器选择小程序测试号、不使用云服务。仅本地模拟器调试时在详情的本地设置中关闭合法域名校验。
3. 需要保留测试号时，将导入后生成的 `dist/dev/mp-weixin/project.config.json` 复制到 `src/project.wx.json`，重启开发编译。该本地覆盖文件受 Git 忽略。开发环境默认连本机，可在 `.env.development.local` 设置 `VITE_API_BASE_URL`。发布构建需单独指定 HTTPS 服务地址。
4. 打开首页，点入住日期选择起始日，必要时点右箭头跨月，再点退房日和底部查房按钮。单独调整退房日可直接点右侧日期。点价格排序切换升降序，下拉重新查询。

| 首页（真实接口） | 跨年两晚 | 降序结果（真实接口） |
|---|---|---|
| ![首页](home.png) | ![选择日期](cross.png) | ![查询结果](sorted.png) |

## 实测范围

- 微信模拟器以游客身份读取酒店与 3 个房型。12 月 31 日入住、次年 1 月 2 日退房，共 2 晚。降序依次为 428、328、298 元，整段分别余 1、2、2 间。封面为空时使用本地插画。
- 微信自动化仅在模拟器临时替换请求结果，检查 [满房](sold.png) 和空列表。另将一次查房请求指向不可达的本机端口，提示连接失败。恢复真实请求后点重新查房，日期和降序保留，房型恢复。未更改库存。
- 小程序 `npm.cmd test` 通过 16 项，`npm.cmd run type-check`、`npm.cmd run build:mp-weixin` 和仓库根目录 `npm.cmd run build` 均通过。
- 本次只验收开发者工具模拟器，未做真机验证、正式发布、登录、下单或支付。
