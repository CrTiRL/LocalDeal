package com.localdeal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.localdeal.domain.SeckillVoucher;
import org.apache.ibatis.annotations.*;

public interface SeckillVoucherMapper extends BaseMapper<SeckillVoucher> {
  @Update(
      "UPDATE seckill_voucher SET stock=stock-1, version=version+1, update_time=NOW() WHERE id=#{id} AND stock>0 AND is_deleted=0")
  int decrement(long id);

  @Update(
      "UPDATE seckill_voucher SET stock=stock+1, version=version+1, update_time=NOW() WHERE id=#{id} AND is_deleted=0")
  int increment(long id);
}
