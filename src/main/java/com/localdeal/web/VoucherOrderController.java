package com.localdeal.web;

import static com.localdeal.limit.SlidingWindowLimit.Dimension.*;

import com.localdeal.common.BusinessException;
import com.localdeal.domain.VoucherOrder;
import com.localdeal.limit.SlidingWindowLimit;
import com.localdeal.mapper.VoucherOrderMapper;
import com.localdeal.service.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
public class VoucherOrderController {
  private final SeckillOrderService seckill;
  private final OrderPaymentService payments;
  private final VoucherOrderMapper orders;

  public VoucherOrderController(
      SeckillOrderService seckill, OrderPaymentService payments, VoucherOrderMapper orders) {
    this.seckill = seckill;
    this.payments = payments;
    this.orders = orders;
  }

  @PostMapping("/seckill/{voucherId}")
  @ResponseStatus(org.springframework.http.HttpStatus.ACCEPTED)
  @SlidingWindowLimit(
      key = "seckill",
      maxRequests = 50,
      dimensions = {GLOBAL, IP, USER})
  public Map<String, Long> submit(@PathVariable long voucherId, HttpServletRequest request) {
    if (voucherId <= 0) throw new IllegalArgumentException("Invalid voucher ID");
    return Map.of("orderId", seckill.submit(voucherId, RequestIdentity.user(request)));
  }

  @PostMapping("/{orderId}/pay")
  public Map<String, String> pay(@PathVariable long orderId, HttpServletRequest request) {
    payments.pay(orderId, RequestIdentity.user(request));
    return Map.of("status", "PAID");
  }

  @GetMapping("/{orderId}")
  @SlidingWindowLimit(
      key = "order-query",
      maxRequests = 30,
      dimensions = {USER})
  public VoucherOrder get(@PathVariable long orderId, HttpServletRequest request) {
    long userId = RequestIdentity.user(request);
    VoucherOrder order = orders.selectById(orderId);
    if (order == null || order.getUserId() != userId)
      throw new BusinessException(org.springframework.http.HttpStatus.NOT_FOUND, "订单不存在或正在创建");
    return order;
  }
}
