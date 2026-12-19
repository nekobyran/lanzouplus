# Android 7 兼容的 Commons Compress 1.21

`commons-compress-1.21-android.jar` 来自 Apache Commons Compress 1.21，保留 Apache License 2.0。

原始 `IOUtils` 的静态初始化会创建 `LinkOption[]`，并有两个方法调用 `java.nio.file.Files`。`LinkOption` 与 `Files` 在 Android 7.0/7.1 不存在。本项目只在 7z 重建中使用归档库，因此将这三个文件 API 用法替换为等价的 `java.io.FileInputStream`，其余字节码保持上游 1.21 不变。完整修改源码位于 `src/org/apache/commons/compress/utils/IOUtils.java`。

这样最终 DEX 无需携带整个 `java.time` 与 `java.nio.file` 脱糖实现，同时保持 minSdk 24 可用。
