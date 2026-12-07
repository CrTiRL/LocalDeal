package com.localdeal.service;

import com.localdeal.common.BusinessException;
import com.localdeal.domain.*;
import com.localdeal.port.*;
import com.localdeal.redis.RedisIdGenerator;
import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class SeckillOrderService {
  private final SeckillGate gate;
  private final RedisIdGenerator ids;
  private final MessagePublisher publisher;
  private final VoucherCacheService vouchers;

  public SeckillOrderService(
      SeckillGate gate,
      RedisIdGenerator ids,
      MessagePublisher publisher,
      VoucherCacheService vouchers) {
    this.gate = gate;
    this.ids = ids;
    this.publisher = publisher;
    this.vouchers = vouchers;
  }

  public long submit(long voucherId, long userId) {
    SeckillVoucher voucher = vouchers.get(voucherId);
    LocalDateTime now = LocalDateTime.now();
    if (voucher == null
        || now.isBefore(voucher.getBeginTime())
        || !now.isBefore(voucher.getEndTime()))
      throw new BusinessException(HttpStatus.CONFLICT, "活动未开始或已结束");
    // Allocate before reserving: ID generation failure must not consume stock.
    long id = ids.nextId();
    long result = gate.reserve(voucherId, userId, id);
    if (result == 1) throw new BusinessException(HttpStatus.CONFLICT, "库存不足");
    if (result == 2) throw new BusinessException(HttpStatus.CONFLICT, "每人限购一张");
    if (result != 0) throw new IllegalStateException("Unexpected reservation result: " + result);
    try {
      publisher.order(new OrderMessage(id, userId, voucherId));
      gate.confirm(voucherId, userId, id);
    } catch (RuntimeException e) {
      // Pending journal and reservation are atomic. Recovery resends the same order ID.
      org.slf4j.LoggerFactory.getLogger(getClass())
          .error(
              "MQ acknowledgement pending: order={}, user={}, voucher={}; recovery will retry",
              id,
              userId,
              voucherId,
              e);
      throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "订单确认中，请勿重复提交，订单号：" + id);
    }
    return id;
  }
}
