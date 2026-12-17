package com.tcm.mini.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tcm.mini.entity.User;
import com.tcm.mini.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class BeanConfig {

    private static final String ADMIN_PHONE = "13800000000";
    private static final String ADMIN_PASSWORD = "admin123";

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CommandLineRunner initAdmin(UserMapper userMapper, PasswordEncoder passwordEncoder) {
        return args -> {
            Long count = userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getPhone, ADMIN_PHONE));
            if (count != null && count > 0) {
                return;
            }
            User admin = new User();
            admin.setPhone(ADMIN_PHONE);
            admin.setPasswordHash(passwordEncoder.encode(ADMIN_PASSWORD));
            admin.setNickname("管理员");
            admin.setRole("ADMIN");
            admin.setStatus(1);
            userMapper.insert(admin);
            log.info("已初始化管理员账号: {} / {}", ADMIN_PHONE, ADMIN_PASSWORD);
        };
    }
}
