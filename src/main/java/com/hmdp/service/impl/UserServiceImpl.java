package com.hmdp.service.impl;

import cn.hutool.Hutool;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.entity.User;
import com.hmdp.mapper.UserMapper;
import com.hmdp.service.IUserService;
import com.hmdp.utils.RegexUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.servlet.http.HttpSession;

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

    @Override
    public Result sendCode(String phone, HttpSession session) {
        //1.if this phone is an invalid phone number
        if(phone == null || !RegexUtils.isPhoneInvalid(phone)){
            return Result.fail("invalid phone");
        }
        //2.get a random number
        String code = RandomUtil.randomString(6);
        //3.set the code into session
        session.setAttribute("validateCode",code);
        log.info("phone is : {}, and validate code is :{}", phone, code);
        return Result.ok();
    }
}
