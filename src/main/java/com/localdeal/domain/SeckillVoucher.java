package com.localdeal.domain;

import com.baomidou.mybatisplus.annotation.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("seckill_voucher")
public class SeckillVoucher {
  @TableId(type = IdType.INPUT)
  private Long id;

  private Long merchantId;
  private String title;
  private BigDecimal payValue;
  private BigDecimal actualValue;
  private Integer stock;
  private LocalDateTime beginTime;
  private LocalDateTime endTime;
  private Integer version;
  private LocalDateTime createTime;
  private LocalDateTime updateTime;
  @TableLogic private Integer isDeleted;
}
