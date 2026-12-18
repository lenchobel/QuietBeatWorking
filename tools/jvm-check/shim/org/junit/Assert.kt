package org.junit
object Assert {
    @JvmStatic fun assertEquals(expected: Any?, actual: Any?) { if (expected != actual) throw AssertionError("expected <$expected> but was <$actual>") }
    @JvmStatic fun assertEquals(message: String?, expected: Any?, actual: Any?) { if (expected != actual) throw AssertionError("$message: expected <$expected> but was <$actual>") }
    @JvmStatic fun assertTrue(cond: Boolean) { if (!cond) throw AssertionError("expected true") }
    @JvmStatic fun assertTrue(message: String?, cond: Boolean) { if (!cond) throw AssertionError("$message: expected true") }
    @JvmStatic fun assertFalse(cond: Boolean) { if (cond) throw AssertionError("expected false") }
    @JvmStatic fun assertFalse(message: String?, cond: Boolean) { if (cond) throw AssertionError("$message: expected false") }
    @JvmStatic fun assertNull(obj: Any?) { if (obj != null) throw AssertionError("expected null but was <$obj>") }
}
