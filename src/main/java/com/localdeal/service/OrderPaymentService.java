package com.localdeal.service;

import com.localdeal.common.BusinessException;
import com.localdeal.domain.VoucherOrder;
import com.localdeal.mapper.VoucherOrderMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderPaymentService {
  private final VoucherOrderMapper orders;

  public OrderPaymentService(VoucherOrderMapper orders) {
    this.orders = orders;
  }

  @Transactional
  public void pay(long orderId, long userId) {
    VoucherOrder order = orders.selectById(orderId);
    if (order == null || order.getUserId() != userId)
      throw new BusinessException(HttpStatus.NOT_FOUND, "订单不存在");
    if (order.getStatus() == 1) return; // Idempotent callback.
    if (order.getStatus() != 0 || orders.pay(orderId, order.getVersion()) != 1)
      throw new BusinessException(HttpStatus.CONFLICT, "订单状态已变化，支付未受理");
  }
}
