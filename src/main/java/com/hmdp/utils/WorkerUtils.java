package com.hmdp.utils;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.StrUtil;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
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
        long currentTime = now.getSecond();
        long diffTime = currentTime - BASE_TIME_STAMP;

        String format = now.format(DateTimeFormatter.ISO_DATE);
        Long increment = stringRedisTemplate.opsForValue().increment("icr:" + prefix + ":" + format);


        return diffTime << 32 | increment;

    }


}
