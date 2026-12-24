package com.hmdp.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.SeckillVoucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.utils.ILockUtils;
import com.hmdp.utils.RedisConstants;
import com.hmdp.utils.UserHolder;
import com.hmdp.utils.WorkerUtils;
import com.hmdp.utils.impl.SimpleLockImpl;
import org.jetbrains.annotations.NotNull;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

/**
 * <p>
 * 服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder> implements IVoucherOrderService {

    @Resource
    private ISeckillVoucherService seckillVoucherService;
    @Resource
    private WorkerUtils workerUtils;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private RedissonClient redissonClient;

    @Override

    public Result flashSale(Long voucherId) {
        //1. get the voucherId
        SeckillVoucher voucherOrder = seckillVoucherService.getById(voucherId);
        //the voucher does not exist
        if (voucherOrder == null) {
            return Result.fail("invalid voucher");
        }
        //the voucher does not begin
        if (LocalDateTime.now().isBefore(voucherOrder.getBeginTime())) {
            return Result.fail("The voucher sale hasn't started yet!");
        }
        //the voucher is expired
        if (LocalDateTime.now().isAfter(voucherOrder.getEndTime())) {
            return Result.fail("The voucher is expired!");
        }
        //see if the stock is available
        if (voucherOrder.getStock() < 1) {
            return Result.fail("Sorry! :( It is out of stock!");
        }
        UserDTO user = UserHolder.getUser();

        RLock lock = redissonClient.getLock(RedisConstants.LOCK_USER_KEY+ user.getId().toString());
        try {
            boolean retrieveLockSuccess = lock.tryLock(20, 30, TimeUnit.SECONDS);
            if (!retrieveLockSuccess) {
                return Result.fail("One person can only get one voucher at the same time");
            }

            return updateStock(voucherId);


        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            lock.unlock();
        }


    }


    @NotNull
    @Transactional
    public Result updateStock(Long voucherId) {
        UserDTO user = UserHolder.getUser();
        //same user can only get the same voucher once
        Long count = query().eq("user_id", user.getId()).eq("voucher_id", voucherId).count();
        if (count > 0) {
            return Result.fail("sorry! You've got a voucher!");
        }


        //deal with the stock
        boolean updateStockFlag = seckillVoucherService.update()
                .setSql("stock = stock -1")
                .eq("voucher_id", voucherId)
                .gt("stock", 0).update();
        if (!updateStockFlag) {
            return Result.fail("Sorry! :( It is out of stock!");
        }
        //create a new order
        VoucherOrder newOrder = new VoucherOrder();
        long id = workerUtils.nextID("flashsale");
        newOrder.setId(id);
        newOrder.setVoucherId(voucherId);

        newOrder.setUserId(user.getId());
        boolean successFlag = this.save(newOrder);

        //return order Id
        if (successFlag) {
            return Result.ok(id);
        } else {
            return Result.fail("some error occurred.");
        }
    }
}
