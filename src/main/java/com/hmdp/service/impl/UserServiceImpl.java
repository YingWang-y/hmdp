package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.lang.UUID;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.LoginFormDTO;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.User;
import com.hmdp.mapper.UserMapper;
import com.hmdp.service.IUserService;
import com.hmdp.utils.RedisConstants;
import com.hmdp.utils.RegexUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.servlet.http.HttpSession;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.SystemConstants.USER_NICK_NAME_PREFIX;

/**
 * <p>
 * 服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Slf4j
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public Result sendCode(String phone) {
        //1.if this phone is an invalid phone number
        if (phone == null || !RegexUtils.isPhoneInvalid(phone)) {
            return Result.fail("invalid phone");
        }
        //2.get a random number
        String code = RandomUtil.randomString(6);
        //3.send this code to phone
        //send code API
        //4.set the code into session

        stringRedisTemplate.opsForValue().set(RedisConstants.LOGIN_CODE_KEY+ phone,code, RedisConstants.LOGIN_CODE_TTL, TimeUnit.MINUTES);
        log.info("phone is : {}, and validate code is :{}", phone, code);
        return Result.ok();
    }

    @Override
    public Result loginWithCode(LoginFormDTO loginForm) {
        String phone = loginForm.getPhone();
        String code = loginForm.getCode();
        //1.verify phone
        if (phone == null || !RegexUtils.isPhoneInvalid(phone)) {
            return Result.fail("invalid phone");
        }
        //2.verify code
        String validateCode = stringRedisTemplate.opsForValue().get(RedisConstants.LOGIN_CODE_KEY+ phone);
        if (validateCode == null || ! validateCode.equals(code)) {
            return Result.fail("invalid code");
        }

        //3. if this user doesn't exist, create
        User user = query().eq("phone", phone).one();
        if (user == null) {
            user = createUserWithPhone(phone);

        }

        //4. set this user to redis-session
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);

        String token = UUID.randomUUID().toString();
        String key = RedisConstants.LOGIN_USER_KEY + token;
        Map<String,Object> targetMap =  BeanUtil.beanToMap(userDTO,
                new HashMap<>(),
                CopyOptions.create().setIgnoreNullValue(true)
                .setFieldValueEditor((fieldName,fieldValue)->fieldValue.toString()));

        stringRedisTemplate.opsForHash().putAll(key, targetMap);
        stringRedisTemplate.expire(key, RedisConstants.LOGIN_USER_TTL, TimeUnit.SECONDS);
        log.info("login successfully with phone : {}, and code is :{}", phone, code);
        return Result.ok(token);
    }

    private User createUserWithPhone(String phone) {
        User user = new User();
        user.setPhone(phone);
        user.setNickName(USER_NICK_NAME_PREFIX + RandomUtil.randomString(4));
        save(user);
        return user;
    }
}
