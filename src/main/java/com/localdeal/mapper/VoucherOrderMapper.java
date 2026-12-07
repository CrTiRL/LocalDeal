package com.localdeal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.localdeal.domain.VoucherOrder;
import org.apache.ibatis.annotations.*;

public interface VoucherOrderMapper extends BaseMapper<VoucherOrder> {
  @Select(
      "SELECT * FROM voucher_order WHERE user_id=#{userId} AND voucher_id=#{voucherId} AND is_deleted=0")
  VoucherOrder findByUserVoucher(@Param("userId") long userId, @Param("voucherId") long voucherId);

  @Update(
      "UPDATE voucher_order SET status=1,pay_time=NOW(),version=version+1,update_time=NOW() WHERE id=#{id} AND status=0 AND version=#{version} AND is_deleted=0")
  int pay(@Param("id") long id, @Param("version") int version);

  @Update(
      "UPDATE voucher_order SET status=2,version=version+1,update_time=NOW() WHERE id=#{id} AND status=0 AND version=#{version} AND is_deleted=0")
  int close(@Param("id") long id, @Param("version") int version);
}
