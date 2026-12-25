package lab.architecture.caching;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class WriteBehindTest extends IntegrationTestBase {
    @Autowired
    ViewCounter counter;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void resetViews() {
        jdbc.update("UPDATE product SET views = 0");
    }

    @Test
    void thousandViewsBecomeFiveUpdates() {
        IntStream.range(0, 1000).forEach(i -> counter.recordView(1 + i % 5));

        assertThat(counter.flush()).isEqualTo(5);
        assertThat(totalViews()).isEqualTo(1000);
        assertThat(counter.flush()).isZero();
    }

    @Test
    void redisLossBeforeFlushLosesViews() {
        IntStream.range(0, 100).forEach(i -> counter.recordView(1));

        redis.delete(ViewCounter.PENDING); // Redis restart không persistence, hoặc bị evict

        counter.flush();
        assertThat(totalViews()).isZero();
    }

    /** Bug có chủ đích của ViewCounter — bài E7 yêu cầu sửa. */
    @Test
    void crashBetweenDatabaseCommitAndAcknowledgeCountsTwice() {
        IntStream.range(0, 100).forEach(i -> counter.recordView(1));

        counter.applyToDatabase(counter.takeBatch()); // DB đã commit, tiến trình chết trước acknowledge()
        counter.flush();                              // tiến trình mới thấy lô dở dang, đẩy lại

        assertThat(totalViews()).isEqualTo(200);
    }

    private long totalViews() {
        return jdbc.queryForObject("SELECT sum(views) FROM product", Long.class);
    }
}
