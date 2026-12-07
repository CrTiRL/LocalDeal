package com.localdeal.domain;

import com.baomidou.mybatisplus.annotation.*;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("voucher_order")
public class VoucherOrder {
  @TableId(type = IdType.INPUT)
  private Long id;

  private Long userId;
  private Long voucherId;
  private Integer status;
  private LocalDateTime payTime;
  private Integer version;
  private LocalDateTime createTime;
  private LocalDateTime updateTime;
  @TableLogic private Integer isDeleted;

  public static VoucherOrder pending(OrderMessage m) {
    VoucherOrder o = new VoucherOrder();
    o.id = m.orderId();
    o.userId = m.userId();
    o.voucherId = m.voucherId();
    o.status = 0;
    o.version = 0;
    o.isDeleted = 0;
    o.createTime = LocalDateTime.now();
    o.updateTime = o.createTime;
    return o;
  }
}
