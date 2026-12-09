package com.hmdp.service.impl;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.entity.Shop;
import com.hmdp.entity.User;
import com.hmdp.mapper.ShopMapper;
import com.hmdp.service.IShopService;
import com.hmdp.utils.RedisConstants;
import com.hmdp.utils.RedisData;
import io.netty.util.internal.StringUtil;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.time.temporal.TemporalUnit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    private static final ExecutorService CACHE_REBUILD_EXERCUTOR = Executors.newFixedThreadPool(10);

    @Override
    public Result queryShopById(Long id) {
        //1.缓存穿透 cache penetration
//        Shop shop = queryShop(id);
        //2.利用互斥锁解决缓存击穿问题use mutex lock to solve the cache stampede's problem
        //if it doesn't exist in redis, then query from database
//        Shop shop = queryShopMutex(id);
        //3.利用逻辑过期方式解决缓存击穿问题use logical cache expiration
        Shop shop = queryShopLogicalExpiration(id);
        if (shop == null) {
            return Result.fail("invalid shop info!");
        }
        return Result.ok(shop);
    }

    /**
     * 逻辑过期方案-缓存击穿解决 cache stampede/cache breakdown
     *
     * @param id
     * @return
     */
    private Shop queryShopLogicalExpiration(Long id) {
        //try to query from redis
        String shopValue = stringRedisTemplate.opsForValue().get(RedisConstants.CACHE_SHOP_KEY + id);
        Shop shop = null;
        // record exists
        if (StrUtil.isBlank(shopValue)) {
            return null;
        }

        RedisData bean = JSONUtil.toBean(shopValue, RedisData.class);
        LocalDateTime expireTime = bean.getExpireTime();
        JSONObject jsonObject = (JSONObject) bean.getData();
        shop = JSONUtil.toBean(jsonObject, Shop.class);

        //get the logical cache expiration and if it's expired, try to get the lock
//        if it exists in the redis and valid
        if (expireTime.isAfter(LocalDateTime.now())) {
            return shop;
        }

        String lockShopKey = RedisConstants.LOCK_SHOP_KEY + id;

        boolean lockFlag = tryLock(lockShopKey);
        if (!lockFlag) {
            //if it can't get the lock then return the expired one.
            return shop;
        }

        //double check this key doesn't exist
        shopValue = stringRedisTemplate.opsForValue().get(RedisConstants.CACHE_SHOP_KEY + id);
        if (StrUtil.isBlank(shopValue)) {
            return null;
        }

        bean = JSONUtil.toBean(shopValue, RedisData.class);
        expireTime = bean.getExpireTime();
        jsonObject = (JSONObject) bean.getData();
        shop = JSONUtil.toBean(jsonObject, Shop.class);
        //get the logical cache expiration and if it's expired, try to get the lock
//        if it exists in the redis and valid
        if (expireTime.isAfter(LocalDateTime.now())) {
            return shop;
        }


        //if it doesn't exist in the redis, then query from database
//            rebuild cache
        CACHE_REBUILD_EXERCUTOR.submit(() -> {
            try {
                save2Redis(id);
            } catch (RuntimeException runtimeException) {
                runtimeException.printStackTrace();
            } finally {
                unLock(lockShopKey);
            }
        });

        return shop;
    }

    private Shop save2Redis(Long id) {
        Shop shop = getBaseMapper().selectById(id);
        try {
            //stimulate complex process of service
            Thread.sleep(300);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }

        if (shop == null) {
            return null;
        }
        //else set into redis
        RedisData redisData = new RedisData();
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(30));
        redisData.setData(shop);
        stringRedisTemplate.opsForValue().set(RedisConstants.CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(redisData));
        return shop;
    }

    /**
     * 缓存击穿解决-加锁 cache stampede/cache breakdown
     *
     * @param id
     * @return
     */
    private Shop queryShopMutex(Long id) {
        //try to query from redis
        String shopValue = stringRedisTemplate.opsForValue().get(RedisConstants.CACHE_SHOP_KEY + id);
        //if it exists in the redis
        if (StrUtil.isNotBlank(shopValue)) {
            return JSONUtil.toBean(shopValue, Shop.class);
        }
        if (shopValue != null) {
            return null;
        }
        Shop shop = null;
        String lockShopKey = RedisConstants.LOCK_SHOP_KEY + id;

        boolean lockFlag = tryLock(lockShopKey);
        if (!lockFlag) {
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            return queryShopMutex(id);
        }
        try {

            //double check this key doesn't exist
            shopValue = stringRedisTemplate.opsForValue().get(RedisConstants.CACHE_SHOP_KEY + id);

            if (StrUtil.isNotBlank(shopValue)) {
                return JSONUtil.toBean(shopValue, Shop.class);
            }
            if (shopValue != null) {
                return null;
            }
            //if it doesn't exist in the redis, then query from database
            shop = getBaseMapper().selectById(id);
            try {
                //mock complex process of service
                Thread.sleep(300);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            //if this record doesn't exist
            if (shop == null) {
                //save an invalid key to solve the cache penetration issue.
                stringRedisTemplate.opsForValue().set(RedisConstants.CACHE_SHOP_KEY + id, "", RedisConstants.CACHE_NULL_TTL, TimeUnit.MINUTES);
                return null;
            }
            //else set into redis
            stringRedisTemplate.opsForValue().set(RedisConstants.CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(shop), RedisConstants.CACHE_SHOP_TTL, TimeUnit.MINUTES);
        } catch (RuntimeException runtimeException) {
            runtimeException.printStackTrace();
        } finally {
            unLock(lockShopKey);
        }
        return shop;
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
