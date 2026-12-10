# 本模块的类：挂钩入口由 LSPosed 按 assets/xposed_init 里的类名加载，
# Gboard 进程里还会通过反射访问字段，全部保留、不改名
-keep class com.gxgloveyoimiya.gboardtweaks.** { *; }

# Xposed API 只参与编译（compileOnly），运行时由 LSPosed 提供
-dontwarn de.robv.android.xposed.**

# WorkManager（词库自动更新）：Room 生成的数据库实现类靠反射构造，不能被 R8 删掉构造函数
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
