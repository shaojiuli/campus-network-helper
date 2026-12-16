# 校园网助手

面向天津科技大学校园网的 Android 应用，提供网络守护、自助站在线设备管理及提醒。账号密码由 Android Keystore 加密保存在设备上。学校自助站使用 HTTP，登录信息在网络中未加密。

需要 JDK 17、Android SDK platform 35 和 build-tools 35。使用项目外的签名目录执行 build.py。使用不同签名密钥构建的版本无法覆盖安装已有版本。宿舍 Wi-Fi 名称请在应用设置中填写。
