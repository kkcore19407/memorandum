package com.memorandum.app.data

/** 系统环境信息。 */
object DeviceInfo {
    /** 是否为国产深度定制系统（用于给出后台限制提示）。 */
    fun isHighlyCustomizedRom(): Boolean {
        val brand = android.os.Build.BRAND.lowercase()
        val manufacturer = android.os.Build.MANUFACTURER.lowercase()
        val tags = listOf(
            "xiaomi", "redmi", "huawei", "honor", "oppo", "realme",
            "vivo", "iqoo", "meizu", "oneplus", "lenovo", "zte", "asus"
        )
        return tags.any { brand.contains(it) || manufacturer.contains(it) }
    }
}
