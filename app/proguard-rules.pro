# 模块入口由 META-INF/xposed/java_init.list 按类名反射加载，必须保留。
-keep class io.github.zheshilimao.miuihomezq.DualBadgeModule { *; }
-keep class io.github.zheshilimao.miuihomezq.DualBadgeApplication { *; }

# libxposed service 通过 Binder / 反射访问。
-keep class io.github.libxposed.service.** { *; }
-keep interface io.github.libxposed.service.** { *; }

# libxposed api 由宿主提供（compileOnly），不参与打包。
-dontwarn io.github.libxposed.api.**
-dontwarn io.github.libxposed.service.**

# 保留行号，方便排查线上异常。
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# release 构建移除日志调用（debug 构建不启用 minify，日志正常输出）。
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}
-assumenosideeffects class io.github.libxposed.api.XposedInterfaceWrapper {
    public void log(int, java.lang.String, java.lang.String);
    public void log(int, java.lang.String, java.lang.String, java.lang.Throwable);
}
