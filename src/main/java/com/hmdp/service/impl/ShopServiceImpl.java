package com.hmdp.service.impl;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.entity.Shop;
import com.hmdp.mapper.ShopMapper;
import com.hmdp.service.IShopService;
import com.hmdp.utils.RedisCacheUtils;
import com.hmdp.utils.RedisConstants;
import com.hmdp.utils.RedisData;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.LOCK_MAX_WAIT_MS;
import static com.hmdp.utils.RedisConstants.LOCK_RETRY_INTERVAL_MS;

/**
 * <p>
 * 服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private RedisCacheUtils redisCacheUtils;
    private static final ExecutorService CACHE_REBUILD_EXERCUTOR = Executors.newFixedThreadPool(10);

    @Override
    public Result queryShopById(Long id) {
        //1.缓存穿透 cache penetration
//        Shop shop = queryShop(id);
//        Shop shop = redisCacheUtils.query(RedisConstants.CACHE_SHOP_KEY, id, RedisConstants.CACHE_SHOP_TTL, TimeUnit.SECONDS, Shop.class, this::getById);
        //2.利用互斥锁解决缓存击穿问题use mutex lock to solve the cache stampede's problem
        //if it doesn't exist in redis, then query from database
//        Shop shop = queryShopMutex(id);
        //3.利用逻辑过期方式解决缓存击穿问题use logical cache expiration
//        Shop shop = queryShopLogicalExpiration(id);
        Shop shop = redisCacheUtils.queryWithLogicalExpiration(RedisConstants.CACHE_SHOP_KEY, id, RedisConstants.CACHE_SHOP_TTL, TimeUnit.SECONDS, Shop.class, this::getById);

        if (shop == null) {
            return Result.fail("invalid shop info!");
        }
        return Result.ok(shop);
    }

//    private RedisData getDataFromRedis(String key) {
//        String shopValue = stringRedisTemplate.opsForValue().get(key);
//
//        // record exists
//        if (StrUtil.isBlank(shopValue)) {
//            return null;
//        }
//        return JSONUtil.toBean(shopValue, RedisData.class);
//    }
//
//    private boolean isExpired(RedisData redisData) {
//
//        return redisData.getExpireTime().isBefore(LocalDateTime.now());
//    }
//
//    private Shop deserializeShop(RedisData redisData) {
//        if (null == redisData.getData()) {
//            return null;
//        }
//        JSONObject jsonObject = (JSONObject) redisData.getData();
//        return JSONUtil.toBean(jsonObject, Shop.class);
//    }

    /**
     * 逻辑过期方案-缓存击穿解决 cache stampede/cache breakdown
     *
     * @param id
     * @return
     */
//    private Shop queryShopLogicalExpiration(Long id) {
//        String lockShopKey = RedisConstants.LOCK_SHOP_KEY + id;
//        String cacheKey = RedisConstants.CACHE_SHOP_KEY + id;
//        //1.retrieve cached data from redis
//        RedisData redisData = getDataFromRedis(cacheKey);
//        if (redisData == null) {
//            return null;
//        }
//
//        Shop shop = deserializeShop(redisData);
//
//        //2.return cached data if it has not expired
//        if (!isExpired(redisData)) {
//            return shop;
//        }
//
//        //3.attempt to acquire the mutex lock
//        if (!tryLock(lockShopKey)) {
//            //if it can't get the lock then return the expired one.
//            return shop;
//        }
//
//        boolean rebuildSubmitted = false;
//        try {
//
//            //4.double-check the cache after acquiring the lock
//            RedisData lastedRedisData = getDataFromRedis(cacheKey);
//            //double check this key doesn't exist
//            if (lastedRedisData == null) {
//                return null;
//            }
//            // record exists
//            shop = deserializeShop(lastedRedisData);
//
//            //get the logical cache expiration and if it's expired, try to get the lock
////        if it exists in the redis and valid
//            if (!isExpired(lastedRedisData)) {
//                return shop;
//            }
//
//
//            //if it doesn't exist in the redis, then query from database
////            rebuild cache
//            CACHE_REBUILD_EXERCUTOR.submit(() -> {
//                try {
//                    saveShopToRedis(id);
//                } catch (RuntimeException runtimeException) {
//                    runtimeException.printStackTrace();
//                } finally {
//                    unLock(lockShopKey);
//                }
//            });
//            rebuildSubmitted = true;
//            return shop;
//        } finally {
//            if (!rebuildSubmitted) {
//                unLock(lockShopKey);
//            }
//        }
//    }

//    private void saveShopToRedis(Long id) {
//        Shop shop = getBaseMapper().selectById(id);
//        String cacheKey = RedisConstants.CACHE_SHOP_KEY + id;
//        try {
//            //stimulate complex process of service
//            Thread.sleep(300);
//        } catch (InterruptedException e) {
//            throw new RuntimeException(e);
//        }
//
//        if (shop == null) {
//            return;
//        }
//        // set into redis
//        RedisData redisData = new RedisData();
//        //It's easy to test to set 30s here
//        redisData.setExpireTime(LocalDateTime.now().plusSeconds(RedisConstants.CACHE_SHOP_TTL));
//        redisData.setData(shop);
//
//        stringRedisTemplate.opsForValue().set(cacheKey, JSONUtil.toJsonStr(redisData));
//
//    }

    /**
     * 缓存击穿解决-加锁 cache stampede/cache breakdown
     *
     * @param id
     * @return
     */
    private Shop queryShopMutex(Long id) {
        String lockShopKey = RedisConstants.LOCK_SHOP_KEY + id;
        //try to query from redis
        String cacheKey = RedisConstants.CACHE_SHOP_KEY + id;

        long startTime = System.nanoTime();

        while (true) {
            //1.retrieve cached data
            String shopValue = stringRedisTemplate.opsForValue().get(cacheKey);

            if (shopValue != null) {
                return deserializeCachedShop(shopValue);
            }
            //2.check the maximum waiting time
            if (System.nanoTime() - startTime >= TimeUnit.MILLISECONDS.toNanos(LOCK_MAX_WAIT_MS)) {
                throw new IllegalStateException("Timed out waiting for shop cache:" + id);

            }
            //3. attempt to acquire the mutex lock

            if (!tryLock(lockShopKey)) {
                waitForRetry();
                continue;
            }

            try {
                //4.double-check the cache
                shopValue = stringRedisTemplate.opsForValue().get(cacheKey);

                if (StrUtil.isNotBlank(shopValue)) {
                    return deserializeCachedShop(shopValue);
                }
                //5.rebuild the cache
                return rebuildShopCache(id, cacheKey);
            } finally {
                unLock(lockShopKey);
            }
        }


    }

    private void waitForRetry() {
        try {
            Thread.sleep(LOCK_RETRY_INTERVAL_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }


    private Shop rebuildShopCache(Long id, String cacheKey) {
        Shop shop = getBaseMapper().selectById(id);
        try {
            //mock complex process of service
            Thread.sleep(300);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
        //if this record doesn't exist
        if (shop == null) {
            //save an invalid key to solve the cache penetration issue.
            stringRedisTemplate.opsForValue().set(cacheKey, "", RedisConstants.CACHE_NULL_TTL, TimeUnit.MINUTES);
            return null;
        }
        //else set into redis
        stringRedisTemplate.opsForValue().set(cacheKey, JSONUtil.toJsonStr(shop), RedisConstants.CACHE_SHOP_TTL, TimeUnit.MINUTES);
        return shop;
    }

    private Shop deserializeCachedShop(String value) {
        if (StrUtil.isBlank(value)) {
            return null;
        }

        return JSONUtil.toBean(value, Shop.class);
    }

    /**
     *
     * @param id
     * @return
     */
    private Shop queryShop(Long id) {
        //try to query from redis
        String shopValue = stringRedisTemplate.opsForValue().get(RedisConstants.CACHE_SHOP_KEY + id);
        //if it exists in the redis
        if (StrUtil.isNotBlank(shopValue)) {
            return JSONUtil.toBean(shopValue, Shop.class);
        }
        if (shopValue != null) {
            return null;
        }

        //if it doesn't exist in the redis, then query from database
        Shop shop = getBaseMapper().selectById(id);

        //if this record doesn't exist
        if (shop == null) {
            stringRedisTemplate.opsForValue().set(RedisConstants.CACHE_SHOP_KEY + id, "", RedisConstants.CACHE_NULL_TTL, TimeUnit.MINUTES);
            return null;
        }
        //else set into redis
        stringRedisTemplate.opsForValue().set(RedisConstants.CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(shop), RedisConstants.CACHE_SHOP_TTL, TimeUnit.MINUTES);

        return shop;
    }


    private boolean tryLock(String key) {
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", 10, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag);
    }

    private boolean unLock(String key) {
        Boolean flag = stringRedisTemplate.delete(key);
        return BooleanUtil.isTrue(flag);
    }

    @Override
    public Result updateShop(Shop shop) {
        if (shop == null) {
            return Result.fail("shop is null");
        }
        getBaseMapper().updateById(shop);
        stringRedisTemplate.expire(RedisConstants.CACHE_SHOP_KEY + shop.getId(), 2, TimeUnit.MINUTES);

        return Result.ok();
    }
}
