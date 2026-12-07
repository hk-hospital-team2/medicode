package com.medicode.auth;

/** 로그인 사용자. role: MASTER(담당자) · APPROVER(승인자) · ADMIN(관리자) */
public class AppUser {
    public Long userId;
    public String loginId;
    public String passwordHash;
    public String name;
    public String role;
    public String roleLabel;

    public boolean canProcess() {
        return "MASTER".equals(role) || "ADMIN".equals(role);
    }

    public boolean canApprove() {
        return "APPROVER".equals(role) || "ADMIN".equals(role);
    }

    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }
}
