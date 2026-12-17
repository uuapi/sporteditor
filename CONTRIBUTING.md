# 贡献指南

感谢愿意改进 SportEditor！请先阅读以下约定，保持仓库风格一致。

## 开发环境

- JDK 21（最低 17）
- Android SDK：`platforms;android-37.2`、`build-tools;37.0.0`
- Gradle 直接使用仓库自带 wrapper（9.7.1），不要提交本机 Gradle 缓存或 `local.properties`

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

提交前请确保以上命令通过；涉及混淆配置时再跑一次 `:app:assembleRelease`。

## 代码约定

- **语言**：Kotlin，4 空格缩进，行宽 120；字符串、注释使用中文；类名 / 方法名使用英文。
- **纯逻辑与 Android 分离**：步数算法放 `core/StepEngine.kt`，不引入 Android 类型，便于单测。
- **Hook 代码 fail-open**：入口反射、事件回调都包在 `runCatching` 中，失败只调用 `ModuleLog.w/e`，不能向目标应用抛异常。
- **配置键名**：一律通过 `ConfigKeys` 生成，不在业务代码里拼字符串。
- **日志**：统一走 `ModuleLog`，不要直接 `Log.d` / `println`。
- **主题色**：界面层不要硬编码颜色，使用 `MaterialTheme.colorScheme` 或 uikit 的主题 token，保证 COUI / Miuix 双皮肤正确。

## 新增目标应用

1. 在 `target/TargetCatalog.kt` 添加 `TargetApp(packageName, label, strategy)`，保持与原 scope 一致的顺序。
2. 同步更新：
   - `app/src/main/resources/META-INF/xposed/scope.list`
   - `app/src/main/res/values/arrays.xml`
3. 若使用新策略，在 `HookStrategy` 中增加枚举项，并在 `hook/HookInstaller.kt` 中分派实现。
4. 运行 `TargetCatalogTest` 确认三处一致。

## 提交信息

推荐使用 Conventional Commits：

```text
feat(hook): add step strategy for <package>
fix(ui): keep app detail draft after skin switch
docs: expand hook protocol notes
```

## 许可与来源

- 本项目源码来源于 yuchoi 的同名仓库 [YiuChoi/SportEditor](https://github.com/YiuChoi/SportEditor)（作者蔡小木，2016），详见 [docs/provenance.md](docs/provenance.md)。
- 提交贡献即表示你同意以 **GPL-3.0** 许可发布该贡献；请勿移除 README / NOTICE / 界面中已有的上游署名。

## 范围声明

本项目用于学习 Xposed / LSPosed Hook 与 Compose 多设计体系集成。请勿提交用于绕过付费、返现、保险理赔等场景的功能或目标应用。
