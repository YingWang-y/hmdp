package com.hmdp.utils.impl;

import com.hmdp.utils.ILockUtils;
import com.hmdp.utils.RedisConstants;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * @Description
 * @Author yying
 * @Date 2026-12-17
 */
public class SimpleLockImpl implements ILockUtils {

    private String lockName;
    private StringRedisTemplate stringRedisTemplate;

    private static final String LOCK_ID = cn.hutool.core.lang.UUID.randomUUID().toString(true);

    public SimpleLockImpl(String lockName, StringRedisTemplate stringRedisTemplate) {
        this.lockName = lockName;
        this.stringRedisTemplate = stringRedisTemplate;
    }


    @Override
    public boolean retrieveLock(long time) {

        long threadId = Thread.currentThread().getId();
        String lockId = LOCK_ID + ":" + threadId;
        return stringRedisTemplate.opsForValue().setIfAbsent(RedisConstants.SECKILL_STOCK_KEY + lockName, lockId, time, TimeUnit.SECONDS);

    }

    @Override
    public void releaseLock() {

        String lockId = stringRedisTemplate.opsForValue().get(RedisConstants.SECKILL_STOCK_KEY + lockName);

        long threadId = Thread.currentThread().getId();
        String oldLockId = LOCK_ID + ":" + threadId;
        //solve the issue of  del the lock by mistake
        if (oldLockId.equals(lockId)) {
            stringRedisTemplate.delete(RedisConstants.SECKILL_STOCK_KEY + lockName);
        }
    }
}
