-- MySQL 8，暂停写入、备份并审核显式保洁角色名单后，在目标库的同一连接设置
-- SET @staff_target=DATABASE(); 然后以批处理运行本文件。禁止 --force。
-- 结构操作可中断重跑，授权、建档和迁入事件在同一个数据事务中。
DROP PROCEDURE IF EXISTS migrate_m51_staff;
DELIMITER $$
CREATE PROCEDURE migrate_m51_staff()
BEGIN
  DECLARE cleaner_role, admin_role, parent, staff_perm BIGINT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  IF NOT (DATABASE() <=> @staff_target) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='未确认目标库';
  END IF;
  SET cleaner_role=(SELECT id FROM role WHERE role_name='保洁人员');
  SET admin_role=(SELECT id FROM role WHERE role_name='超级管理员');
  SET parent=(SELECT id FROM permission WHERE perm_key='service');
  IF admin_role IS NULL OR parent IS NULL OR cleaner_role IS NULL
    OR (SELECT COUNT(*) FROM role_permission WHERE role_id=cleaner_role)<>1
    OR NOT EXISTS (SELECT 1 FROM role_permission rp JOIN permission p ON p.id=rp.perm_id
                   WHERE rp.role_id=cleaner_role AND p.perm_key='clean:task:my')
    OR EXISTS (SELECT 1 FROM user_role ur JOIN user u ON u.id=ur.user_id
               WHERE ur.role_id=cleaner_role AND (u.status<>1 OR u.is_deleted<>0)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='请先核对受管角色、权限和账号状态';
  END IF;

  CREATE TABLE IF NOT EXISTS cleaner (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    cleaner_no VARCHAR(24) NOT NULL,
    name VARCHAR(50) NOT NULL,
    status TINYINT NOT NULL,
    hire_date DATE NULL,
    leave_date DATE NULL,
    remark VARCHAR(255) NULL,
    version BIGINT NOT NULL DEFAULT 0,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_cleaner_user (user_id),
    UNIQUE KEY uk_cleaner_no (cleaner_no),
    KEY idx_cleaner_status_id (status,id),
    CONSTRAINT fk_cleaner_user FOREIGN KEY (user_id) REFERENCES user(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT ck_cleaner_term CHECK (
      (status=1 AND leave_date IS NULL) OR
      (status=0 AND leave_date IS NOT NULL AND (hire_date IS NULL OR leave_date>=hire_date))
    )
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='保洁档案，离职保留';
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE()
      AND table_name='cleaner' AND column_name IN
      ('id','user_id','name','cleaner_no','status','version','remark','hire_date','leave_date','create_time','update_time'))<>11
    OR (SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE()
      AND table_name='cleaner' AND non_unique=0 AND index_name IN ('uk_cleaner_no','uk_cleaner_user'))<>2
    OR NOT EXISTS (SELECT 1 FROM information_schema.referential_constraints WHERE constraint_schema=DATABASE()
      AND table_name='cleaner' AND constraint_name='fk_cleaner_user' AND referenced_table_name='user' AND delete_rule='RESTRICT') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='已存在不兼容的 cleaner 表';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
                 AND table_name='clean_task' AND column_name='version') THEN
    ALTER TABLE clean_task ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
                 AND table_name='clean_task' AND column_name='version' AND column_type='bigint'
                 AND is_nullable='NO' AND column_default='0') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='任务版本列不兼容';
  END IF;

  START TRANSACTION;
  IF EXISTS (SELECT 1 FROM cleaner c LEFT JOIN user_role ur ON ur.user_id=c.user_id AND ur.role_id=cleaner_role
             WHERE (ur.id IS NOT NULL) <> (c.status=1)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='已有档案与保洁角色冲突，禁止自动复职';
  END IF;
  INSERT INTO permission(perm_name,perm_key,parent_id)
    SELECT '保洁人员管理','clean:staff:manage',parent
    WHERE NOT EXISTS (SELECT 1 FROM permission WHERE perm_key='clean:staff:manage');
  SET staff_perm=(SELECT id FROM permission WHERE perm_key='clean:staff:manage' AND parent_id=parent);
  IF staff_perm IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='人员权限分组冲突'; END IF;
  INSERT INTO role_permission(role_id,perm_id) SELECT admin_role,staff_perm
    WHERE NOT EXISTS (SELECT 1 FROM role_permission WHERE role_id=admin_role AND perm_id=staff_perm);

  DROP TEMPORARY TABLE IF EXISTS m51_import;
  CREATE TEMPORARY TABLE m51_import (uid BIGINT PRIMARY KEY);
  INSERT INTO m51_import SELECT ur.user_id FROM user_role ur
    WHERE ur.role_id=cleaner_role AND NOT EXISTS (SELECT 1 FROM cleaner WHERE user_id=ur.user_id);
  INSERT INTO cleaner(user_id,cleaner_no,name,status)
    SELECT uid,CONCAT('BJ',LPAD(uid,GREATEST(6,CHAR_LENGTH(uid)),'0')),'待核名',1 FROM m51_import;
  INSERT INTO sys_log(operation,method,params)
    SELECT '迁入保洁档案','cleaner.import',JSON_OBJECT('staffId',c.id,'targetUserId',c.user_id)
    FROM cleaner c JOIN m51_import m ON m.uid=c.user_id;
  DROP TEMPORARY TABLE m51_import;
  COMMIT;
END$$
DELIMITER ;
CALL migrate_m51_staff();
DROP PROCEDURE migrate_m51_staff;
