package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

/**
 * Boots real PostgreSQL via EmbeddedPostgres and inspects page header, ctid updates,
 * HOT updates vs fillfactor, and TOAST storage.
 */
public final class StorageLabRunner {

    private StorageLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== DB-01: PostgreSQL Storage, 8KB Page Layout & TOAST Lab ===");
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start();
             Connection conn = pg.getPostgresDatabase().getConnection()) {

            try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery("SELECT version(), current_setting('block_size')")) {
                rs.next();
                System.out.println("Engine: " + rs.getString(1));
                System.out.println("Configured heap block_size: " + rs.getString(2) + " bytes\n");
            }

            StoragePageLab.ensurePageInspectExtension(conn);

            // [1] Before UPDATE
            List<StoragePageLab.HeapItemView> before = StoragePageLab.inspectUpdateTupleVersions(conn, false);
            System.out.println("[1a] pageinspect heap_page_items BEFORE UPDATE (after 1 INSERT):");
            before.forEach(item -> System.out.println("  " + item));

            // [1b] After UPDATE
            List<StoragePageLab.HeapItemView> after = StoragePageLab.inspectUpdateTupleVersions(conn, true);
            System.out.println("[1b] pageinspect heap_page_items AFTER UPDATE (notice old tuple xmax + ctid -> (0,2)!):");
            after.forEach(item -> System.out.println("  " + item));
            System.out.println();

            // [2] fillfactor=100 vs fillfactor=70 HOT update ratio
            StoragePageLab.HotUpdateComparison hot = StoragePageLab.compareFillfactorHotUpdates(conn);
            System.out.println("[2] HOT Update Impact (125 non-indexed column updates [25% per page]):");
            System.out.printf("  fillfactor=100 -> HOT=%d | non-HOT(new page + index write)=%d%n",
                    hot.fullPageHotUpdates(), hot.fullPageNonHotUpdates());
            System.out.printf("  fillfactor=70  -> HOT=%d | non-HOT(new page + index write)=%d%n%n",
                    hot.fillfactor70HotUpdates(), hot.fillfactor70NonHotUpdates());

            // [3] TOAST large payload
            StoragePageLab.ToastInspectionResult toast = StoragePageLab.inspectToastBehavior(conn);
            System.out.println("[3] TOAST Storage for 38KB+ uncompressible-ish text row:");
            System.out.printf("  payloadChars=%,d | mainHeapBytes=%,d | toastBytes=%,d | toastRel=%s%n",
                    toast.payloadChars(), toast.mainHeapBytes(), toast.toastTableBytes(), toast.toastRelName());
        }
    }
}
