-- MySQL 8，只读。先选中本轮隔离副本，在同一连接设置 @m5_order 和 @m5_task。
-- 订单、支付和评价。主单应为两晚、已完成、一次模拟支付、一条本人评价。
SELECT o.order_no, o.id, o.check_in, o.check_out, o.days, o.order_status,
       r.room_num, r.status AS room_status, o.pay_status, o.pay_price,
       (SELECT COUNT(*) FROM payment WHERE order_no = o.order_no) AS payments,
       p.pay_type, p.pay_amount, p.status AS payment_status,
       c.score, c.user_id = o.user_id AND c.room_type_id = o.room_type_id AS own_review
FROM room_order o
LEFT JOIN room r ON r.id = o.room_id
LEFT JOIN payment p ON p.order_no = o.order_no
LEFT JOIN comment c ON c.order_no = o.order_no
WHERE o.order_no = @m5_order;

-- 展开计划日期，避免漏了一晚时仅按已有占用查询而未发现。另跑 ../check-inventory.sql 查全库。
WITH RECURSIVE nights AS (
    SELECT order_no, room_type_id, check_in AS biz_date, check_out
    FROM room_order WHERE order_no = @m5_order
    UNION ALL
    SELECT order_no, room_type_id, biz_date + INTERVAL 1 DAY, check_out
    FROM nights WHERE biz_date + INTERVAL 1 DAY < check_out
)
SELECT n.biz_date, i.total, i.booked, h.id IS NOT NULL AS held
FROM nights n
LEFT JOIN room_type_inventory i USING (room_type_id, biz_date)
LEFT JOIN order_room_hold h ON h.order_no = n.order_no
    AND h.room_type_id = n.room_type_id AND h.biz_date = n.biz_date
ORDER BY n.biz_date;

-- 任务表不存订单号。用退房当时记录的任务 ID 与实际房间交叉核对。
SELECT t.id, t.room_num, t.status, t.cleaner_id, t.start_time, t.finish_time,
       t.room_id = o.room_id AS same_room, t.error_desc IS NOT NULL AS reported
FROM room_order o JOIN clean_task t ON t.id = @m5_task
WHERE o.order_no = @m5_order;

-- 会员余额与流水是账号口径。仅在期初为零、无其他交易时直接与本单赠分比较。
SELECT m.points, m.total_points, SUM(pr.points) AS ledger_sum,
       SUM(CASE WHEN pr.type = 1 AND LOCATE(o.order_no, pr.remark) > 0
                THEN pr.points ELSE 0 END) AS earned_for_order
FROM room_order o
JOIN user_member m ON m.user_id = o.user_id
LEFT JOIN points_record pr ON pr.user_id = o.user_id
WHERE o.order_no = @m5_order
GROUP BY m.points, m.total_points;
