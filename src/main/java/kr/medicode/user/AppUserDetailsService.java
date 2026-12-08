package kr.medicode.user;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** DB의 app_user로 로그인한다. 잠금 시간이 남아 있으면 계정을 잠근 상태로 돌려준다(MDC-001 ③). */
@Service
public class AppUserDetailsService implements UserDetailsService {

    private final UserMapper userMapper;

    public AppUserDetailsService(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public UserDetails loadUserByUsername(String loginId) {
        AppUser u = userMapper.findByLoginId(loginId)
                .orElseThrow(() -> new UsernameNotFoundException("no user"));
        boolean locked = u.lockedUntil() != null && u.lockedUntil().isAfter(LocalDateTime.now());
        return User.withUsername(u.loginId())
                .password(u.passwordHash())
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_" + u.role())))
                .disabled(!u.enabled())
                .accountLocked(locked)
                .build();
    }
}
