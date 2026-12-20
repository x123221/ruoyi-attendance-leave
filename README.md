基于若依框架的志愿者活动管理系统

## 本机启动

已配置 MySQL 9.3、Redis、Java 21 和 Node.js。本机数据库 `ry-vue` 已导入 `sql/ry_20261117.sql` 与 `sql/quartz.sql`。
数据库密码存放在被 Git 忽略的 `ruoyi-admin/src/main/resources/application-local.yml`，换电脑时需要按本机 MySQL 密码重新创建该文件。

在 PowerShell 中进入本目录，执行 `& .\start-local.ps1`，然后访问 http://127.0.0.1/ 。后端地址为 http://127.0.0.1:8080/ 。
如需在 IDEA 中运行后端，可先执行 `& .\start-local.ps1 -SkipBackend` 启动 Redis 和前端，然后运行现有的 `RuoYiApplication` 配置。其工作目录设为本目录。
运行日志保存在 `.local/`。修改后端代码后需要重新打包，首次运行前端需要在 `ruoyi-ui` 目录执行 `npm install`。

`ruoyi-manage` 目前只有 Maven 模块框架，志愿者活动业务功能还没有实现。
