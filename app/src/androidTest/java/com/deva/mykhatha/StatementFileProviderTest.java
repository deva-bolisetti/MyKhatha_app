package com.deva.mykhatha;

import android.content.Context;
import android.net.Uri;

import androidx.core.content.FileProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileWriter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Guards the FileProvider configuration: only generated statements may be
 * shared, so a file inside cache/statements must resolve and anything else in
 * the cache must not.
 */
@RunWith(AndroidJUnit4.class)
public class StatementFileProviderTest {

    private final Context context =
            InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final String authority = "com.deva.mykhatha.fileprovider";

    @After
    public void cleanUp() {
        File statementsDir = new File(context.getCacheDir(), "statements");
        File[] files = statementsDir.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.getName().startsWith("Statement_TestOnly")) {
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                }
            }
        }
    }

    @Test
    public void statementInCacheDirectoryIsShareable() throws Exception {
        File statementsDir = new File(context.getCacheDir(), "statements");
        assertTrue(statementsDir.exists() || statementsDir.mkdirs());
        File pdf = new File(statementsDir, "Statement_TestOnly.pdf");
        try (FileWriter writer = new FileWriter(pdf)) {
            writer.write("test");
        }

        Uri uri = FileProvider.getUriForFile(context, authority, pdf);

        assertEquals(authority, uri.getAuthority());
        assertTrue(pdf.exists());
    }

    @Test
    public void arbitraryCacheFileIsNotShareable() throws Exception {
        File outside = new File(context.getCacheDir(), "not_a_statement.txt");
        try (FileWriter writer = new FileWriter(outside)) {
            writer.write("test");
        }

        assertThrows(IllegalArgumentException.class,
                () -> FileProvider.getUriForFile(context, authority, outside));

        //noinspection ResultOfMethodCallIgnored
        outside.delete();
    }
}
