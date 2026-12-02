package com.termux.shared.termux;

import android.content.Context;

import com.zhizhu.zhicode.compose.BuildConfig;

import java.io.File;

/**
 * 内置 Termux 运行环境的路径单一来源。
 *
 * <p>路径写成 {@code static final} 字符串常量有两个致命问题，本工程必须避开：
 *
 * <ol>
 *   <li><b>会被 javac 内联。</b>{@code static final String X = "字面量";} 是「编译期常量」，
 *       javac 会把值直接内联进全部调用点（本工程有 35 处）。一旦内联，运行期改这个字段毫无作用。
 *       所以这里刻意**不加 final**，让调用点编译成真实的 {@code getstatic} 字段读取。</li>
 *   <li><b>绑死了包名。</b>路径必须是运行期从当前应用上下文算出来的，
 *       不能写成一个固定应用的私有目录。</li>
 * </ol>
 *
 * <p>用法：在 {@code Application.attachBaseContext()} 里第一时间调用 {@link #configure}，
 * 之后所有调用点读到的就是本应用自己的路径，无需任何改动。
 */
public final class TermuxConstants {

    /**
     * 兜底默认值：仅在 {@link #configure} 之前被读到才会用到（例如单元测试）。
     *
     * <p>**故意不写死字符串**：直接引用 BuildConfig.APPLICATION_ID，也就是
     * app/build.gradle 里那一个 applicationId。全部路径都由它派生，
     * 换包名时只改 build.gradle 一行，代码侧零改动、也不会出现两处不一致。
     */
    private static final String DEFAULT_PACKAGE_NAME = BuildConfig.APPLICATION_ID;
    private static final String DEFAULT_FILES_DIR_PATH = "/data/user/0/" + DEFAULT_PACKAGE_NAME + "/files";
    private static final String DEFAULT_DEBIAN_ROOTFS_DIR_PATH = DEFAULT_FILES_DIR_PATH + "/ubuntu";

    /**
     * 品牌短标识，**整份代码里只在这里定义一次**。
     *
     * <p>用来给 prefix 内部那些自有文件命名（{@code libexec/<slug>/}、
     * {@code <slug>-main.list}、{@code .<slug>-ok}、{@code dpkg.<slug>-real} …），
     * 以及各类 SharedPreferences 名、环境变量前缀、日志标记。
     *
     * <p>刻意集中成一个常量而不是到处写字符串字面量：这些名字分散在
     * Java、Kotlin、assets 里的 shell 脚本三方，任何一处漏改都会造成
     * "apt 钩子装了但脚本找不到"或"标记文件写在 A、检查在 B"这类**静默失效**。
     * shell 脚本侧通过 {@code @SLUG@} 占位符注入（见 RuntimeInstaller.writeTemplate）。
     */
    public static final String BRAND_SLUG = "zhicode";

    // ---------------------------------------------------------------- 可配置值
    // 注意：以下 4 个字段**故意不加 final**。加了就会被 javac 内联，运行期配置失效。

    /** 宿主包名。 */
    public static String TERMUX_PACKAGE_NAME = DEFAULT_PACKAGE_NAME;

    /** 数据根目录，Termux 约定为 {@code <data-dir>/files}。 */
    public static String TERMUX_FILES_DIR_PATH = DEFAULT_FILES_DIR_PATH;

    /** Ubuntu 24.04 容器根目录（`/data/user/0/<pkg>/files/ubuntu`）。 */
    public static String DEBIAN_ROOTFS_DIR_PATH = DEFAULT_DEBIAN_ROOTFS_DIR_PATH;

    /** proot 临时目录（`/data/user/0/<pkg>/files/proot-tmp`）。 */
    public static String PROOT_TMP_DIR_PATH = DEFAULT_FILES_DIR_PATH + "/proot-tmp";

    /** 数据目录，即 {@link #TERMUX_FILES_DIR_PATH} 的父目录（{@code /data/user/0/<pkg>}）。 */
    public static String TERMUX_DATA_DIR_PATH = "/data/user/0/" + DEFAULT_PACKAGE_NAME;

    /** {@code $HOME}，指向容器内 `/root`。 */
    public static String TERMUX_HOME_DIR_PATH = DEFAULT_DEBIAN_ROOTFS_DIR_PATH + "/root";

    /** {@code $PREFIX}，指向容器内 `/usr`。 */
    public static String TERMUX_PREFIX_DIR_PATH = DEFAULT_DEBIAN_ROOTFS_DIR_PATH + "/usr";

    /** 容器内 `/usr/bin`。 */
    public static String TERMUX_BIN_PREFIX_DIR_PATH = TERMUX_PREFIX_DIR_PATH + "/bin";

    /** 容器内 `/bin/bash`。 */
    public static String TERMUX_BASH_PATH = DEFAULT_DEBIAN_ROOTFS_DIR_PATH + "/bin/bash";

    // ------------------------------------------------------------ 数据目录命名

    /**
     * 数据目录名，HOME 与用户项目目录下都用它。
     *
     * <p>一个名字、一个位置，读取端不再有多候选：应用只认这一处。
     * 这样「数据到底存在哪」是唯一的，不会出现「界面读 A、引擎写 B」。
     */
    public static final String DATA_DIR_NAME = "." + BRAND_SLUG;

    /** 记忆文件的名字（由 Pi 原生发现并注入）。 */
    public static final String MEMORY_FILE_NAME = "AGENTS.md";

    /** 旧版记忆文件名，仅用于兼容迁移。 */
    public static final String LEGACY_MEMORY_FILE_NAME = "ZhiCode.md";

    /** HOME 下的数据目录。 */
    public static File dataDir() {
        return new File(TERMUX_HOME_DIR_PATH, DATA_DIR_NAME);
    }

    /** 某个作用域下的数据目录。{@code scope} 可以是 HOME，也可以是用户的项目目录。 */
    public static File dataDirIn(File scope) {
        return new File(scope, DATA_DIR_NAME);
    }

    // ------------------------------------------------------------------ 便捷对象
    // 同样不加 final，{@link #configure} 会一并重建，保持与上面一致。

    public static File TERMUX_HOME_DIR = new File(TERMUX_HOME_DIR_PATH);
    public static File TERMUX_PREFIX_DIR = new File(TERMUX_PREFIX_DIR_PATH);

    /** 是否已调用过 {@link #configure}。用独立布尔而不是比较路径，因为真实路径有可能恰好等于兜底默认值。 */
    private static boolean configured;

    private TermuxConstants() {}

    /**
     * 用当前应用自己的标识与私有目录初始化全部路径。
     *
     * <p>应在 {@code Application.attachBaseContext()} 中、任何其他类被加载之前调用一次。
     * 重复调用是幂等的。
     *
     * @param context 任意 Context（内部会取 {@code getApplicationContext()} 语义的字段）
     */
    public static void configure(Context context) {
        if (context == null) return;
        String pkg = context.getPackageName();
        File files = context.getFilesDir();
        if (pkg == null || pkg.isEmpty() || files == null) return;
        configure(pkg, files.getAbsolutePath());
    }

    /**
     * 同上，但显式给值。便于设置里覆盖成自定义目录，或在没有 Context 的场景下测试。
     *
     * @param packageName    宿主包名
     * @param filesDirPath   {@code <data-dir>/files} 的绝对路径
     */
    public static void configure(String packageName, String filesDirPath) {
        if (packageName == null || packageName.isEmpty()) return;
        if (filesDirPath == null || filesDirPath.isEmpty()) return;

        TERMUX_PACKAGE_NAME = packageName;
        TERMUX_FILES_DIR_PATH = filesDirPath;
        DEBIAN_ROOTFS_DIR_PATH = filesDirPath + "/ubuntu";
        PROOT_TMP_DIR_PATH = filesDirPath + "/proot-tmp";
        File parent = new File(filesDirPath).getParentFile();
        TERMUX_DATA_DIR_PATH = parent == null ? filesDirPath : parent.getAbsolutePath();
        TERMUX_HOME_DIR_PATH = DEBIAN_ROOTFS_DIR_PATH + "/root";
        TERMUX_PREFIX_DIR_PATH = DEBIAN_ROOTFS_DIR_PATH + "/usr";
        TERMUX_BIN_PREFIX_DIR_PATH = TERMUX_PREFIX_DIR_PATH + "/bin";
        TERMUX_BASH_PATH = DEBIAN_ROOTFS_DIR_PATH + "/bin/bash";

        TERMUX_HOME_DIR = new File(TERMUX_HOME_DIR_PATH);
        TERMUX_PREFIX_DIR = new File(TERMUX_PREFIX_DIR_PATH);

        configured = true;
    }

    /** 路径是否已按真实应用配置过（未被配置说明 {@link #configure} 还没跑到）。 */
    public static boolean isConfigured() {
        return configured;
    }
}
