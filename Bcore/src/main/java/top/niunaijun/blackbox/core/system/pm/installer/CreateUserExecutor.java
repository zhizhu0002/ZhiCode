package top.niunaijun.blackbox.core.system.pm.installer;

import java.io.File;

import top.niunaijun.blackbox.core.env.BEnvironment;
import top.niunaijun.blackbox.core.system.pm.BPackageSettings;
import top.niunaijun.blackbox.entity.pm.InstallOption;
import top.niunaijun.blackbox.utils.FileUtils;


public class CreateUserExecutor implements Executor {

    @Override
    public int exec(BPackageSettings ps, InstallOption option, int userId) {
        String packageName = ps.pkg.packageName;
        if (!FileUtils.deleteTreeChecked(BEnvironment.getDataLibDir(packageName, userId))) return -1;
        File[] directories = {
                BEnvironment.getDataDir(packageName, userId), BEnvironment.getDataCacheDir(packageName, userId),
                BEnvironment.getDataFilesDir(packageName, userId), BEnvironment.getDataDatabasesDir(packageName, userId),
                BEnvironment.getDeDataDir(packageName, userId)
        };
        for (File directory : directories) {
            if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) return -1;
        }
        return 0;
    }
}
