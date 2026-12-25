-- 仅用于 M0 初始演示库及其还原副本。停止应用并备份后，用 mysql 批处理执行，禁止 --force。
-- MySQL DDL 隐式提交。检查失败须停止，回退时从完整备份恢复到新空库。
SET NAMES utf8mb4;
CREATE TEMPORARY TABLE migration_guard (
    ready TINYINT NOT NULL,
    CONSTRAINT require_m0_snapshot CHECK (ready = 1)
);
INSERT INTO migration_guard SELECT
    (DATABASE() = 'hotel_db_v2' OR DATABASE() REGEXP '^hotel_test_[0-9a-f]{32}$')
    AND (SELECT COUNT(*) FROM hotel) = 2
    AND (SELECT COUNT(*) FROM room_type) = 3
    AND (SELECT COUNT(*) FROM room) = 5
    AND (SELECT COUNT(*) FROM room WHERE hotel_id=1 AND floor=10 AND room_num IN ('1001','1002','1003')) = 3
    AND (SELECT COUNT(*) FROM room WHERE hotel_id=2 AND floor=5 AND room_num IN ('1001','1002')) = 2
    AND NOT EXISTS (SELECT 1 FROM room_order)
    AND NOT EXISTS (SELECT 1 FROM clean_task)
    AND NOT EXISTS (SELECT 1 FROM food_product)
    AND NOT EXISTS (SELECT 1 FROM food_order)
    AND NOT EXISTS (SELECT 1 FROM food_order_item)
    AND (SELECT COUNT(*) FROM permission WHERE perm_key IN ('hotel:manage','food:manage')) = 2
    AND NOT EXISTS (SELECT 1 FROM permission WHERE perm_key='file:delete');
DROP TEMPORARY TABLE migration_guard;

START TRANSACTION;
UPDATE room SET room_num=CASE room_num WHEN '1001' THEN '501' ELSE '502' END
WHERE hotel_id=2 AND floor=5 AND room_num IN ('1001','1002');
DELETE rp FROM role_permission rp JOIN permission p ON p.id=rp.perm_id
WHERE p.perm_key IN ('food:manage','hotel:manage');
DELETE FROM permission WHERE perm_key='food:manage';
UPDATE permission SET perm_name='文件删除',perm_key='file:delete',parent_id=1 WHERE perm_key='hotel:manage';
INSERT INTO role_permission (role_id,perm_id)
SELECT r.id,p.id FROM role r CROSS JOIN permission p
WHERE r.role_name='超级管理员' AND p.perm_key='file:delete';
UPDATE permission SET perm_name='客房管理',perm_key='room' WHERE perm_key='hotel';
UPDATE permission SET perm_name='保洁管理' WHERE perm_key='service';
UPDATE role SET remark='房型、评论、统计' WHERE role_name='运营管理员';
COMMIT;

ALTER TABLE room DROP FOREIGN KEY fk_room_hotel;
ALTER TABLE room DROP INDEX uk_hotel_room, DROP COLUMN hotel_id,
    MODIFY room_num VARCHAR(20) NOT NULL COMMENT '房号，全店唯一',
    ADD UNIQUE KEY uk_room_num (room_num);
ALTER TABLE room_type DROP FOREIGN KEY fk_room_type_hotel;
ALTER TABLE room_type DROP INDEX idx_hotel_status, DROP COLUMN hotel_id,
    ADD KEY idx_status (status);
DROP TABLE food_order_item, food_order, food_product;
DROP TABLE hotel;
