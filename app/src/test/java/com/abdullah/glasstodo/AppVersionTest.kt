package com.abdullah.glasstodo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** التحديث بيعتمد على المقارنة دي: لازم الإصدار الأحدث بس هو اللي يتحسب جديد. */
class AppVersionTest {
    @Test fun newerPatchIsNewer() = assertTrue(AppVersion.isNewer("v1.7.0", "1.6.0"))

    @Test fun sameVersionIsNotNewer() = assertFalse(AppVersion.isNewer("v1.6.0", "1.6.0"))

    @Test fun olderVersionIsNotNewer() = assertFalse(AppVersion.isNewer("v1.5.1", "1.6.0"))

    @Test fun numbersCompareAsNumbers() = assertTrue(AppVersion.isNewer("1.10.0", "1.9.9"))

    @Test fun missingPartsCountAsZero() {
        assertTrue(AppVersion.isNewer("v2", "1.9.9"))
        assertFalse(AppVersion.isNewer("v1.6", "1.6.0"))
    }

    @Test fun suffixIsIgnored() = assertTrue(AppVersion.isNewer("v1.7.0-beta", "1.6.0"))
}
