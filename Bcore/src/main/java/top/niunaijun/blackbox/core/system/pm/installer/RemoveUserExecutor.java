package top.niunaijun.blackbox.core.system.pm.installer;

import top.niunaijun.blackbox.core.env.BEnvironment;
import top.niunaijun.blackbox.core.system.pm.BPackageSettings;
import top.niunaijun.blackbox.entity.pm.InstallOption;
import top.niunaijun.blackbox.utils.FileUtils;


public class RemoveUserExecutor implements Executor {

    @Override
    public int exec(BPackageSettings ps, InstallOption option, int userId) {
        String packageName = ps.pkg.packageName;
        return FileUtils.deleteTreeChecked(BEnvironment.getDataDir(packageName, userId))
                && FileUtils.deleteTreeChecked(BEnvironment.getDeDataDir(packageName, userId))
                && FileUtils.deleteTreeChecked(BEnvironment.getExternalDataDir(packageName, userId)) ? 0 : -1;
    }
}
