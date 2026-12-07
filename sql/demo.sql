USE localdeal;
INSERT IGNORE INTO merchant_info(id,name,category,address,avg_price,score,open_hours)
VALUES(1,'聚惠咖啡馆','咖啡茶饮','上海市示例路88号',35.00,4.8,'08:00-22:00');
INSERT IGNORE INTO seckill_voucher(id,merchant_id,title,pay_value,actual_value,stock,begin_time,end_time)
VALUES(1,1,'聚惠双人咖啡券',19.90,60.00,100,DATE_SUB(NOW(),INTERVAL 1 DAY),DATE_ADD(NOW(),INTERVAL 7 DAY));
