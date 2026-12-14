buildscript {
    dependencies {
        constraints {
            classpath("org.bouncycastle:bcprov-jdk18on:1.87") {
                because("CVE-2026-8763, CVE-2026-13506")
            }
            classpath("org.bouncycastle:bcpkix-jdk18on:1.87") {
                because("CVE-2026-5588")
            }
            classpath("org.bouncycastle:bcutil-jdk18on:1.87") {
                because("Align Bouncy Castle modules to 1.87 to prevent version/signature mismatch")
            }
            classpath("com.google.guava:guava:33.8.0-jre") {
                because("CVE-2026-102554")
            }
            classpath("org.bitbucket.b_c:jose4j:0.9.7") {
                because("CVE-2024-29371")
            }
            classpath("org.jdom:jdom2:2.0.6.1") {
                because("CVE-2021-33813")
            }
            classpath("org.apache.commons:commons-lang3:3.22.0") {
                because("CVE-2025-48924")
            }
        }
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
