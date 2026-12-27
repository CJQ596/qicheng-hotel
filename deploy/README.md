# Ubuntu 虚拟机隔离部署

从仓库根目录进入 `deploy`。精简传输时须同时保留上一级的 `docs/sql/init.sql` 和 `docs/check-inventory.sql`。主机需要 Docker Engine、Compose v2 和 Python 3。仅供虚拟机演示，启用模拟登录与模拟支付，关闭普通定时任务和支付宝沙箱。禁止将演示登录暴露到公网。

## 数据服务

```sh
cd deploy
sh prepare.sh
sudo docker compose up -d --wait --wait-timeout 180 mysql redis
sh check-data.sh
```

以普通用户执行准备脚本。它首次生成本机专用的 `.env`、`.private/users.acl` 和 `.private/server.env`，以后复用原值。后端密钥、演示验证码和数据库密码均由 Git 忽略，请与持久化数据一起妥善保管。检查配置用 `docker compose config --quiet`，完整展开的配置含密码，不要截图或提交。

项目名为 `qicheng-vm`。MySQL 和 Redis 只接入内部网络 `data`，均不发布宿主机端口。后端容器将通过 `mysql:3306/qicheng_demo` 和 `redis:6379` 的逻辑库 2 访问，用独立账号和凭据。虚拟机不读取 Windows 日常库或真实业务文件。

首次启动时 MySQL 空数据卷会导入初始化 SQL。检查脚本验证表和外键数量、任务版本、人员管理权限、库存及 Redis 认证。已有数据卷不会自动重跑初始化。若健康检查失败，先查看 `sudo docker compose ps -a` 和本机日志，避免删除卷或重复导入。停止服务用 `sudo docker compose stop`，恢复用上面的启动命令。禁止将带删除卷选项的命令当作重启。

## Spring Boot 后端

在构建机的干净源码目录运行 `mvn -pl hotel-server package`。将生成的可执行 JAR 上传为虚拟机上的 `deploy/server.jar`，不上传本地配置。核对两端 SHA-256，确认文件归部署用户所有，数据服务健康后在虚拟机的 deploy 目录执行以下命令。

```sh
sh prepare.sh
sudo docker compose up -d --no-deps --wait --wait-timeout 180 server
python3 check-server.py
```

后端容器使用 Java 17，按部署用户的 UID 和 GID 运行。上传文件持久化到 `deploy/uploads/`。容器内监听 8080，仅映射到虚拟机回环地址 18080。Windows 访问时可用 SSH 将本地空闲端口转发到虚拟机的 `127.0.0.1:18080`。

默认检查酒店和房型查询，适用于已初始化的演示库。另执行 `python3 check-server.py --session` 会创建或复用一个虚构住客，测试登录、刷新和退出，保留住客账号，不产生订单。更换 JAR 后在启动命令中添加 `--force-recreate`，仅重建 server。保留上版 JAR 便于在库结构兼容时回退。

## 官网和管理后台

在构建机的干净源码根目录执行 `npm ci` 和 `npm run build`，构建时使用默认接口前缀 `/gateway`。将 `hotel-web/dist/` 和 `hotel-admin/dist/` 的内容分别复制到虚拟机的 `deploy/static/web/` 和 `deploy/static/admin/`，两个目录下应各有一个 `index.html`。只上传构建产物，确保 Nginx 能读取文件。后端健康后在虚拟机的 deploy 目录执行以下命令。

```sh
docker compose config --quiet
sudo docker compose up -d --no-deps --wait --wait-timeout 120 nginx
python3 check-web.py
```

Nginx 只连接 web 网络，将两个站点的 `/gateway/` 转发至后端。检查脚本验证首页、前端路由回退、JS 和 CSS、缺失资源的 404 响应及酒店和房型查询。实际登录和业务操作需另行验收。若更换了整个 static 目录或 nginx.conf 文件，在上述启动命令中添加 `--force-recreate` 重新挂载。需要暂停网站时用 `sudo docker compose stop nginx`。

## Windows 访问与小程序联调

两个站点和后端仅绑定虚拟机回环地址。在 Windows PowerShell 里将下方的 `user@vm` 替换为实际 SSH 目标，按需用 `-i` 指定密钥。保持窗口打开，在浏览器访问 [官网](http://127.0.0.1:15173/) 和 [管理后台](http://127.0.0.1:15174/)。按 Ctrl+C 关闭隧道。

```powershell
ssh -NT -o ExitOnForwardFailure=yes -L 127.0.0.1:15173:127.0.0.1:15173 -L 127.0.0.1:15174:127.0.0.1:15174 -L 127.0.0.1:18080:127.0.0.1:18080 user@vm
```

新库不预置管理员。先在官网用虚构账号登录，验证码由部署者在虚拟机上查看 `.private/server.env` 中的 `APP_AUTH_DEMO_CODE`。按[首次授权说明](../README.md#本地演示)在虚拟机的 `qicheng_demo` 库授权后重新登录。请勿分享验证码或配置文件。

在仓库根目录另开 PowerShell 窗口。已安装小程序依赖且锁文件未变时，可跳过 `npm.cmd ci`。

```powershell
Set-Location hotel-miniapp
npm.cmd ci
$env:VITE_API_BASE_URL = 'http://127.0.0.1:18080'
$env:UNI_OUTPUT_DIR = Join-Path $PWD 'dist\vm\mp-weixin'
npm.cmd run dev:mp-weixin
```

微信开发者工具导入 `hotel-miniapp/dist/vm/mp-weixin`，仅在本机模拟器调试时按需关闭域名校验。用管理端已派工的测试账号登录，核对房号和任务状态。结束调试后关闭该 PowerShell 窗口，避免后续构建沿用虚拟机地址。

## 原地重启与检查

仅在四个服务都已部署且可以暂停演示时执行。先停止业务写入，记录订单、库存、积分、任务、评价和回复等基线。保留数据卷、上传目录和私有配置。在虚拟机的 `deploy` 目录运行以下命令。

```sh
sudo docker compose stop -t 60
sudo docker compose up -d --no-recreate --pull never --wait --wait-timeout 180
sh check-data.sh
python3 check-server.py
python3 check-web.py
```

上述脚本检查数据结构、库存和服务可用性。还需将重启后的业务记录与基线逐项对照，见[本次验收范围](../docs/testing.md#v100-虚拟机验收)。若有差异，先保留现场排查，避免重新初始化或删除数据卷。
