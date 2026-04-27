package com.example.registration.config;

import com.example.registration.entity.User;
import com.example.registration.enums.RoleEnum;
import com.example.registration.enums.UserStatus;
import com.example.registration.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        if (!userRepository.existsByUsername("admin")) {
            User admin = new User();
            admin.setUsername("admin");
            admin.setPassword(passwordEncoder.encode("admin123"));
            admin.setPhone("13800138000");
            admin.setEmail("admin@example.com");
            admin.setRealName("系统管理员");
            admin.setStatus(UserStatus.ACTIVE);

            Set<String> roles = new HashSet<>();
            roles.add(RoleEnum.ROLE_ADMIN.getCode());
            roles.add(RoleEnum.ROLE_USER.getCode());
            admin.setRoles(roles);

            userRepository.save(admin);
            log.info("管理员账号已创建: admin / admin123");
        }

        if (!userRepository.existsByUsername("user")) {
            User user = new User();
            user.setUsername("user");
            user.setPassword(passwordEncoder.encode("user123"));
            user.setPhone("13900139000");
            user.setEmail("user@example.com");
            user.setRealName("测试用户");
            user.setAge(25);
            user.setGender("男");
            user.setQualificationInfo("资格A,资格B,资格C");
            user.setStatus(UserStatus.ACTIVE);

            Set<String> roles = new HashSet<>();
            roles.add(RoleEnum.ROLE_USER.getCode());
            user.setRoles(roles);

            userRepository.save(user);
            log.info("测试用户已创建: user / user123");
        }
    }
}