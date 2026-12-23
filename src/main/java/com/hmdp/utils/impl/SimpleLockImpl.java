package com.hmdp.utils.impl;

import com.hmdp.utils.ILockUtils;
import com.hmdp.utils.RedisConstants;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.Collections;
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
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT;
    static {
        UNLOCK_SCRIPT = new DefaultRedisScript<>() ;
        UNLOCK_SCRIPT.setLocation(new ClassPathResource("unlock.lua"));
        UNLOCK_SCRIPT.setResultType(Long.class);
    }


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


        String oldLockId = LOCK_ID + ":" + Thread.currentThread().getId();
        stringRedisTemplate.execute(UNLOCK_SCRIPT, Collections.singletonList(RedisConstants.SECKILL_STOCK_KEY + lockName), oldLockId);

    }
}
