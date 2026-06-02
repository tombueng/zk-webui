package io.zkwebui.web;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ExportFileNameTest {

    @Test
    void rootBecomesRoot() {
        assertEquals("zk-export-root.txt", ImportExportController.exportFileName("/"));
        assertEquals("zk-export-root.txt", ImportExportController.exportFileName(""));
    }

    @Test
    void nestedPathIsSlugified() {
        assertEquals("zk-export-services-payments.txt", ImportExportController.exportFileName("/services/payments"));
        assertEquals("zk-export-appconfig-dev-app1.txt", ImportExportController.exportFileName("/appconfig/dev/app1"));
    }
}
