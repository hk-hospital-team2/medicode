package com.medicode.job;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 자동 작업 실행 기록의 실패 내용이 사람이 읽을 문장으로 나오는지. */
class JobMessageTest {

    @Test
    void 첫_줄에_메시지가_있으면_그대로() {
        assertEquals("열 구성이 다릅니다 (열 3개)",
            JobService.shortMessage("com.medicode.common.BusinessException: 열 구성이 다릅니다 (열 3개)\n\tat x.y(Z.java:1)"));
    }

    @Test
    void MyBatis_오류는_Cause_줄에서_원인을_꺼냄() {
        String desc = "org.springframework.dao.DataIntegrityViolationException: \n"
            + "### Error updating database.  Cause: org.mariadb.jdbc.export.MariaDbDataTruncation: (conn=97) Data too long for column 'std_code' at row 1\n"
            + "### The error may exist in com/medicode/mfds/MfdsMapper.java (best guess)";
        assertEquals("Data too long for column 'std_code' at row 1", JobService.shortMessage(desc));
    }

    @Test
    void 빈_값() {
        assertEquals("", JobService.shortMessage(null));
        assertEquals("", JobService.shortMessage("  "));
    }
}
