package com.termux.app.zhicode.tools;

import com.termux.app.zhicode.model.SessionConfig;
import com.termux.app.zhicode.model.ToolExecutionResult;
import com.termux.app.zhicode.termux.TermuxShellExecutor;

import org.json.JSONObject;

/**
 * 在 Android 宿主直接通过 `/system/bin/sh` 执行命令（应用自身 UID，免 Root 免 Shizuku）。
 */
final class AndroidShellTool implements ZhiTool {

    interface HostExecutor {
        TermuxShellExecutor.Result execute(
            String command,
            String cwd,
            String projectDirectory,
            int timeoutMs,
            TermuxShellExecutor.OutputListener listener
        ) throws Exception;
    }

    private static final int MIN_TIMEOUT_MS = 1000;
    private static final int MAX_TIMEOUT_MS = 3_600_000;
    private static final int TIMEOUT_EXIT_CODE = 124;

    private static final String EMPTY_COMMAND = "AndroidShell command is empty";

    private final HostExecutor executor;
    private final AndroidIntentBridge androidIntent;

    AndroidShellTool(TermuxShellExecutor executor, AndroidIntentBridge androidIntent) {
        this(executor::executeOnHost, androidIntent);
    }

    AndroidShellTool(HostExecutor executor, AndroidIntentBridge androidIntent) {
        this.executor = executor;
        this.androidIntent = androidIntent;
    }

    @Override public String name() { return "AndroidShell"; }

    @Override public String description() {
        return "Run a command directly on the Android host OS via /system/bin/sh under ZhiCode's own app UID "
            + "(no Root or Shizuku needed). Use for Android host binaries and diagnostics (getprop, uname, df, "
            + "ip, ps, /sdcard, app-accessible logs); use Bash for Ubuntu tools (apt, git, node, python). "
            + "Subject to standard Android app sandbox/SELinux limits: privileged commands (pm install, settings "
            + "put, global input, screencap) still require Shizuku or Root.";
    }

    @Override public PermissionKind permissionKind() { return PermissionKind.SHELL; }

    @Override public JSONObject inputSchema() {
        JSONObject properties = new JSONObject();
        try {
            properties.put("command", ToolSchemas.string(
                "Shell command to execute on the Android host with /system/bin/sh -c."));
            properties.put("cwd", ToolSchemas.string(
                "Optional working directory (host path like /, /sdcard, or container path like /root). "
                    + "Relative paths resolve from the active project."));
            properties.put("timeout_ms", ToolSchemas.integer(
                "Timeout in milliseconds (maximum 3600000).", 1000));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return ToolSchemas.object(properties, "command");
    }

    @Override public ToolExecutionResult execute(SessionConfig config, JSONObject input) throws Exception {
        return execute(config, input, null);
    }

    @Override public ToolExecutionResult execute(SessionConfig config, JSONObject input, ProgressListener progress)
            throws Exception {
        String command = input.optString("command", "").trim();
        if (command.isEmpty()) return ToolExecutionResult.error(EMPTY_COMMAND);

        if (androidIntent != null) {
            ToolExecutionResult bridged = androidIntent.tryExecuteAmStart(command);
            if (bridged != null) return bridged;
        }

        String cwd = input.optString("cwd", "").trim();
        String projectDir = config == null || config.projectDirectory == null ? "" : config.projectDirectory;
        int requestedTimeout = input.optInt("timeout_ms", TermuxShellExecutor.DEFAULT_TIMEOUT_MS);
        int timeout = Math.max(MIN_TIMEOUT_MS, Math.min(requestedTimeout, MAX_TIMEOUT_MS));

        TermuxShellExecutor.OutputListener live = progress == null
            ? null
            : (chunk, stderr, elapsed) -> progress.onProgress(chunk, stderr, elapsed);
        TermuxShellExecutor.Result result = executor.execute(command, cwd, projectDir, timeout, live);
        return ToolExecutionResult.command(result.timedOut ? TIMEOUT_EXIT_CODE : result.exitCode, result.combined());
    }
}
