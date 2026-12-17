package com.tcm.mini.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tcm.mini.common.JwtUtil;
import com.tcm.mini.common.UserContext;
import com.tcm.mini.dto.LoginDTO;
import com.tcm.mini.dto.LoginVO;
import com.tcm.mini.dto.RegisterDTO;
import com.tcm.mini.entity.User;
import com.tcm.mini.exception.BusinessException;
import com.tcm.mini.mapper.UserMapper;
import com.tcm.mini.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    @Override
    public LoginVO register(RegisterDTO dto) {
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getPhone, dto.getPhone()));
        if (exists != null && exists > 0) {
            throw new BusinessException(409, "手机号已注册");
        }
        User user = new User();
        user.setPhone(dto.getPhone());
        user.setPasswordHash(passwordEncoder.encode(dto.getPassword()));
        user.setNickname(dto.getNickname() == null || dto.getNickname().isBlank()
                ? "用户" + dto.getPhone().substring(7) : dto.getNickname());
        user.setRole("CUSTOMER");
        user.setStatus(1);
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            // 并发注册同一手机号时，selectCount 都为空，由 uk_phone 唯一索引兜底
            throw new BusinessException(409, "手机号已注册");
        }
        return buildLoginVO(user);
    }

    @Override
    public LoginVO login(LoginDTO dto) {
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getPhone, dto.getPhone()));
        if (user == null || !passwordEncoder.matches(dto.getPassword(), user.getPasswordHash())) {
            throw new BusinessException(400, "手机号或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException(403, "账号已被禁用");
        }
        return buildLoginVO(user);
    }

    @Override
    public User currentUser() {
        User user = userMapper.selectById(UserContext.userId());
        if (user == null) {
            throw new BusinessException(401, "用户不存在");
        }
        return user;
    }

    private LoginVO buildLoginVO(User user) {
        String token = jwtUtil.generateToken(user.getId(), user.getPhone(), user.getRole());
        return new LoginVO(token, user.getId(), user.getPhone(), user.getNickname(), user.getRole());
    }
}
