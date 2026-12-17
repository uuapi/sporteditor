# libxposed API is provided by the framework at runtime.
-dontwarn io.github.libxposed.**

# Entry point is instantiated by name from META-INF/xposed/java_init.list.
-keep class io.github.uuapi.sporteditor.module.SportEditorModule { *; }
-keep class * extends io.github.libxposed.api.XposedModule { *; }

# Hook helpers are reached from framework callbacks and reflective lookups.
-keep class io.github.uuapi.sporteditor.hook.** { *; }
-keep class io.github.uuapi.sporteditor.core.** { *; }
-keep class io.github.uuapi.sporteditor.target.** { *; }

# Keep line numbers for readable LSPosed crash logs.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
