-- 仅限尚未开放业务写入时。先停写并核对变更前清单。
-- SET @staff_target=DATABASE(), @staff_grant_added=1; 仅在本次确实新增管理员关系时设置。
-- 保留结构、权限字典、档案和日志。已发生业务操作时按设计第 4.4 节前向修复。
START TRANSACTION;
DELETE rp FROM role_permission rp JOIN role r ON rp.role_id=r.id JOIN permission p ON rp.perm_id=p.id
WHERE DATABASE()=@staff_target AND @staff_grant_added=1 AND r.role_name='超级管理员'
  AND p.perm_key='clean:staff:manage'
  AND NOT EXISTS (SELECT 1 FROM sys_log WHERE method LIKE 'cleaner.%' AND method<>'cleaner.import');
SELECT ROW_COUNT() AS removed_grants;
COMMIT;
