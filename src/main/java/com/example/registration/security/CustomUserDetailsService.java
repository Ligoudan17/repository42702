package com.example.registration.security;

import com.example.registration.entity.User;
import com.example.registration.enums.UserStatus;
import com.example.registration.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        User user = userRepository.findByUsername(username)
                .orElseGet(() -> userRepository.findByPhone(username)
                        .orElseGet(() -> userRepository.findByEmail(username)
                                .orElseThrow(() -> new UsernameNotFoundException("用户不存在: " + username))));

        if (user.getStatus() == UserStatus.DISABLED) {
            throw new RuntimeException("账号已被禁用");
        }

        return new org.springframework.security.core.userdetails.User(
                user.getUsername(),
                user.getPassword(),
                user.getRoles().stream()
                        .map(SimpleGrantedAuthority::new)
                        .collect(Collectors.toList())
        );
    }

    @Transactional(readOnly = true)
    public User loadUserEntityByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseGet(() -> userRepository.findByPhone(username)
                        .orElseGet(() -> userRepository.findByEmail(username)
                                .orElseThrow(() -> new UsernameNotFoundException("用户不存在: " + username))));
    }
}