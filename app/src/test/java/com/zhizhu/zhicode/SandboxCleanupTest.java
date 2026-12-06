package com.zhizhu.zhicode;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import top.niunaijun.blackbox.utils.FileUtils;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.LinkOption;

import static org.junit.Assert.*;

public class SandboxCleanupTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    @Test public void failedDeletionCanBeRetriedWithoutFollowingLinks() throws Exception {
        File root = tmp.newFolder("data");
        File outside = tmp.newFolder("outside");
        File kept = new File(outside, "keep");
        assertTrue(kept.createNewFile());
        File link = new File(root, "link");
        Files.createSymbolicLink(link.toPath(), outside.toPath());
        FileUtils.DirectoryEntry inspect = file -> Files.isDirectory(file.toPath(), LinkOption.NOFOLLOW_LINKS) ? FileUtils.EntryType.DIRECTORY
                : Files.exists(file.toPath(), LinkOption.NOFOLLOW_LINKS) ? FileUtils.EntryType.FILE : FileUtils.EntryType.MISSING;
        File denied = new File(link.getPath()) {
            @Override public boolean delete() { return false; }
        };
        assertFalse(FileUtils.deleteTreeChecked(denied, inspect));
        assertTrue(Files.isSymbolicLink(link.toPath()));
        assertTrue(FileUtils.deleteTreeChecked(root, inspect));
        assertTrue(FileUtils.deleteTreeChecked(root, inspect));
        assertTrue(kept.isFile());
    }
}
