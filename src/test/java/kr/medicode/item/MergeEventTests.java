package kr.medicode.item;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;

/**
 * 공고 병합 뒤 자동 재점검(MDC-020 적재 뒤 자동, T-07). 병합이 끝나면 ItemsMergedEvent 를 내고,
 * 커밋 뒤 LinkAutoListener(순서 1, 자동 연결) → CheckListener(순서 2, 재점검 LOAD)가 받는다.
 * 리스너가 실제로 도는 것은 커밋이 있어야 해서 시험용 앱(bootTestRun)에서 판을 먼저 올리고 공고를 병합해 확인했다.
 */
@MedicodeTest
@Transactional
@RecordApplicationEvents
@WithMockUser(username = "staff1", roles = "STAFF")
class MergeEventTests {

    @Autowired
    DataSource dataSource;

    @Autowired
    BidMergeService merge;

    @Autowired
    ApplicationEvents events;

    @Test
    void mergePublishesEventForAutoLinkAndRecheck() {
        DatabasePopulatorUtils.execute(
                new ResourceDatabasePopulator(new ClassPathResource("db/seed/R__local_demo_flow.sql")), dataSource);
        BidMergeResult r = merge.merge(2023);
        assertThat(events.stream(ItemsMergedEvent.class)).singleElement().satisfies(e -> {
            assertThat(e.year()).isEqualTo(2023);
            assertThat(e.total()).isEqualTo(r.total()).isPositive();
            assertThat(e.inserted() + e.updated()).isEqualTo(r.total());
        });
    }
}
