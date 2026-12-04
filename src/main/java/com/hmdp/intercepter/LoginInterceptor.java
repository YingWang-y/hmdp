package com.hmdp.intercepter;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.hmdp.dto.UserDTO;
import com.hmdp.utils.RedisConstants;
import com.hmdp.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * @Description
 * @Author yying
 * @Date 2026-12-03
 */
@Slf4j
public class LoginInterceptor implements HandlerInterceptor {

    private StringRedisTemplate stringRedisTemplate;

    public LoginInterceptor(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        //1.get header token
        String token = request.getHeader("authorization");
        //2. if the token is not empty, then get the user from redis and then put into ThreadLocal
        if (!StrUtil.isEmpty(token)) {
            String key = RedisConstants.LOGIN_USER_KEY + token;
            Map<Object, Object> userData = stringRedisTemplate.opsForHash().entries(key);
            if (userData != null && !userData.isEmpty()) {
                UserDTO bean = BeanUtil.toBean(userData, UserDTO.class);
                UserHolder.saveUser(bean);
                //extend extra time for the token expire_date
                stringRedisTemplate.expire(key, RedisConstants.LOGIN_USER_TTL, TimeUnit.SECONDS);
                return true;
            }
        }
        response.setStatus(401);
        return false;


    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) throws Exception {
        UserDTO user = UserHolder.getUser();
        if (user != null) {
            UserHolder.removeUser();
        }

    }
}
