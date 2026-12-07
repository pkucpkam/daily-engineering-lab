package lab.database.timeout;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

/** Chạy toàn bộ bài đo DB-15: mvn -q -DskipTests verify exec:java */
public final class TimeoutLabRunner {

    /** Chuỗi SAI: client 1s, pool chờ 30s (mặc định Hikari), DB không giới hạn — query chậm 3s (thiếu index...). */
    public static final TimeoutLab.ChainConfig WRONG =
            new TimeoutLab.ChainConfig("WRONG  client1s pool30s stmt=none", 1000, 5, 30_000, 0, 3000, 20);

    /** Chuỗi ĐÚNG: client 1s > pool 250ms + statement 700ms. Cùng query chậm 3s. */
    public static final TimeoutLab.ChainConfig RIGHT =
            new TimeoutLab.ChainConfig("RIGHT  client1s pool250ms stmt700ms", 1000, 5, 250, 700, 3000, 20);

    /** Chuỗi ĐÚNG với traffic khỏe (query 20ms): timeout không được làm hỏng request bình thường. */
    public static final TimeoutLab.ChainConfig RIGHT_HEALTHY =
            new TimeoutLab.ChainConfig("RIGHT  healthy query 20ms", 1000, 5, 250, 700, 20, 20);

    private TimeoutLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            try (Connection c = pg.getPostgresDatabase().getConnection(); Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT version()")) {
                rs.next();
                System.out.println(rs.getString(1).split(",")[0]);
            }
            System.out.println("[1] Các loại timeout:");
            for (TimeoutLab.Outcome o : TimeoutLab.timeoutKinds(pg).values()) {
                System.out.println("    " + o);
            }
            System.out.println("[2] Timeout chain (20 request cùng lúc, pool 5):");
            for (TimeoutLab.ChainConfig cfg : new TimeoutLab.ChainConfig[]{WRONG, RIGHT, RIGHT_HEALTHY}) {
                System.out.println("    " + TimeoutLab.chain(pg, cfg));
            }
        }
    }
}
