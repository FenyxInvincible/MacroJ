package local.macroj.data.macro;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import local.macroj.data.MacroBaseActionData;
import local.macroj.data.MacroKey;
import local.macroj.sender.Sender;
import local.macroj.serialization.ColorDeserializer;
import local.macroj.utils.Overlay;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.awt.*;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MultiPixelCheckerTest {
    private final Gson gson = new GsonBuilder()
            .registerTypeAdapter(Color.class, new ColorDeserializer())
            .create();
    private final Sender sender = mock(Sender.class);
    private final TestChecker checker = new TestChecker(sender);

    @Test
    void checksAllByDefaultAndAnyWhenEnabled() {
        MultiPixelChecker.MultiPixelCheckerData data = parse(
                "{\"pixels\":[{\"x\":1,\"y\":2,\"desiredColor\":{\"r\":1,\"g\":2,\"b\":3}},"
                        + "{\"x\":3,\"y\":4,\"desiredColor\":{\"r\":4,\"g\":5,\"b\":6}}]}");
        checker.colors.put("1,2", new Color(1, 2, 3));
        checker.colors.put("3,4", Color.BLACK);
        BooleanSupplier condition = checker.createCondition(data);

        assertFalse(data.isAny());
        assertFalse(condition.getAsBoolean());
        data.setAny(true);
        assertTrue(condition.getAsBoolean());
        checker.colors.put("1,2", Color.BLACK);
        assertFalse(condition.getAsBoolean());
        checker.colors.put("3,4", new Color(4, 5, 6));
        assertTrue(condition.getAsBoolean());
        data.setAny(false);
        checker.colors.put("1,2", new Color(1, 2, 3));
        assertTrue(condition.getAsBoolean());
    }

    @Test
    void capturesEachMissingColorAtStartupAndSupportsInequality() {
        MultiPixelChecker.MultiPixelCheckerData data = parse(
                "{\"any\":true,\"pixels\":[{\"x\":1,\"y\":2},"
                        + "{\"x\":3,\"y\":4,\"equality\":false}]}");
        checker.colors.put("1,2", Color.RED);
        checker.colors.put("3,4", Color.BLUE);
        BooleanSupplier condition = checker.createCondition(data);

        assertTrue(condition.getAsBoolean());
        checker.colors.put("1,2", Color.BLACK);
        assertFalse(condition.getAsBoolean());
        checker.colors.put("3,4", Color.RED);
        assertTrue(condition.getAsBoolean());
    }

    @Test
    void rejectsMissingOrInvalidPixels() {
        assertThrows(IllegalArgumentException.class, () -> checker.setParams(null, null));
        assertThrows(IllegalArgumentException.class, () -> checker.setParams(parse("{}"), null));
        assertThrows(IllegalArgumentException.class, () -> checker.setParams(parse("{\"pixels\":[]}"), null));
        assertThrows(IllegalArgumentException.class, () -> checker.setParams(parse("{\"pixels\":[null]}"), null));
        assertThrows(IllegalArgumentException.class, () -> checker.setParams(parse("{\"pixels\":[{\"x\":1}]}"), null));
    }

    @Test
    void springResolvesEachMacroByItsOwnType() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getBeanFactory().registerSingleton("sender", sender);
            context.getBeanFactory().registerSingleton("overlay", mock(Overlay.class));
            context.register(PixelChecker.class, MultiPixelChecker.class);
            context.refresh();

            PixelChecker single = context.getBean(PixelChecker.class);
            MultiPixelChecker multiple = context.getBean(MultiPixelChecker.class);
            assertEquals(PixelChecker.class, single.getClass());
            assertEquals(MultiPixelChecker.class, multiple.getClass());
            single.shutdown();
            multiple.shutdown();
        }
    }

    @Test
    void originalPixelCheckerStillCapturesAndComparesColor() {
        PixelChecker original = new PixelChecker(sender, mock(Overlay.class)) {
            @Override
            protected Color pickColor(int x, int y) {
                return checker.colors.get(x + "," + y);
            }
        };
        PixelChecker.PixelCheckerData data = new PixelChecker.PixelCheckerData();
        data.setX(1);
        data.setY(2);
        checker.colors.put("1,2", Color.RED);
        BooleanSupplier condition = original.createCondition(data);
        assertTrue(condition.getAsBoolean());
        checker.colors.put("1,2", Color.BLUE);
        assertFalse(condition.getAsBoolean());
        data.setEquality(false);
        assertTrue(condition.getAsBoolean());
        original.shutdown();
    }

    @Test
    void startsSendsActionsAndStopsOnSecondRun() throws Exception {
        MultiPixelChecker.MultiPixelCheckerData data = parse(
                "{\"pixels\":[{\"x\":1,\"y\":2}],\"refreshTimeMs\":1}");
        MacroBaseActionData action = mock(MacroBaseActionData.class);
        MacroKey initiator = mock(MacroKey.class);
        data.setKeys(List.of(action));
        checker.colors.put("1,2", Color.RED);
        CountDownLatch sent = new CountDownLatch(1);
        CountDownLatch stopped = new CountDownLatch(1);
        doAnswer(invocation -> {
            sent.countDown();
            try {
                new CountDownLatch(1).await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                stopped.countDown();
            }
            return null;
        }).when(sender).handleMacroBaseActions(data.getKeys(), initiator);

        try {
            checker.setParams(data, initiator);
            checker.run();
            assertTrue(sent.await(5, TimeUnit.SECONDS));
            checker.run();
            assertTrue(stopped.await(5, TimeUnit.SECONDS));
            verify(sender).handleMacroBaseActions(data.getKeys(), initiator);
        } finally {
            checker.shutdown();
        }
    }

    private MultiPixelChecker.MultiPixelCheckerData parse(String json) {
        return gson.fromJson(json, checker.getParamsType());
    }

    private static class TestChecker extends MultiPixelChecker {
        private final Map<String, Color> colors = new ConcurrentHashMap<>();

        TestChecker(Sender sender) {
            super(sender, mock(Overlay.class));
        }

        @Override
        protected Color pickColor(int x, int y) {
            return colors.get(x + "," + y);
        }
    }
}
