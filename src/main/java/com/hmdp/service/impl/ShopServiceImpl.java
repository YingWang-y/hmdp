package com.hmdp.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.entity.Shop;
import com.hmdp.entity.User;
import com.hmdp.mapper.ShopMapper;
import com.hmdp.service.IShopService;
import com.hmdp.utils.RedisConstants;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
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

    @Override
    public Result queryShopById(Long id) {
        //try to query from redis
        String shopValue = stringRedisTemplate.opsForValue().get(RedisConstants.CACHE_SHOP_KEY + id);
        //if it exists in the redis
        if (StrUtil.isNotBlank(shopValue)) {
            return Result.ok(JSONUtil.toBean(shopValue, Shop.class));
        }
        if(shopValue !=null){
            return Result.fail("shop doesn't exist");
        }
        //if it doesn't exist in the redis, then query from database
        Shop shop = getBaseMapper().selectById(id);
        //if this record doesn't exist
        if (shop == null) {
            stringRedisTemplate.opsForValue().set(RedisConstants.CACHE_SHOP_KEY + id, "",RedisConstants.CACHE_NULL_TTL, TimeUnit.MINUTES);
            return Result.fail("This record doesn't exist");
        }
        //else set into redis
        stringRedisTemplate.opsForValue().set(RedisConstants.CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(shop),RedisConstants.CACHE_SHOP_TTL, TimeUnit.MINUTES);
        return Result.ok(shop);
    }

    @Override
    public Result updateShop(Shop shop) {
        if(shop ==null){
            return Result.fail("shop is null");
        }
        getBaseMapper().updateById(shop);
        stringRedisTemplate.expire(RedisConstants.CACHE_SHOP_KEY + shop.getId(), 2, TimeUnit.MINUTES);

        return Result.ok();
    }
}
