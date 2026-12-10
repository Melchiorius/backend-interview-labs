import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    java
}

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

// One directory belongs to one source set. Both variants have the same binary name.
val common = sourceSets.create("common") {
    java.setSrcDirs(listOf("src/common/java"))
}

sourceSets["main"].apply {
    java.setSrcDirs(listOf("src/main/java"))
    compileClasspath += common.output
    runtimeClasspath += common.output
}

val reference = sourceSets.create("reference") {
    java.setSrcDirs(listOf("src/reference/java"))
    compileClasspath += common.output
    runtimeClasspath += common.output
}

val useReference = providers.gradleProperty("reference").map(String::toBoolean).getOrElse(false)
val selected = if (useReference) reference else sourceSets["main"]
val excluded = if (useReference) sourceSets["main"] else reference
val contractTests = sourceSets["test"]

// Override BOTH classpaths; never compile against one variant and shadow it at runtime.
contractTests.compileClasspath =
    selected.output + common.output + configurations["testCompileClasspath"]
contractTests.runtimeClasspath =
    contractTests.output + selected.output + common.output + configurations["testRuntimeClasspath"]

dependencies {
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

fun reportClasspath(label: String, files: Set<File>) {
    check(files.containsAll(selected.output.classesDirs.files)) { "selected classes missing" }
    check(files.containsAll(common.output.classesDirs.files)) { "common classes missing" }
    check(files.intersect(excluded.output.classesDirs.files).isEmpty()) { "other variant on classpath" }
    println("LOADING_CACHE_" + label + "_CLASSPATH=" + files.joinToString(File.pathSeparator))
}

tasks.named<JavaCompile>(contractTests.compileJavaTaskName) {
    dependsOn(tasks.named(selected.classesTaskName), tasks.named(common.classesTaskName))
    doFirst {
        println("LOADING_CACHE_SELECTED=" + selected.name)
        println("LOADING_CACHE_TASK_GRAPH=" + gradle.taskGraph.allTasks.joinToString(",") { it.path })
        reportClasspath("COMPILE", classpath.files)
    }
}

tasks.test {
    dependsOn(tasks.named(selected.classesTaskName), tasks.named(common.classesTaskName))
    classpath = contractTests.runtimeClasspath
    useJUnitPlatform()
    testLogging {
        events("passed", "failed", "skipped")
        exceptionFormat = TestExceptionFormat.FULL
        showStandardStreams = true
    }
    reports.junitXml.required.set(true)
    doFirst {
        reportClasspath("RUNTIME", classpath.files)
        val metadata = javaLauncher.get().metadata
        println("LOADING_CACHE_TEST_JDK=" + metadata.installationPath.asFile + " " + metadata.javaRuntimeVersion)
    }
    // Read the real JUnit XML after execution, not a hard-coded expected test count.
    // On a failed run Gradle retains its ordinary XML/console failure diagnostics.
    doLast {
        val xmls = reports.junitXml.outputLocation.get().asFile
            .listFiles { file -> file.name.startsWith("TEST-") && file.extension == "xml" }
            .orEmpty()
        var count = 0
        var failures = 0
        var errors = 0
        var skipped = 0
        for (xml in xmls.sortedBy { it.name }) {
            val suite = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml).documentElement
            count += suite.getAttribute("tests").toInt()
            failures += suite.getAttribute("failures").toInt()
            errors += suite.getAttribute("errors").toInt()
            skipped += suite.getAttribute("skipped").toInt()
            val cases = suite.getElementsByTagName("testcase")
            for (i in 0 until cases.length) {
                val testCase = cases.item(i) as Element
                println("LOADING_CACHE_XML_CASE=" + testCase.getAttribute("classname") +
                    "#" + testCase.getAttribute("name"))
            }
        }
        println("LOADING_CACHE_XML tests=" + count + " failures=" + failures +
            " errors=" + errors + " skipped=" + skipped)
        check(count > 0 && failures == 0 && errors == 0 && skipped == 0) { "incomplete test result" }
    }
}
