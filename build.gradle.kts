plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

/* One command runs every guard: `gradlew check` (unit tests + contrast + copy lints). */
val contrastCheck by tasks.registering(Exec::class) {
    group = "verification"
    description = "WCAG contrast guard for the mockup and app theme colours"
    commandLine("python", "tools/contrast_check.py")
}
val copyLint by tasks.registering(Exec::class) {
    group = "verification"
    description = "Rejects emojis, dashes and banned words in user-facing copy"
    commandLine("python", "tools/copy_lint.py")
}
val uiLint by tasks.registering(Exec::class) {
    group = "verification"
    description = "48 dp taps, TalkBack roles, palette-only colours, no internet permission"
    commandLine("python", "tools/ui_lint.py")
}
tasks.register("check") {
    group = "verification"
    dependsOn(contrastCheck, copyLint, uiLint, ":core:check")
    if (findProject(":app") != null) dependsOn(":app:testDebugUnitTest", ":app:lintDebug")
}
