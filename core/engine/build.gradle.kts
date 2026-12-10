plugins {
    id("org.jetbrains.kotlin.jvm")
    jacoco
}
kotlin { jvmToolchain(17) }
dependencies { testImplementation(kotlin("test-junit")) }

jacoco { toolVersion="0.8.12" }
tasks.test { finalizedBy(tasks.jacocoTestReport) }
tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports { xml.required.set(true);html.required.set(true) }
}
tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    violationRules {
        rule {
            limit {
                counter="LINE"
                value="COVEREDRATIO"
                minimum="0.75".toBigDecimal()
            }
            limit {
                counter="BRANCH"
                value="COVEREDRATIO"
                minimum="0.60".toBigDecimal()
            }
        }
    }
}
tasks.check { dependsOn(tasks.jacocoTestCoverageVerification) }
