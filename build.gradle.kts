// Patch the build-tool classpath only. Do not introduce these libraries into app runtime.
// Constraints select at least the corrected version when a plugin already requires the module.
buildscript {
    dependencies {
        constraints {
            add("classpath", "com.google.guava:guava:33.7.2-jre") {
                because("GHSA-xxph-c9ww-hj94")
            }
            add("classpath", "org.apache.commons:commons-lang3:3.18.0") {
                because("GHSA-j288-q9x7-2f5v")
            }
            add("classpath", "org.bitbucket.b_c:jose4j:0.9.6") {
                because("GHSA-3677-xxcr-wjqv")
            }
            add("classpath", "org.jdom:jdom2:2.0.6.1") {
                because("GHSA-2363-cqg2-863c")
            }
            add("classpath", "org.bouncycastle:bcprov-jdk18on:1.86") {
                because("GHSA-574f-3g2m-x479, GHSA-9pwp-9qqc-pr26, GHSA-c3fc-8qff-9hwx, GHSA-p93r-85wp-75v3, GHSA-qp49-qgx5-5m26")
            }
            add("classpath", "org.bouncycastle:bcpkix-jdk18on:1.86") {
                because("GHSA-wg6q-6289-32hp; align with bcprov")
            }
            add("classpath", "org.bouncycastle:bcutil-jdk18on:1.86") {
                because("Keep Bouncy Castle modules on the same version")
            }
        }
    }
}

plugins {
    id("com.android.application") version "9.2.1" apply false
    id("org.jetbrains.kotlin.jvm") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}
