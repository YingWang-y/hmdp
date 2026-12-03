package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.LoginFormDTO;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.User;
import com.hmdp.mapper.UserMapper;
import com.hmdp.service.IUserService;
import com.hmdp.utils.RegexUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.servlet.http.HttpSession;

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

    @Override
    public Result sendCode(String phone, HttpSession session) {
        //1.if this phone is an invalid phone number
        if (phone == null || !RegexUtils.isPhoneInvalid(phone)) {
            return Result.fail("invalid phone");
        }
        //2.get a random number
        String code = RandomUtil.randomString(6);
        //3.send this code to phone
        //send code API
        //4.set the code into session
        session.setAttribute("validateCode", code);
        log.info("phone is : {}, and validate code is :{}", phone, code);
        return Result.ok();
    }

    @Override
    public Result loginWithCode(LoginFormDTO loginForm, HttpSession session) {
        String phone = loginForm.getPhone();
        String code = loginForm.getCode();
        //1.verify phone
        if (phone == null || !RegexUtils.isPhoneInvalid(phone)) {
            return Result.fail("invalid phone");
        }
        //2.verify code
        Object validateCode = session.getAttribute("validateCode");
        if (validateCode == null || !((String) validateCode).toString().equals(code)) {
            return Result.fail("invalid code");
        }

        //3. if this user doesn't exist, create
        User user = query().eq("phone", phone).one();
        if (user == null) {
            user = createUserWithPhone(phone);

        }
        //4. remove this validate code
        session.removeAttribute("validateCode");
        //5. set this user to session
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);
        session.setAttribute("user", userDTO);
        log.info("login successfully with phone : {}, and code is :{}", phone, code);
        return Result.ok();
    }

    private User createUserWithPhone(String phone) {
        User user = new User();
        user.setPhone(phone);
        user.setNickName(USER_NICK_NAME_PREFIX + RandomUtil.randomString(4));
        save(user);
        return user;
    }
}
