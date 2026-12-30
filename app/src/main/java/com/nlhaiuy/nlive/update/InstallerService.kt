package com.nlhaiuy.nlive.update

import android.os.ParcelFileDescriptor
import kotlin.system.exitProcess

/** 由 Shizuku 以 shell 身份运行，用 pm 静默安装。 */
class InstallerService : IInstaller.Stub() {
    override fun destroy() {
        exitProcess(0)
    }

    override fun install(apk: ParcelFileDescriptor, size: Long): String {
        // 安装会结束应用进程，所以把重新打开写在同一条命令里
        val process = ProcessBuilder(
            "sh", "-c", "pm install -r -S $size && am start -n com.nlhaiuy.nlive/.MainActivity"
        ).redirectErrorStream(true).start()
        ParcelFileDescriptor.AutoCloseInputStream(apk).use { input ->
            process.outputStream.use { input.copyTo(it) }
        }
        val output = process.inputStream.bufferedReader().readText().trim()
        return if (process.waitFor() == 0) "" else output
    }
}
