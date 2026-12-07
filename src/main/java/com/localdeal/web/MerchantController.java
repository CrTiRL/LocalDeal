package com.localdeal.web;

import com.localdeal.common.BusinessException;
import com.localdeal.domain.MerchantInfo;
import com.localdeal.limit.SlidingWindowLimit;
import com.localdeal.service.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/merchants")
public class MerchantController {
  private final MerchantCacheService cache;
  private final MerchantService merchants;

  public MerchantController(MerchantCacheService cache, MerchantService merchants) {
    this.cache = cache;
    this.merchants = merchants;
  }

  @GetMapping("/{id}")
  @SlidingWindowLimit(key = "merchant", maxRequests = 100)
  public MerchantInfo get(@PathVariable long id) {
    MerchantInfo merchant = cache.get(id);
    if (merchant == null) throw new BusinessException(HttpStatus.NOT_FOUND, "商户不存在");
    return merchant;
  }

  @PutMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void update(@PathVariable long id, @Valid @RequestBody MerchantInfo merchant) {
    merchants.update(id, merchant);
  }
}
