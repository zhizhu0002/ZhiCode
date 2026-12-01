package com.termux.app.zhicode.termux;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.zhizhu.zhicode.ContainerPaths;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

public class TermuxHostShellTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void resolvesDefaultRelativeAndContainerMappedWorkingDirectories() throws Exception {
        File project = tempFolder.newFolder("proj");
        File sub = new File(project, "sub");
        assertTrue(sub.mkdirs());
        File fallback = tempFolder.newFolder("fallback");
        File rootfs = tempFolder.newFolder("rootfs");
        File guestSub = new File(rootfs, "root/app");
        assertTrue(guestSub.mkdirs());

        assertEquals(project, TermuxShellExecutor.resolveHostWorkingDir(
            "", project.getAbsolutePath(), fallback, path -> new File(rootfs, path.substring(1))));
        assertEquals(fallback, TermuxShellExecutor.resolveHostWorkingDir(
            "", new File(tempFolder.getRoot(), "missing").getAbsolutePath(), fallback,
            path -> new File(rootfs, path.substring(1))));
        assertEquals(sub, TermuxShellExecutor.resolveHostWorkingDir(
            "sub", project.getAbsolutePath(), fallback, path -> new File(rootfs, path.substring(1))));
        assertEquals(guestSub, TermuxShellExecutor.resolveHostWorkingDir(
            "/root/app", project.getAbsolutePath(), fallback, path -> new File(rootfs, path.substring(1))));

        try {
            TermuxShellExecutor.resolveHostWorkingDir(
                "/definitely-missing-host-path", project.getAbsolutePath(), fallback,
                path -> ContainerPaths.guestToHost(path));
            fail("Missing explicit cwd should fail");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("does not exist"));
        }
    }

    @Test
    public void hostEnvironmentSetsWritableTmpdirAndStripsContainerLdLibraryPath() throws Exception {
        File tmpDir = tempFolder.newFolder("tmp");
        File homeDir = tempFolder.newFolder("home");
        Map<String, String> env = new HashMap<>();
        env.put("ANDROID_DATA", "/data");
        env.put("LD_LIBRARY_PATH", "/data/user/0/com.zhizhu.code/files/ubuntu/usr/lib");

        TermuxShellExecutor.configureHostEnvironment(env, tmpDir, homeDir);

        assertEquals("/data", env.get("ANDROID_DATA"));
        assertFalse(env.containsKey("LD_LIBRARY_PATH"));
        assertEquals(tmpDir.getAbsolutePath(), env.get("TMPDIR"));
        assertEquals(homeDir.getAbsolutePath(), env.get("HOME"));
        assertTrue(env.get("PATH").contains("/system/bin"));
        assertEquals("1", env.get("ZHICODE_HOST_SHELL"));
    }
}
