package com.hmdp.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @Description
 * @Author yying
 * @Date 2026-12-23
 */
@Configuration
public class RedissonConfig {

    @Bean
    public RedissonClient redissonClient(){
        Config config = new Config();
        config.useSingleServer().setAddress("redis://100.120.248.69:6379")
                .setUsername("dev")
                .setPassword("268e5073d2a384b93369310619843035c9115ef884f38eb208b72910603de59d");
                return Redisson.create(config);
    }
}
