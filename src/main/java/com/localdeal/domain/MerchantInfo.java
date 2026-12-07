package com.localdeal.domain;

import com.baomidou.mybatisplus.annotation.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("merchant_info")
public class MerchantInfo {
  @TableId(type = IdType.INPUT)
  private Long id;

  @NotBlank
  @Size(max = 120)
  private String name;

  @NotBlank
  @Size(max = 60)
  private String category;

  @NotBlank
  @Size(max = 255)
  private String address;

  @NotNull
  @DecimalMin("0")
  private BigDecimal avgPrice;

  @NotNull
  @DecimalMin("0")
  @DecimalMax("5")
  private BigDecimal score;

  @NotBlank
  @Size(max = 100)
  private String openHours;

  private LocalDateTime createTime;
  private LocalDateTime updateTime;
  @TableLogic private Integer isDeleted;
}
