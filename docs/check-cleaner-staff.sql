-- 迁移后只读核对。第一组为名单，其余应为空，出现异常需核对后再开放写端。
SELECT c.id,c.user_id,c.cleaner_no,c.status,c.name='待核名' AS pending_name FROM cleaner c ORDER BY c.id;
WITH members AS (
 SELECT ur.user_id FROM user_role ur JOIN role r ON ur.role_id=r.id WHERE r.role_name='保洁人员'
)
SELECT u.id,c.status,u.status AS account_status,u.is_deleted FROM user u
LEFT JOIN cleaner c ON c.user_id=u.id LEFT JOIN members m ON m.user_id=u.id
WHERE (m.user_id IS NOT NULL)<>COALESCE(c.status=1,0)
   OR (c.status=1 AND (u.status<>1 OR u.is_deleted<>0))
   OR c.cleaner_no<>CONCAT('BJ',LPAD(u.id,GREATEST(6,CHAR_LENGTH(u.id)),'0'));

SELECT t.id,t.status,t.cleaner_id,t.room_id FROM clean_task t
LEFT JOIN cleaner c ON c.user_id=t.cleaner_id AND c.status=1
LEFT JOIN room r ON r.id=t.room_id AND r.is_deleted=0 AND r.status=3
WHERE (t.status=1 AND t.cleaner_id IS NOT NULL) OR (t.status IN (2,3,5) AND c.id IS NULL)
   OR (t.status<>4 AND r.id IS NULL) OR t.status NOT IN (1,2,3,4,5);
SELECT room_id FROM clean_task WHERE status<>4 GROUP BY room_id HAVING COUNT(*)>1;
SELECT '授权异常' AS issue WHERE NOT EXISTS (
 SELECT 1 FROM role_permission rp JOIN role r ON r.id=rp.role_id JOIN permission p ON p.id=rp.perm_id
 WHERE r.role_name='超级管理员' AND p.perm_key='clean:staff:manage'
);
