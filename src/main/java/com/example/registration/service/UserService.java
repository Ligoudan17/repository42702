package com.example.registration.service;

import com.example.registration.common.ResultCode;
import com.example.registration.dto.LoginRequest;
import com.example.registration.dto.LoginResponse;
import com.example.registration.dto.RegisterRequest;
import com.example.registration.entity.User;
import com.example.registration.enums.RoleEnum;
import com.example.registration.enums.UserStatus;
import com.example.registration.exception.BusinessException;
import com.example.registration.repository.UserRepository;
import com.example.registration.security.JwtTokenUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenUtil jwtTokenUtil;

    @Transactional
    public User register(RegisterRequest request) {
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new BusinessException(ResultCode.USER_ALREADY_EXISTS.getCode(), "用户名已存在");
        }

        if (request.getPhone() != null && userRepository.existsByPhone(request.getPhone())) {
            throw new BusinessException(ResultCode.USER_ALREADY_EXISTS.getCode(), "手机号已被注册");
        }

        if (request.getEmail() != null && userRepository.existsByEmail(request.getEmail())) {
            throw new BusinessException(ResultCode.USER_ALREADY_EXISTS.getCode(), "邮箱已被注册");
        }

        if (request.getPhone() == null && request.getEmail() == null) {
            throw new BusinessException("手机号或邮箱至少填写一个");
        }

        User user = new User();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setPhone(request.getPhone());
        user.setEmail(request.getEmail());
        user.setRealName(request.getRealName());
        user.setGender(request.getGender());
        user.setAge(request.getAge());
        user.setStatus(UserStatus.ACTIVE);

        Set<String> roles = new HashSet<>();
        roles.add(RoleEnum.ROLE_USER.getCode());
        user.setRoles(roles);

        return userRepository.save(user);
    }

    public LoginResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        request.getUsername(),
                        request.getPassword()
                )
        );

        SecurityContextHolder.getContext().setAuthentication(authentication);
        UserDetails userDetails = (UserDetails) authentication.getPrincipal();
        String token = jwtTokenUtil.generateToken(userDetails);

        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new BusinessException(ResultCode.USER_NOT_FOUND));

        return new LoginResponse(
                token,
                "Bearer",
                user.getId(),
                user.getUsername(),
                user.getPhone(),
                user.getEmail(),
                user.getRealName(),
                user.getRoles()
        );
    }

    public User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof UserDetails) {
            String username = ((UserDetails) principal).getUsername();
            return userRepository.findByUsername(username)
                    .orElseThrow(() -> new BusinessException(ResultCode.USER_NOT_FOUND));
        }

        throw new BusinessException(ResultCode.UNAUTHORIZED);
    }

    public User findById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ResultCode.USER_NOT_FOUND));
    }

    @Transactional
    public User updateUserInfo(Long userId, User updateRequest) {
        User user = findById(userId);
        
        if (updateRequest.getRealName() != null) {
            user.setRealName(updateRequest.getRealName());
        }
        if (updateRequest.getGender() != null) {
            user.setGender(updateRequest.getGender());
        }
        if (updateRequest.getAge() != null) {
            user.setAge(updateRequest.getAge());
        }
        if (updateRequest.getAddress() != null) {
            user.setAddress(updateRequest.getAddress());
        }
        if (updateRequest.getIdCard() != null) {
            user.setIdCard(updateRequest.getIdCard());
        }
        if (updateRequest.getQualificationInfo() != null) {
            user.setQualificationInfo(updateRequest.getQualificationInfo());
        }

        return userRepository.save(user);
    }
}