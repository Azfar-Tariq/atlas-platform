package com.saas.starter.security;

import java.time.LocalDateTime;
import com.saas.starter.domain.User;
import com.saas.starter.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with email: " + email));

        if (user.getStatus() != User.UserStatus.ACTIVE) throw new UsernameNotFoundException("Account unavailable");
        return UserPrincipal.create(user);
    }

    @Transactional
    public UserDetails loadSessionUser(Long sessionId, Long id) {
        User user = userRepository.activeSessionUser(sessionId, id, LocalDateTime.now())
                .orElseThrow(() -> new UsernameNotFoundException("User not found with id: " + id));

        return UserPrincipal.create(user);
    }
}
