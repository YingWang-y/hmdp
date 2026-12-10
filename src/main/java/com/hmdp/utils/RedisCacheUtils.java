package com.hmdp.utils;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.hmdp.entity.Shop;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * @Description Redis cache utils
 * @Author yying
 * @Date 2026-12-09
 */
@Component
public class RedisCacheUtils {

    @Resource
    private StringRedisTemplate stringRedisTemplate;
    private static final ExecutorService CACHE_REBUILD_EXERCUTOR = Executors.newFixedThreadPool(10);

    public <ID> void set(String keyPrefix, ID id, Object value, Long ttl, TimeUnit timeUnit) {
        stringRedisTemplate.opsForValue().set(keyPrefix + id, JSONUtil.toJsonStr(value), ttl, timeUnit);
    }

    public <ID> void setWithLogicalExpiration(String keyPrefix, ID id, Object value, Long ttl, TimeUnit timeUnit) {
        // set into redis
        RedisData redisData = serializeEntity(value, ttl, timeUnit);
        stringRedisTemplate.opsForValue().set(keyPrefix + id, JSONUtil.toJsonStr(redisData));
    }

    public <R, ID> R query(String keyPrefix, ID id, Long ttl, TimeUnit timeUnit, Class<R> classType, Function<ID, R> callback) {
        String cacheKey = keyPrefix + id;
        String beanValue = stringRedisTemplate.opsForValue().get(cacheKey);
        R bean = null;
        // record exists
        if (StrUtil.isBlank(beanValue)) {
            return null;
        }
        RedisData redisData = JSONUtil.toBean(beanValue, RedisData.class);

        bean = deserializeEntity(redisData, classType);
        if (bean != null) {
            return bean;
        }
        //if it doesn't exist in the redis, then query from database
        bean = callback.apply(id);

        //if this record doesn't exist
        if (bean == null) {
            this.set(cacheKey, id, "", ttl, timeUnit);
            return null;
        }
        //else set into redis
        this.set(cacheKey, id, bean, ttl, timeUnit);

        return bean;
    }

    public <R, ID> R queryWithLogicalExpiration(String keyPrefix, ID id, Long ttl, TimeUnit timeUnit, Class<R> classType, Function<ID, R> callback) {
        String lockShopKey = RedisConstants.LOCK_SHOP_KEY + id;
        String cacheKey = keyPrefix + id;
        //1.retrieve cached data from redis
        RedisData redisData = getDataFromRedis(cacheKey);
        if (redisData == null) {
            return null;
        }

        R bean = deserializeEntity(redisData, classType);

        //2.return cached data if it has not expired
        if (!isExpired(redisData)) {
            return bean;
        }

        //3.attempt to acquire the mutex lock
        if (!tryLock(lockShopKey)) {
            //if it can't get the lock then return the expired one.
            return bean;
        }

        boolean rebuildSubmitted = false;
        try {

            //4.double-check the cache after acquiring the lock
            RedisData lastedRedisData = getDataFromRedis(cacheKey);
            //double check this key doesn't exist
            if (lastedRedisData == null) {
                return null;
            }
            // record exists
            bean = deserializeEntity(lastedRedisData, classType);

            //get the logical cache expiration and if it's expired, try to get the lock
//        if it exists in the redis and valid
            if (!isExpired(lastedRedisData)) {
                return bean;
            }


            //if it doesn't exist in the redis, then query from database
//            rebuild cache
            CACHE_REBUILD_EXERCUTOR.submit(() -> {
                try {
                    saveEntityToRedis(keyPrefix, id, ttl, timeUnit, callback);
                } catch (RuntimeException runtimeException) {
                    runtimeException.printStackTrace();
                } finally {
                    unLock(lockShopKey);
                }
            });
            rebuildSubmitted = true;
            return bean;
        } finally {
            if (!rebuildSubmitted) {
                unLock(lockShopKey);
            }
        }
    }

    private <ID, R> void saveEntityToRedis(String keyPrefix, ID id, Long ttl, TimeUnit timeUnit, Function<ID, R> function) {
        R bean = function.apply(id);

        try {
            //stimulate complex process of service
            Thread.sleep(300);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }

        if (bean == null) {
            return;
        }
        // set into redis
        this.setWithLogicalExpiration(keyPrefix, id, bean, ttl, timeUnit);

    }

    private RedisData getDataFromRedis(String key) {
        String shopValue = stringRedisTemplate.opsForValue().get(key);

        // record exists
        if (StrUtil.isBlank(shopValue)) {
            return null;
        }
        return JSONUtil.toBean(shopValue, RedisData.class);
    }

    private void waitForRetry() {
        try {
            Thread.sleep(RedisConstants.LOCK_RETRY_INTERVAL_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }


    private boolean tryLock(String key) {
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", 10, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag);
    }

    private boolean unLock(String key) {
        Boolean flag = stringRedisTemplate.delete(key);
        return BooleanUtil.isTrue(flag);
    }

    private RedisData serializeEntity(Object bean, Long ttl, TimeUnit timeUnit) {

        // set into redis
        RedisData redisData = new RedisData();

        redisData.setExpireTime(LocalDateTime.now().plusSeconds(timeUnit.toSeconds(ttl)));
        redisData.setData(bean);
        return redisData;

    }


    private <R> R deserializeCachedObj(String value, Class<R> classType) {
        if (StrUtil.isBlank(value)) {
            return null;
        }

        return JSONUtil.toBean(value, classType);
    }

    private <R> R deserializeEntity(RedisData redisData, Class<R> classType) {
        if (null == redisData.getData()) {
            return null;
        }
        JSONObject jsonObject = (JSONObject) redisData.getData();
        return JSONUtil.toBean(jsonObject, classType);
    }

    public boolean isExpired(RedisData redisData) {

        return redisData.getExpireTime().isBefore(LocalDateTime.now());
    }
}
