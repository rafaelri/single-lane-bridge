package bridge.checker;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CheckerTest {

    private static final String MONITOR_SOLUTION = String.join("\n",
        "package bridge;",
        "public class DefaultTrafficController implements TrafficController {",
        "    private int right, left;",
        "    public synchronized void enterLeft() throws InterruptedException {",
        "        while (left > 0) wait();",
        "        right++;",
        "        System.out.println(\"right on bridge: \" + right);",
        "    }",
        "    public synchronized void leaveRight() { right--; notifyAll(); }",
        "    public synchronized void enterRight() throws InterruptedException {",
        "        while (right > 0) wait();",
        "        left++;",
        "    }",
        "    public synchronized void leaveLeft() { left--; notifyAll(); }",
        "}");

    @Test
    void templateIsAllowed() {
        assertEquals(List.of(), Checker.checkAll(Javac.compile(Javac.template())));
    }

    @Test
    void monitorSolutionWithStringConcatIsAllowed() {
        assertEquals(List.of(), Checker.checkAll(Javac.compile(MONITOR_SOLUTION)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "void a() { var x = 1; x++; }",
        "int b(int k) { return switch (k) { case 1 -> 10; default -> 0; }; }",
        "String c = \"\"\"\n        text block\n        \"\"\";",
        "void d() throws InterruptedException { Thread.sleep(5); String n = Thread.currentThread().getName(); }",
        "void e() { System.out.println(\"x\"); System.err.println(\"y\"); long t = System.currentTimeMillis(); }",
        "Runnable f = new Runnable() { public void run() { } };",
        "static int g; static void h() { synchronized (DefaultTrafficController.class) { g++; } }",
        "int i = Integer.parseInt(\"3\");",
        "int[] j = {1, 2}; int[] k = j.clone();",
    })
    void allowedIdioms(String member) {
        assertEquals(List.of(), Checker.checkAll(Javac.compile(Javac.templateWith(member))), member);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "java.util.concurrent.Semaphore s; | Not allowed: java.util.concurrent.Semaphore",
        "void q() { System.exit(0); } | Not allowed: java.lang.System.exit",
        "void q() { Thread.currentThread().stop(); } | Not allowed: java.lang.Thread.stop",
        "void q() { new Thread().start(); } | Not allowed: java.lang.Thread.<init>",
        "Runnable r = () -> {}; | Not allowed: java.lang.invoke.LambdaMetafactory",
        "record P(int a) {} | Not allowed: java.lang.Record",
        "enum E { A } | Not allowed: java.lang.Enum",
        "Object c = getClass(); | Not allowed: java.lang.Class",
        "void q() { java.lang.invoke.MethodType.methodType(void.class); } | Not allowed: java.lang.invoke.MethodType.methodType",
        "Object l = java.lang.invoke.MethodHandles.lookup(); | Not allowed: java.lang.invoke.MethodHandles.lookup",
    })
    void rejectedIdioms(String memberAndMessage) {
        String[] parts = memberAndMessage.split(" \\| ");
        List<String> messages = Checker.checkAll(Javac.compile(Javac.templateWith(parts[0])));
        assertTrue(messages.contains(parts[1]), parts[0] + " -> " + messages);
    }

    @Test
    void secondTopLevelClassIsRejected() {
        String src = Javac.template() + "\nclass Helper {}\n";
        assertTrue(Checker.checkAll(Javac.compile(src)).contains("Only nested classes are allowed: bridge.Helper"));
    }

    @Test
    void directCallToStringConcatFactoryIsRejected() {
        String member = "void q() throws Throwable { java.lang.invoke.StringConcatFactory.makeConcat(null, null, null); }";
        assertTrue(Checker.checkAll(Javac.compile(Javac.templateWith(member)))
                .contains("Not allowed: java.lang.invoke.StringConcatFactory.makeConcat"));
    }

    private static final String NO_OPS = String.join("\n",
        "    public void enterLeft() {}", "    public void leaveRight() {}",
        "    public void enterRight() {}", "    public void leaveLeft() {}");

    private static List<String> problemsFor(String header, String body) {
        return Checker.checkAll(Javac.compile("package bridge;\n" + header + " {\n" + NO_OPS + "\n" + body + "\n}"));
    }

    @Test
    void classMustImplementTrafficController() {
        assertEquals(List.of("DefaultTrafficController must implement TrafficController"),
            problemsFor("public class DefaultTrafficController", ""));
    }

    @Test
    void constructorWithArgumentsOnlyIsRejected() {
        assertEquals(List.of("DefaultTrafficController needs a public constructor with no arguments"),
            problemsFor("public class DefaultTrafficController implements TrafficController",
                "    public DefaultTrafficController(int x) {}"));
    }

    @Test
    void privateConstructorIsRejected() {
        assertEquals(List.of("DefaultTrafficController needs a public constructor with no arguments"),
            problemsFor("public class DefaultTrafficController implements TrafficController",
                "    private DefaultTrafficController() {}"));
    }

    @Test
    void abstractClassIsRejected() {
        assertEquals(List.of("DefaultTrafficController must not be abstract"),
            problemsFor("public abstract class DefaultTrafficController implements TrafficController", ""));
    }

    @Test
    void nestedClassWithoutNoArgConstructorIsFine() {
        assertEquals(List.of(),
            problemsFor("public class DefaultTrafficController implements TrafficController",
                "    static class Pair { Pair(int a) {} }"));
    }
}
