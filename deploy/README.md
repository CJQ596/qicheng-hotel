# Ubuntu 虚拟机数据服务

从仓库根目录进入 `deploy`。精简传输时须同时保留上一级的 `docs/sql/init.sql` 和 `docs/check-inventory.sql`。主机需要 Docker Engine、Compose v2 和 Python 3。

```sh
cd deploy
sh prepare.sh
sudo docker compose up -d --wait --wait-timeout 180 mysql redis
sh check-data.sh
```

以普通用户执行准备脚本。它首次生成本机专用的 `.env` 和 `.private/users.acl`，以后复用原值。两者均由 Git 忽略，请与持久化数据一起妥善保管。检查配置用 `docker compose config --quiet`，完整展开的配置含密码，不要截图或提交。

项目名为 `qicheng-vm`。MySQL 和 Redis 只接入内部网络 `data`，均不发布宿主机端口。后端容器将通过 `mysql:3306/qicheng_demo` 和 `redis:6379` 的逻辑库 2 访问，用独立账号和凭据。虚拟机不读取 Windows 日常库或真实业务文件。

首次启动时 MySQL 空数据卷会导入初始化 SQL。检查脚本验证表和外键数量、任务版本、人员管理权限、库存及 Redis 认证。已有数据卷不会自动重跑初始化。若健康检查失败，先查看 `sudo docker compose ps -a` 和本机日志，避免删除卷或重复导入。停止服务用 `sudo docker compose stop`，恢复用上面的启动命令。禁止将带删除卷选项的命令当作重启。
