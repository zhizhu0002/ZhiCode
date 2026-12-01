package com.termux.app.zhicode.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.termux.app.zhicode.model.SessionConfig;
import com.termux.app.zhicode.model.ToolExecutionResult;
import com.termux.app.zhicode.termux.TermuxShellExecutor;

import org.json.JSONObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public class AndroidShellToolTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void rejectsEmptyCommandWithoutRunningExecutor() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        AndroidShellTool tool = new AndroidShellTool((cmd, cwd, projectDir, timeoutMs, listener) -> {
            calls.incrementAndGet();
            return new TermuxShellExecutor.Result(0, "ok", "", false);
        }, null);

        ToolExecutionResult res = tool.execute(new SessionConfig(), new JSONObject().put("command", "   "));
        assertTrue(res.isError);
        assertEquals(0, calls.get());
        assertEquals(ZhiTool.PermissionKind.SHELL, tool.permissionKind());
        assertEquals("AndroidShell", tool.name());
    }

    @Test
    public void forwardsCommandProjectDirAndClampedTimeout() throws Exception {
        File projectDir = tempFolder.newFolder("proj");
        SessionConfig config = new SessionConfig();
        config.projectDirectory = projectDir.getAbsolutePath();

        AtomicReference<String> seenCmd = new AtomicReference<>();
        AtomicReference<String> seenCwd = new AtomicReference<>();
        AtomicReference<String> seenProject = new AtomicReference<>();
        AtomicInteger seenTimeout = new AtomicInteger();

        AndroidShellTool tool = new AndroidShellTool((cmd, cwd, project, timeoutMs, listener) -> {
            seenCmd.set(cmd);
            seenCwd.set(cwd);
            seenProject.set(project);
            seenTimeout.set(timeoutMs);
            return new TermuxShellExecutor.Result(0, "10123\n", "", false);
        }, null);

        JSONObject input = new JSONObject()
            .put("command", "id -u")
            .put("timeout_ms", 100);
        ToolExecutionResult res = tool.execute(config, input);

        assertFalse(res.isError);
        assertEquals(0, res.exitCode);
        assertTrue(res.content.contains("10123"));
        assertEquals("id -u", seenCmd.get());
        assertEquals("", seenCwd.get());
        assertEquals(projectDir.getAbsolutePath(), seenProject.get());
        assertEquals(1000, seenTimeout.get());
    }

    @Test
    public void mapsTimeoutResultToExit124AndPreservesCwd() throws Exception {
        File customCwd = tempFolder.newFolder("host-dir");
        AtomicReference<String> seenCwd = new AtomicReference<>();
        AndroidShellTool tool = new AndroidShellTool((cmd, cwd, projectDir, timeoutMs, listener) -> {
            seenCwd.set(cwd);
            return new TermuxShellExecutor.Result(143, "", "hanging", true);
        }, null);

        JSONObject input = new JSONObject()
            .put("command", "sleep 99")
            .put("cwd", customCwd.getAbsolutePath())
            .put("timeout_ms", 99_999_999);
        ToolExecutionResult res = tool.execute(new SessionConfig(), input);

        assertEquals(customCwd.getAbsolutePath(), seenCwd.get());
        assertEquals(124, res.exitCode);
        assertTrue(res.content.contains("[stderr]\nhanging"));
        assertTrue(res.content.contains("[command timed out]"));
    }
}
