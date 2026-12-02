package kr.medicode.user;

import java.time.LocalDateTime;

/** app_user 한 행. role: STAFF(담당자), APPROVER(승인자), ADMIN(관리자) */
public record AppUser(
        Long userId,
        String loginId,
        String displayName,
        String passwordHash,
        String role,
        boolean enabled,
        int failedCount,
        LocalDateTime lockedUntil) {
}
