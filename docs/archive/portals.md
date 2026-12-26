> 历史三站点方案，仅供回溯。当前入口见[业务说明](../business.md)。

# 栖程酒店三端设计与验收

## 范围与目录

一次入住贯穿三个入口。住客用手机订房，前台在电脑上分房和派工，保洁员在手机上更新任务。每个入口有独立的 index.html、路由、构建目录和部署域名。业务规则由同一 Spring Boot 应用执行。首版按全酒店授权，短信和支付只做本地模拟，暂不接入 AI、第三方收单或消息推送。

~~~
.
├── hotel-web/src/             # 5173，公开查房、预订、订单、个人中心
├── hotel-admin/src/           # 5174，工作台、前台、资源维护、派工与系统设置
├── hotel-cleaner/src/         # 5175，今日工作、异常、历史
├── packages/shared/src/       # 请求、会话轮换、类型、格式化和登录表单
├── hotel-server/src/
│   ├── main/java/com/hotel/system/
│   │   ├── controller/        # 接口权限、参数验证
│   │   ├── booking/           # 跨日库存、分房、退房
│   │   └── service/           # 订单、支付、会员、保洁
│   └── test/                  # MySQL + Redis 集成测试
├── docs/                      # 业务流程、建库脚本、契约及对账
├── scripts/                   # 本地配置和隔离测试
└── package.json / package-lock.json / tsconfig.json / vite.config.ts
~~~

根目录用 Node 22 和 npm ci 安装锁定版本。Vue 3 + TypeScript + Vue Router 管理页面，Pinia 管理会话，Axios 统一处理错误和续期，Element Plus 提供控件，Day.js 处理日期，Vite 5 分别打包。服务端用 Java 17、Spring Boot 3.3、MyBatis-Plus、MySQL 8 和 Redis。使用订单、支付、每日库存和清扫任务。增量变更需要同时支持全新建库和已有数据。

~~~mermaid
flowchart LR
  U[住客 Web] --> G[各站点 /gateway]
  A[管理后台] --> G
  C[保洁 H5] --> G
  G --> S[登录校验 / 权限 / 本人数据范围]
  S --> B[订单与运营服务]
  B --> M[(MySQL 事务)]
  S --> R[(Redis 会话和权限)]
~~~

## 页面和权限

| 入口 | 工作流 | 接口与约束 |
|---|---|---|
| 用户 | 按日期查房 → 房型详情 → 预订 → 我的订单 | /user/roomType、/user/order。服务端计算金额、校验日期和房量，订单只允许本人操作 |
| 用户 | 收藏、资料、会员、积分和券、离店评价 | /user/collect、/user/member、/user/comment |
| 管理 | 看板、订单筛选、登记住客、入住与退房 | order:manage，保留原前台流程。汇总指标明确统计范围 |
| 管理 | 房型、房间、未来房量 | room:type:manage、room:manage。房态和房型库存分别展示 |
| 管理 | 评价、会员、员工、角色、日志 | comment:manage、system 下对应权限。只返回页面需要的字段 |
| 管理 | 保洁人员、任职记录、未完成任务统计 | clean:staff:manage，人员管理页办理入离职和复职。通用角色页只读保护专属角色 |
| 管理 | 待派工、分配、交接、处理异常 | clean:task:manage，候选限具备工作资格的在职账号。进行中交接须先确认停工 |
| 保洁 | 待开始、进行中、异常、已完成 | clean:task:my，同时检查在职资格、任务版本和当前登录人等于任务负责人，禁止读取或变更他人的任务 |

三个站点按独立来源保存会话。路由按权限展示，接口仍逐次校验。公共查房不要求登录，提交预订时保留日期并跳转登录。员工登录后进入首个获授权页面。生产部署需为每个站点配置 history 回退和同源反向代理。

## 关键事务

~~~mermaid
sequenceDiagram
  actor Guest as 住客
  participant API as 酒店服务
  actor Desk as 前台
  actor Staff as 保洁
  Guest->>API: 提交房型和入住日期
  API->>API: 按日占库存、记录明细、创建待支付单
  alt 取消或超时
    API->>API: 释放占用
  else 模拟支付
    Guest->>API: 确认支付
    alt 入住前退款
      API->>API: 核对支付、积分并释放占用
    else 入住
      Desk->>API: 登记住客、锁定空闲房
      Desk->>API: 退房
      API->>API: 结单、房态待清扫、生成待分配任务
      Desk->>API: 指派保洁
      Staff->>API: 开始工作
      alt 发现异常
        Staff->>API: 填写原因
        Desk->>API: 核实后重新指派
      else 完成
        Staff->>API: 完成任务并恢复空闲
      end
    end
  end
~~~

~~~mermaid
stateDiagram-v2
  [*] --> 待分配: 退房或手动创建
  待分配 --> 已分配: 派工
  已分配 --> 进行中: 本人开始
  进行中 --> 异常: 上报原因
  异常 --> 已分配: 重派
  进行中 --> 已完成: 原子更新任务与房态
  已完成 --> [*]
~~~

库存按上海日期、入住含当天、退房不含当天计算。预订不预分房。清扫中禁止分房，短时清扫不扣减未来可售房量。每个房间至多一项未完成任务。通过行锁与条件更新阻止重复提交，任一步失败回滚整个事务。已有待清扫房间可以人工补单。更多细节见[库存与鉴权设计](../architecture.md)。

## 分批交付与验收

1. 提交设计。建立共享前端基础并拆出用户站，保留原前台源码用于迁移。
2. 完善用户业务。验证游客回跳、支付和取消、退款后房量、他人订单拒绝、会员和评价。
3. 接通管理后台。校验前台与管理员菜单、分房和退房、重复房号拦截、派工和无权限请求。
4. 交付保洁 H5。测试员工甲不能操作乙的任务，异常重派后原负责人失去访问权，完成后房间可再次入住。
5. 在临时库跑集成测试，在桌面与窄屏浏览器联调，检查三份生产构建，同步启动指南。回退前端时保留服务端数据，涉及新业务状态的回退先对账。
