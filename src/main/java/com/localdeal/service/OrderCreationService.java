package com.localdeal.service;

import com.localdeal.domain.*;
import com.localdeal.mapper.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderCreationService {
  private final VoucherOrderMapper orders;
  private final SeckillVoucherMapper vouchers;

  public OrderCreationService(VoucherOrderMapper orders, SeckillVoucherMapper vouchers) {
    this.orders = orders;
    this.vouchers = vouchers;
  }

  @Transactional
  public VoucherOrder create(OrderMessage m) {
    VoucherOrder existing = orders.findByUserVoucher(m.userId(), m.voucherId());
    if (existing != null) return existing;
    if (vouchers.decrement(m.voucherId()) != 1)
      throw new IllegalStateException(
          "Database stock unavailable; reservation requires reconciliation");
    VoucherOrder order = VoucherOrder.pending(m);
    orders.insert(order); // Unique constraint rolls back decrement on competing delivery.
    return order;
  }
}
