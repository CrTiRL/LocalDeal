package com.localdeal.service;

import com.localdeal.domain.VoucherOrder;
import com.localdeal.mapper.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderTimeoutService {
  private final VoucherOrderMapper orders;
  private final SeckillVoucherMapper vouchers;

  public OrderTimeoutService(VoucherOrderMapper orders, SeckillVoucherMapper vouchers) {
    this.orders = orders;
    this.vouchers = vouchers;
  }

  @Transactional
  public VoucherOrder close(long id) {
    VoucherOrder order = orders.selectById(id);
    if (order == null)
      throw new IllegalStateException("Order not yet visible; retry timeout delivery");
    if (order.getStatus() == 1) return null;
    if (order.getStatus() == 2) return order; // Redelivery repairs Redis after a previous failure.
    if (orders.close(id, order.getVersion()) != 1)
      throw new IllegalStateException("Concurrent order transition; retry with fresh version");
    if (vouchers.increment(order.getVoucherId()) != 1)
      throw new IllegalStateException("Voucher refund failed");
    return order;
  }
}
