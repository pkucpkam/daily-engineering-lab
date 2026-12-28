package lab.database.pitr;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Dòng thời gian: 100 đơn, base backup, thêm 50 đơn, đánh dấu, DELETE quên WHERE, thêm 7 đơn mới.
 * Mỗi test khôi phục từ CÙNG một bản backup, chỉ khác điểm dừng.
 */
class PointInTimeRecoveryTest {
    private static final Duration STARTUP_WAIT = Duration.ofSeconds(40);

    /** Nằm trong target/ để sau khi chạy bạn mở ra xem được; `mvn clean` sẽ dọn. */
    static Path workspace;

    static Path backup;
    static Path archive;
    static String timeBeforeDisaster;

    @BeforeAll
    static void createDisaster() throws Exception {
        workspace = Files.createTempDirectory(
                Files.createDirectories(Path.of("target").toAbsolutePath()), "pitr-");
        Path primaryData = workspace.resolve("primary");
        backup = workspace.resolve("backup");
        archive = Files.createDirectories(workspace.resolve("archive"));

        PgInstance.start(primaryData, STARTUP_WAIT).close(); // lần đầu chỉ để initdb tạo thư mục dữ liệu
        PgInstance.appendConfig(primaryData, BackupTool.archiveConfig(archive));

        try (PgInstance primary = PgInstance.start(primaryData, STARTUP_WAIT)) {
            primary.execute("CREATE TABLE orders(id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, note text)");
            primary.execute("INSERT INTO orders(note) SELECT 'before backup' FROM generate_series(1, 100)");

            BackupTool.baseBackup(primary, primaryData, backup);

            primary.execute("INSERT INTO orders(note) SELECT 'after backup' FROM generate_series(1, 50)");
            // Ép sang file WAL mới để điểm đánh dấu nằm ở file riêng; test cuối làm mất đúng file đó.
            switchWalAndWaitForArchive(primary);
            primary.execute("SELECT pg_create_restore_point('before_disaster')");
            timeBeforeDisaster = primary.queryOne("SELECT clock_timestamp()");
            Thread.sleep(1_000);

            primary.execute("DELETE FROM orders");
            primary.execute("INSERT INTO orders(note) SELECT 'after disaster' FROM generate_series(1, 7)");
            switchWalAndWaitForArchive(primary);
        }
    }

    @Test
    void stoppingAtBackupEndLosesEverythingAfterTheBackup() throws Exception {
        assertThat(countAfterRestore("immediate", archive, Map.of("recovery_target", "immediate"))).isEqualTo(100);
    }

    @Test
    void replayingAllWalReplaysTheDisasterToo() throws Exception {
        assertThat(countAfterRestore("latest", archive, Map.of())).isEqualTo(7);
    }

    @Test
    void namedRestorePointBringsBackOrdersCreatedAfterTheBackup() throws Exception {
        assertThat(countAfterRestore("named", archive, Map.of("recovery_target_name", "before_disaster")))
                .isEqualTo(150);
    }

    @Test
    void targetTimeStopsJustBeforeTheDelete() throws Exception {
        assertThat(countAfterRestore("time", archive, Map.of("recovery_target_time", timeBeforeDisaster)))
                .isEqualTo(150);
    }

    @Test
    void oneMissingWalFileMakesTheTargetUnreachable() throws Exception {
        Path brokenArchive = workspace.resolve("archive-with-gap");
        BackupTool.copyTree(archive, brokenArchive);
        // Backup và 50 đơn sau backup vẫn còn đủ WAL; mất file chứa điểm đánh dấu.
        Path lost = walFiles(brokenArchive).get(walFiles(brokenArchive).size() - 1);
        Files.delete(lost);

        Path target = workspace.resolve("restored-gap");
        assertThatThrownBy(() -> BackupTool.restore(backup, brokenArchive, target,
                Map.of("recovery_target_name", "before_disaster"), Duration.ofSeconds(15)))
                .isInstanceOf(IOException.class);
        // PostgreSQL thà không khởi động còn hơn mở ra một DB thiếu dữ liệu mà không nói gì.
        assertThat(Files.readString(target.resolve("log/recovery.log"), StandardCharsets.ISO_8859_1))
                .contains("recovery ended before configured recovery target was reached");
    }

    private static int countAfterRestore(String name, Path archive, Map<String, String> target)
            throws IOException, SQLException {
        long startedAt = System.nanoTime();
        try (PgInstance restored = BackupTool.restore(
                backup, archive, workspace.resolve("restored-" + name), target,
                STARTUP_WAIT)) {
            int count = Integer.parseInt(restored.queryOne("SELECT count(*) FROM orders"));
            System.out.printf("RESTORE %-10s -> %3d orders, %d ms%n",
                    name, count, (System.nanoTime() - startedAt) / 1_000_000);
            return count;
        }
    }

    private static void switchWalAndWaitForArchive(PgInstance primary) throws Exception {
        String walFile = primary.queryOne("SELECT pg_walfile_name(pg_switch_wal())");
        for (int attempt = 0; attempt < 100; attempt++) {
            if (Files.exists(archive.resolve(walFile))) return;
            Thread.sleep(100);
        }
        throw new IllegalStateException("WAL chưa vào archive sau 10 giây: " + walFile);
    }

    private static List<Path> walFiles(Path directory) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(file -> file.getFileName().toString().matches("[0-9A-F]{24}")).sorted().toList();
        }
    }
}
