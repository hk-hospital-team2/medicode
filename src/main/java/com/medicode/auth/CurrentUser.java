package com.medicode.auth;

import com.medicode.common.BusinessException;
import com.medicode.common.PermissionDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** 로그인한 사용자 정보와 역할 확인. 서비스에서 권한을 다시 확인할 때 쓴다. */
@Component
public class CurrentUser {

    private final UserMapper users;

    public CurrentUser(UserMapper users) {
        this.users = users;
    }

    public AppUser get() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return null;
        }
        return users.findByLoginId(auth.getName());
    }

    public AppUser require() {
        AppUser u = get();
        if (u == null) {
            throw new BusinessException("로그인이 필요합니다.");
        }
        return u;
    }

    public AppUser requireProcessor() {
        AppUser u = require();
        if (!u.canProcess()) {
            throw new PermissionDeniedException("담당자·관리자만 처리할 수 있습니다.");
        }
        return u;
    }

    public AppUser requireApprover() {
        AppUser u = require();
        if (!u.canApprove()) {
            throw new PermissionDeniedException("승인자·관리자만 결재할 수 있습니다.");
        }
        return u;
    }

    public AppUser requireAdmin() {
        AppUser u = require();
        if (!u.isAdmin()) {
            throw new PermissionDeniedException("관리자만 할 수 있습니다.");
        }
        return u;
    }
}
