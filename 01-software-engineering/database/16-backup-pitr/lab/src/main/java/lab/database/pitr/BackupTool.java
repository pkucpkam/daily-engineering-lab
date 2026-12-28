package lab.database.pitr;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Bản thu nhỏ của pg_basebackup, viết ra để thấy từng bước.
 * Production: dùng pg_basebackup, pgBackRest hoặc Barman, không dùng class này.
 */
public final class BackupTool {
    /** WAL lấy từ archive, còn postmaster.pid thuộc về tiến trình đang chạy, không thuộc về dữ liệu. */
    private static final Set<String> SKIPPED_FILES = Set.of("postmaster.pid", "postmaster.opts");
    private static final boolean IS_WINDOWS = System.getProperty("os.name").startsWith("Windows");

    private BackupTool() {}

    /** Cấu hình để mọi file WAL đầy được chép sang archive. */
    public static Map<String, String> archiveConfig(Path archive) {
        String command = IS_WINDOWS
                ? "copy \"%p\" \"" + archive.resolve("%f").toString().replace('/', '\\') + "\""
                : "test ! -f '" + archive + "/%f' && cp '%p' '" + archive + "/%f'";
        return Map.of("wal_level", "replica", "archive_mode", "on", "archive_command", command);
    }

    /** Chép thư mục dữ liệu trong lúc DB vẫn chạy và vẫn nhận ghi. */
    public static void baseBackup(PgInstance source, Path dataDirectory, Path target) throws SQLException, IOException {
        // start và stop phải cùng một session: PostgreSQL gắn trạng thái backup với session đó.
        try (Connection connection = source.connect(); Statement statement = connection.createStatement()) {
            statement.execute("SELECT pg_backup_start('lab', true)");
            copyTree(dataDirectory, target);
            try (ResultSet resultSet = statement.executeQuery("SELECT labelfile FROM pg_backup_stop(true)")) {
                resultSet.next();
                // backup_label báo cho recovery biết phải phát lại từ checkpoint nào.
                Files.writeString(target.resolve("backup_label"), resultSet.getString(1));
            }
        }
    }

    /** Dựng một server mới từ base backup rồi phát lại WAL tới đích. */
    public static PgInstance restore(Path backup, Path archive, Path target, Map<String, String> recoveryTarget,
                                     Duration maxWait) throws IOException {
        copyTree(backup, target);
        Files.createFile(target.resolve("recovery.signal"));
        String command = IS_WINDOWS
                ? "copy \"" + archive.resolve("%f").toString().replace('/', '\\') + "\" \"%p\""
                : "cp '" + archive + "/%f' '%p'";
        var config = new HashMap<>(recoveryTarget);
        config.put("restore_command", command);
        config.put("recovery_target_action", "promote");
        // Bản backup mang theo cả archive_command của server gốc. Không tắt thì server khôi phục
        // sẽ ghi WAL của nó đè vào archive của production.
        config.put("archive_mode", "off");
        // Log ra file để đọc được lý do khi recovery thất bại.
        config.put("logging_collector", "on");
        config.put("log_directory", "log");
        config.put("log_filename", "recovery.log");
        PgInstance.appendConfig(target, config);
        return PgInstance.start(target, maxWait);
    }

    static void copyTree(Path source, Path target) throws IOException {
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
                Files.createDirectories(target.resolve(source.relativize(directory)));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Path relative = source.relativize(file);
                boolean insideWal = relative.startsWith("pg_wal");
                if (!insideWal && !SKIPPED_FILES.contains(relative.toString()) && !isLock(relative)) {
                    Files.copy(file, target.resolve(relative), StandardCopyOption.REPLACE_EXISTING);
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException error) throws IOException {
                // DB đang chạy nên file tạm có thể biến mất giữa chừng; mọi lỗi khác phải làm backup thất bại.
                if (error instanceof NoSuchFileException) return FileVisitResult.CONTINUE;
                throw error;
            }
        });
    }

    /** File khóa của thư viện nhúng, không thuộc PostgreSQL. */
    private static boolean isLock(Path relative) {
        return relative.toString().equals("epg-lock");
    }
}
