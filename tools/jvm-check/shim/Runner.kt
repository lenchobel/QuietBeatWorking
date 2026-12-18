import org.junit.Test
fun main(args: Array<String>) {
    var passed = 0; var failed = 0
    for (name in args) {
        val cls = Class.forName(name)
        for (m in cls.methods.sortedBy { it.name }) {
            if (m.getAnnotation(Test::class.java) == null) continue
            try {
                val inst = cls.getDeclaredConstructor().newInstance()
                m.invoke(inst); passed++; println("PASS  ${cls.simpleName}.${m.name}")
            } catch (e: java.lang.reflect.InvocationTargetException) {
                failed++; println("FAIL  ${cls.simpleName}.${m.name}: ${e.targetException}")
            }
        }
    }
    println("\n$passed passed, $failed failed")
    if (failed > 0) System.exit(1)
}
