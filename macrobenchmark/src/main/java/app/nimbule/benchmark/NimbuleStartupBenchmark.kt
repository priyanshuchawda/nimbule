package app.nimbule.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NimbuleStartupBenchmark {
    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun warmStartupCompilationNone() = benchmarkRule.measureRepeated(
        packageName = "app.nimbule.m0bench",
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.None(),
        startupMode = StartupMode.WARM,
        iterations = 20,
        setupBlock = { pressHome() },
    ) {
        startActivityAndWait()
    }

    @Test
    fun warmStartupDefaultCompilation() = benchmarkRule.measureRepeated(
        packageName = "app.nimbule.m0bench",
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.DEFAULT,
        startupMode = StartupMode.WARM,
        iterations = 20,
        setupBlock = { pressHome() },
    ) {
        startActivityAndWait()
    }

    @Test
    fun hotStartupCompilationNone() = benchmarkRule.measureRepeated(
        packageName = "app.nimbule.m0bench",
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.None(),
        startupMode = StartupMode.HOT,
        iterations = 20,
        setupBlock = { pressHome() },
    ) {
        startActivityAndWait()
    }

    @Test
    fun coldStartupCompilationNone() = benchmarkRule.measureRepeated(
        packageName = "app.nimbule.m0bench",
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.None(),
        startupMode = StartupMode.COLD,
        iterations = 20,
        setupBlock = { pressHome() },
    ) {
        startActivityAndWait()
    }
}
