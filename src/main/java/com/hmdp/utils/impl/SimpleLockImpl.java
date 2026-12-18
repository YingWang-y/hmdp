package com.hmdp.utils.impl;

import com.hmdp.utils.ILockUtils;
import com.hmdp.utils.RedisConstants;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.concurrent.TimeUnit;

/**
 * @Description
 * @Author yying
 * @Date 2026-12-17
 */
public class SimpleLockImpl implements ILockUtils {

    private String lockName ;
    private StringRedisTemplate stringRedisTemplate;

    public SimpleLockImpl(String lockName, StringRedisTemplate stringRedisTemplate) {
        this.lockName = lockName;
        this.stringRedisTemplate = stringRedisTemplate;
    }


    @Override
    public boolean retrieveLock(long time) {

        return stringRedisTemplate.opsForValue().setIfAbsent(RedisConstants.SECKILL_STOCK_KEY + lockName, Thread.currentThread().getId() + "", time, TimeUnit.SECONDS);

    }

    @Override
    public void releaseLock() {
        stringRedisTemplate.delete(RedisConstants.SECKILL_STOCK_KEY + lockName);
    }
}
