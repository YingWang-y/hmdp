package com.hmdp.utils;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * @Description utils for generator id
 * @Author yying
 * @Date 2026-12-10
 */
@Component
public class WorkerUtils {
    private long id;
    // basetime line at 2026,12,1
    private long BASE_TIME_STAMP = 1796083200L;


    @Resource
    private StringRedisTemplate stringRedisTemplate;

    public long nextID(String prefix) {


        LocalDateTime now = LocalDateTime.now();

        // 1. Generate timestamp
        long currentTime = Instant.now().getEpochSecond();
        long diffTime = currentTime - BASE_TIME_STAMP;

        String format = now.format(DateTimeFormatter.ISO_DATE);
        Long increment = stringRedisTemplate.opsForValue().increment("icr:" + prefix + ":" + format);


        return diffTime << 32 | increment;

    }


}
