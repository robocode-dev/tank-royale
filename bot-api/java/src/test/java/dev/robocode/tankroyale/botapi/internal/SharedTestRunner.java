package dev.robocode.tankroyale.botapi.internal;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.robocode.tankroyale.botapi.IBaseBot;
import dev.robocode.tankroyale.botapi.BaseBot;
import dev.robocode.tankroyale.botapi.InitialPosition;
import dev.robocode.tankroyale.botapi.BotException;
import dev.robocode.tankroyale.botapi.BulletState;
import dev.robocode.tankroyale.botapi.BotInfo;
import dev.robocode.tankroyale.botapi.Constants;
import dev.robocode.tankroyale.botapi.TeamMessageBatch;
import dev.robocode.tankroyale.botapi.graphics.Color;
import dev.robocode.tankroyale.schema.BotIntent;
import dev.robocode.tankroyale.botapi.events.Condition;
import dev.robocode.tankroyale.botapi.events.BotEvent;
import dev.robocode.tankroyale.botapi.internal.json.TeamMessageJson;
import dev.robocode.tankroyale.botapi.util.ColorUtil;
import dev.robocode.tankroyale.botapi.util.MathUtil;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestFactory;

import java.io.FileReader;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Stream;

import dev.robocode.tankroyale.botapi.events.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class SharedTestRunner {

    private static final Path SHARED_TESTS_DIR = Paths.get("../tests/shared");

    static class TestSuite {
        String suite;
        String description;
        List<TestCase> tests;
    }

    static class TestCase {
        String id;
        String description;
        String type;
        String method;
        Map<String, Object> setup;
        List<Object> args;
        Map<String, Object> expected;
        List<Map<String, Object>> steps;
        Map<String, Object> expectAfter;

        @Override
        public String toString() {
            return id + ": " + description;
        }
    }

    @TestFactory
    @Tag("Unit")
    Stream<DynamicTest> runSharedTests() throws IOException {
        if (!Files.exists(SHARED_TESTS_DIR)) {
            // Fallback for different execution environments
            Path altPath = Paths.get("bot-api/tests/shared");
            if (Files.exists(altPath)) {
                return createTestsFromDir(altPath);
            }
            throw new RuntimeException("Shared tests directory not found at " + SHARED_TESTS_DIR.toAbsolutePath());
        }
        return createTestsFromDir(SHARED_TESTS_DIR);
    }

    private Stream<DynamicTest> createTestsFromDir(Path dir) throws IOException {
        return Files.list(dir)
                .filter(path -> path.toString().endsWith(".json") && !path.toString().endsWith("schema.json"))
                .flatMap(this::createTestsFromFile);
    }

    private Stream<DynamicTest> createTestsFromFile(Path file) {
        try (FileReader reader = new FileReader(file.toFile())) {
            TestSuite suite = new Gson().fromJson(reader, TestSuite.class);
            return suite.tests.stream().map(testCase ->
                DynamicTest.dynamicTest(suite.suite + " | " + testCase.toString(), () -> executeTest(testCase))
            );
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void executeTest(TestCase testCase) {
        if ("scenario".equals(testCase.type)) {
            executeScenario(testCase);
            return;
        }
        if ("botDefault".equals(testCase.type)) {
            executeBotDefault(testCase);
            return;
        }
        // Mocking IBaseBot to provide state for BaseBotInternals
        TestBot mockBot = new TestBot();
        BaseBotInternals internals = new BaseBotInternals(mockBot, null, null, null);

        // Setup state
        if (testCase.setup != null) {
            if (testCase.setup.containsKey("energy")) {
                mockBot.setEnergy(((Number) testCase.setup.get("energy")).doubleValue());
            }
            if (testCase.setup.containsKey("gunHeat")) {
                mockBot.setGunHeat(((Number) testCase.setup.get("gunHeat")).doubleValue());
            }
            if (testCase.setup.containsKey("maxSpeed")) {
                internals.setMaxSpeed(((Number) testCase.setup.get("maxSpeed")).doubleValue());
            }
            if (testCase.setup.containsKey("maxTurnRate")) {
                internals.setMaxTurnRate(((Number) testCase.setup.get("maxTurnRate")).doubleValue());
            }
            if (testCase.setup.containsKey("maxGunTurnRate")) {
                internals.setMaxGunTurnRate(((Number) testCase.setup.get("maxGunTurnRate")).doubleValue());
            }
            if (testCase.setup.containsKey("maxRadarTurnRate")) {
                internals.setMaxRadarTurnRate(((Number) testCase.setup.get("maxRadarTurnRate")).doubleValue());
            }
            if (testCase.setup.containsKey("firepower")) {
                internals.setFire(((Number) testCase.setup.get("firepower")).doubleValue());
            }
        }

        Object[] lastActionValue = new Object[1];

        Runnable action = () -> {
            Object[] args = (testCase.args != null) ? testCase.args.toArray() : new Object[0];
            for (int i = 0; i < args.length; i++) {
                args[i] = parseArg(args[i]);
            }

            switch (testCase.method) {
                case "setFire":
                    lastActionValue[0] = internals.setFire((Double) args[0]);
                    break;
                case "setTurnRate":
                    internals.setTurnRate((Double) args[0]);
                    break;
                case "setGunTurnRate":
                    internals.setGunTurnRate((Double) args[0]);
                    break;
                case "setRadarTurnRate":
                    internals.setRadarTurnRate((Double) args[0]);
                    break;
                case "setTargetSpeed":
                    internals.setTargetSpeed((Double) args[0]);
                    break;
                case "setMaxSpeed":
                    internals.setMaxSpeed((Double) args[0]);
                    break;
                case "setMaxTurnRate":
                    internals.setMaxTurnRate((Double) args[0]);
                    break;
                case "getNewTargetSpeed":
                    lastActionValue[0] = IntentValidator.getNewTargetSpeed((Double) args[0], (Double) args[1], (Double) args[2]);
                    break;
                case "getDistanceTraveledUntilStop":
                    lastActionValue[0] = IntentValidator.getDistanceTraveledUntilStop((Double) args[0], (Double) args[1]);
                    break;
                case "getRequestedGunTurn":
                    lastActionValue[0] = IntentValidator.getRequestedGunTurn((Double) args[0], (Double) args[1], (Boolean) args[2]);
                    break;
                case "getRequestedRadarTurn":
                    lastActionValue[0] = IntentValidator.getRequestedRadarTurn((Double) args[0], (Double) args[1], (Double) args[2],
                            (Boolean) args[3], (Boolean) args[4], (Boolean) args[5]);
                    break;
                case "BotInfo":
                    lastActionValue[0] = new BotInfo(
                            (String) args[0],
                            (String) args[1],
                            (List<String>) args[2],
                            args.length > 3 ? (String) args[3] : null,
                            args.length > 4 ? (String) args[4] : null,
                            args.length > 5 ? (List<String>) args[5] : null,
                            args.length > 6 ? (Collection<String>) args[6] : null,
                            args.length > 7 ? (String) args[7] : null,
                            args.length > 8 ? (String) args[8] : null,
                            null
                    );
                    break;
                case "initialPositionFromBotInfoJson":
                    lastActionValue[0] = initialPositionFromBotInfoJson(args[0]);
                    break;
                case "fromRgb":
                    lastActionValue[0] = Color.fromRgb(((Number) args[0]).intValue(), ((Number) args[1]).intValue(), ((Number) args[2]).intValue());
                    break;
                case "fromRgba":
                    lastActionValue[0] = Color.fromRgba(((Number) args[0]).intValue(), ((Number) args[1]).intValue(), ((Number) args[2]).intValue(), ((Number) args[3]).intValue());
                    break;
                case "colorToHex":
                    lastActionValue[0] = IntentValidator.colorToHex((Color) args[0]);
                    break;
                case "parseColorText":
                    lastActionValue[0] = ColorUtil.fromHexColor((String) args[0]);
                    break;
                case "teamMessageColorText":
                    lastActionValue[0] = TeamMessageJson.colorText((Color) args[0]);
                    break;
                case "colorTextRoundTrip":
                    lastActionValue[0] = TeamMessageJson.colorText(ColorUtil.fromHexColor((String) args[0]));
                    break;
                case "getColorConstant":
                    lastActionValue[0] = getStaticField(Color.class, (String) args[0]);
                    break;
                case "getConstant":
                    lastActionValue[0] = getStaticField(Constants.class, (String) args[0]);
                    if (lastActionValue[0] == null) {
                        lastActionValue[0] = getStaticField(dev.robocode.tankroyale.botapi.GameType.class, (String) args[0]);
                    }
                    if (lastActionValue[0] == null) {
                        lastActionValue[0] = getStaticField(dev.robocode.tankroyale.botapi.DefaultEventPriority.class, (String) args[0]);
                    }
                    break;
                case "createTeamMessageBatch":
                    lastActionValue[0] = new TeamMessageBatch((Collection<?>) args[0]).getMessages();
                    break;
                case "isCritical":
                    lastActionValue[0] = createEvent((String) args[0]).isCritical();
                    break;
                case "getDefaultPriority":
                    lastActionValue[0] = getStaticField(dev.robocode.tankroyale.botapi.DefaultEventPriority.class, (String) args[0]);
                    break;
                case "calcBulletSpeed":
                    lastActionValue[0] = mockBot.calcBulletSpeed((Double) args[0]);
                    break;
                case "calcMaxTurnRate":
                    lastActionValue[0] = mockBot.calcMaxTurnRate((Double) args[0]);
                    break;
                case "calcGunHeat":
                    lastActionValue[0] = mockBot.calcGunHeat((Double) args[0]);
                    break;
                case "calcBearing":
                    if (args.length == 2) {
                        mockBot.setDirection((Double) args[0]);
                        lastActionValue[0] = mockBot.calcBearing((Double) args[1]);
                    } else {
                        lastActionValue[0] = mockBot.calcBearing((Double) args[0]);
                    }
                    break;
                case "normalizeAbsoluteAngle":
                    lastActionValue[0] = mockBot.normalizeAbsoluteAngle((Double) args[0]);
                    break;
                case "normalizeRelativeAngle":
                    lastActionValue[0] = mockBot.normalizeRelativeAngle((Double) args[0]);
                    break;
                default:
                    throw new UnsupportedOperationException("Method not implemented in runner: " + testCase.method);
            }
        };

        if (testCase.expected.containsKey("throws")) {
            String expectedException = (String) testCase.expected.get("throws");
            if ("IllegalArgumentException".equals(expectedException)) {
                assertThrows(IllegalArgumentException.class, action::run);
            } else {
                throw new UnsupportedOperationException("Exception type not implemented in runner: " + expectedException);
            }
        } else {
            action.run();

            if (testCase.expected.containsKey("returns")) {
                Object expected = parseArg(testCase.expected.get("returns"));
                if (expected instanceof Number && lastActionValue[0] instanceof Number) {
                    assertThat(((Number) lastActionValue[0]).doubleValue()).isEqualTo(((Number) expected).doubleValue());
                } else if (expected instanceof String && lastActionValue[0] instanceof String && ((String) expected).startsWith("#")) {
                    assertThat((String) lastActionValue[0]).isEqualToIgnoringCase((String) expected);
                } else {
                    assertThat(lastActionValue[0]).isEqualTo(expected);
                }
            }

            // Verify expected state in botIntent or lastActionValue object fields
            BotIntent intent = internals.getBotIntent();
            for (Map.Entry<String, Object> entry : testCase.expected.entrySet()) {
                String key = entry.getKey();
                if (key.equals("returns") || key.equals("throws")) continue;

                Object expectedValue = entry.getValue();
                Object actualValue = getActualValue(key, lastActionValue[0], intent, internals);

                if (expectedValue instanceof Number && actualValue instanceof Number) {
                    assertThat(((Number) actualValue).doubleValue()).isEqualTo(((Number) expectedValue).doubleValue());
                } else if (expectedValue instanceof Collection && actualValue instanceof Collection) {
                    assertThat((Collection) actualValue).containsExactlyElementsOf((Collection) expectedValue);
                } else {
                    assertThat(actualValue).isEqualTo(expectedValue);
                }
            }
        }
    }

    /** The initial position of a bot whose JSON file has the given value, with "random" for each left-out value. */
    private static String initialPositionFromBotInfoJson(Object initialPosition) {
        String value = initialPosition instanceof String ? "\"" + initialPosition + "\"" : String.valueOf(initialPosition);
        String field = initialPosition == null ? "" : ", \"initialPosition\": " + value;
        String json = "{\"name\": \"Bot\", \"version\": \"1.0\", \"authors\": [\"Author\"]" + field + "}";
        InitialPosition position = BotInfo.fromInputStream(
                new java.io.ByteArrayInputStream(json.getBytes(java.nio.charset.StandardCharsets.UTF_8))).getInitialPosition();
        if (position == null) return "none";
        return java.util.stream.Stream.of(
                        java.util.Optional.ofNullable(position.getX()),
                        java.util.Optional.ofNullable(position.getY()),
                        java.util.Optional.ofNullable(position.getDirection()))
                .map(coordinate -> coordinate.map(v -> String.valueOf(v.intValue())).orElse("random"))
                .collect(java.util.stream.Collectors.joining(","));
    }

    private Object getActualValue(String key, Object lastActionValue, BotIntent intent, BaseBotInternals internals) {
        switch (key) {
            case "firepower": return intent.getFirepower() == null ? 0.0 : intent.getFirepower();
            case "turnRate": return intent.getTurnRate();
            case "gunTurnRate": return intent.getGunTurnRate();
            case "radarTurnRate": return intent.getRadarTurnRate();
            case "getGunTurnRate": return internals.getGunTurnRate();
            case "getRadarTurnRate": return internals.getRadarTurnRate();
            case "targetSpeed": return intent.getTargetSpeed();
            case "maxSpeed": return internals.getMaxSpeed();
            case "maxTurnRate": return internals.getMaxTurnRate();
        }
        // Fallback: try to get property from lastActionValue (e.g., BotInfo or Color fields)
        if (lastActionValue != null) {
            try {
                if (lastActionValue instanceof Color) {
                    Color c = (Color) lastActionValue;
                    switch (key) {
                        case "r": return c.getR();
                        case "g": return c.getG();
                        case "b": return c.getB();
                        case "a": return c.getA();
                    }
                }
                if (lastActionValue instanceof BotInfo) {
                    BotInfo info = (BotInfo) lastActionValue;
                    switch (key) {
                        case "name": return info.getName();
                        case "version": return info.getVersion();
                        case "authors": return info.getAuthors();
                        case "countryCodes": return info.getCountryCodes();
                    }
                }
            } catch (Exception e) {
                // ignore
            }
        }
        return null;
    }

    private Object parseArg(Object arg) {
        if ("NaN".equals(arg)) return Double.NaN;
        if ("Infinity".equals(arg)) return Double.POSITIVE_INFINITY;
        if ("-Infinity".equals(arg)) return Double.NEGATIVE_INFINITY;
        if (arg instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) arg;
            if (map.containsKey("r") && map.containsKey("g") && map.containsKey("b")) {
                int r = ((Number) map.get("r")).intValue();
                int g = ((Number) map.get("g")).intValue();
                int b = ((Number) map.get("b")).intValue();
                int a = map.containsKey("a") ? ((Number) map.get("a")).intValue() : 255;
                return Color.fromRgba(r, g, b, a);
            }
        }
        return arg;
    }

    private Object getStaticField(Class<?> clazz, String fieldName) {
        String normalized = fieldName.replace("Event", "").replaceAll("([a-z])([A-Z])", "$1_$2").toUpperCase();
        try {
            Field field = clazz.getField(normalized);
            return field.get(null);
        } catch (NoSuchFieldException e) {
            try {
                Field field = clazz.getField(fieldName);
                return field.get(null);
            } catch (Exception e2) {
                return null;
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private BotEvent createEvent(String eventName) {
        switch (eventName) {
            case "BotDeathEvent": return new BotDeathEvent(0, 0);
            case "WonRoundEvent": return new WonRoundEvent(0);
            case "SkippedTurnEvent": return new SkippedTurnEvent(0);
            case "BotHitBotEvent": return new HitBotEvent(0, 0, 0, 0, 0, false);
            case "BotHitWallEvent": return new HitWallEvent(0);
            case "BulletFiredEvent": return new BulletFiredEvent(0, new BulletState(0, 0, 0, 0, 0, 0, null));
            case "BulletHitBotEvent": return new BulletHitBotEvent(0, 0, new BulletState(0, 0, 0, 0, 0, 0, null), 0, 0);
            case "BulletHitBulletEvent": return new BulletHitBulletEvent(0, new BulletState(0, 0, 0, 0, 0, 0, null), new BulletState(0, 0, 0, 0, 0, 0, null));
            case "BulletHitWallEvent": return new BulletHitWallEvent(0, new BulletState(0, 0, 0, 0, 0, 0, null));
            case "HitByBulletEvent": return new HitByBulletEvent(0, new BulletState(0, 0, 0, 0, 0, 0, null), 0, 0);
            case "ScannedBotEvent": return new ScannedBotEvent(0, 0, 0, 0, 0, 0, 0, 0);
            case "CustomEvent": return new CustomEvent(0, new Condition("test") { @Override public boolean test() { return true; } });
            case "TeamMessageEvent": return new TeamMessageEvent(0, "test", 0);
            case "TickEvent": return new TickEvent(0, 0, null, Collections.emptyList(), Collections.emptyList());
            case "DeathEvent": return new DeathEvent(0);
            case "HitWallEvent": return new HitWallEvent(0);
            case "HitBotEvent": return new HitBotEvent(0, 0, 0, 0, 0, false);
            default: throw new IllegalArgumentException("Unknown event: " + eventName);
        }
    }

    private BotEvent createEventAt(String eventName, int turnNumber, int sequence) {
        switch (eventName) {
            case "WonRoundEvent":   return new WonRoundEvent(turnNumber);
            case "DeathEvent":      return new DeathEvent(turnNumber);
            case "ScannedBotEvent": return new ScannedBotEvent(turnNumber, 0, 0, 0, 0, 0, 0, 0);
            case "SkippedTurnEvent":return new SkippedTurnEvent(turnNumber);
            case "HitWallEvent":    return new HitWallEvent(turnNumber);
            case "BotDeathEvent":   return new BotDeathEvent(turnNumber, 0);
            case "TeamMessageEvent":return new TeamMessageEvent(turnNumber, String.valueOf(sequence), 0);
            case "TickEvent":       return new TickEvent(turnNumber, 0, null, Collections.emptyList(), Collections.emptyList());
            default: throw new IllegalArgumentException("Unknown event for scenario: " + eventName);
        }
    }

    private void executeBotDefault(TestCase testCase) {
        BaseBot bot = new BotDefaultStub();
        applyInitialPositionSetup(bot, testCase);
        if (testCase.expected.containsKey("throws")) {
            assertThrows(BotException.class, () -> callBotDefaultMethod(bot, testCase.method));
        } else {
            Object result = callBotDefaultMethod(bot, testCase.method);
            if (testCase.expected.containsKey("returns")) {
                Object expected = parseArg(testCase.expected.get("returns"));
                if (expected instanceof Number && result instanceof Number) {
                    assertThat(((Number) result).doubleValue()).isEqualTo(((Number) expected).doubleValue());
                } else {
                    assertThat(result).isEqualTo(expected);
                }
            } else if (testCase.expected.containsKey("returnsEmpty")) {
                assertThat((Collection<?>) result).isEmpty();
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void applyInitialPositionSetup(BaseBot bot, TestCase testCase) {
        if (testCase.setup == null || !testCase.setup.containsKey("initialPosition")) return;
        var values = (Map<String, Object>) testCase.setup.get("initialPosition");
        var initialPosition = new InitialPosition(
                toDouble(values.get("x")), toDouble(values.get("y")), toDouble(values.get("direction")));
        try {
            var setter = BaseBotInternals.class.getDeclaredMethod("setInitialPosition", InitialPosition.class);
            setter.setAccessible(true);
            var field = BaseBot.class.getDeclaredField("baseBotInternals");
            field.setAccessible(true);
            setter.invoke(field.get(bot), initialPosition);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not apply initialPosition setup", e);
        }
    }

    private static Double toDouble(Object value) {
        return value == null ? null : ((Number) value).doubleValue();
    }

    private static Object callBotDefaultMethod(BaseBot bot, String method) {
        switch (method) {
            case "getMyId":                  return bot.getMyId();
            case "getVariant":               return bot.getVariant();
            case "getVersion":               return bot.getVersion();
            case "getEnergy":                return bot.getEnergy();
            case "getX":                     return bot.getX();
            case "getY":                     return bot.getY();
            case "getDirection":             return bot.getDirection();
            case "getGunDirection":          return bot.getGunDirection();
            case "getRadarDirection":        return bot.getRadarDirection();
            case "getSpeed":                 return bot.getSpeed();
            case "getGunHeat":               return bot.getGunHeat();
            case "getBulletStates":          return bot.getBulletStates();
            case "getEvents":                return bot.getEvents();
            case "getArenaWidth":            return bot.getArenaWidth();
            case "getArenaHeight":           return bot.getArenaHeight();
            case "getGameType":              return bot.getGameType();
            case "isAdjustGunForBodyTurn":   return bot.isAdjustGunForBodyTurn();
            case "isAdjustRadarForBodyTurn": return bot.isAdjustRadarForBodyTurn();
            case "isAdjustRadarForGunTurn":  return bot.isAdjustRadarForGunTurn();
            default: throw new UnsupportedOperationException("Unknown botDefault method: " + method);
        }
    }

    private static class BotDefaultStub extends BaseBot {
        BotDefaultStub() {
            super(BotInfo.builder()
                .setName("StubBot").setVersion("1.0").addAuthor("Author").addGameType("classic").build());
        }
    }

    private void executeScenario(TestCase testCase) {
        ScenarioBotStub botStub = new ScenarioBotStub();
        BotInfo botInfo = new BotInfo("dummy", "1.0", List.of("dummy"), null, null, null, null, null, null, null);
        BaseBotInternals internals = new BaseBotInternals(botStub, botInfo, URI.create("ws://localhost:7654"), null);
        EventQueue queue = new EventQueue(internals, internals.getBotEventHandlers());

        Map<Class<? extends BotEvent>, Integer> originalPriorities = new HashMap<>();
        try {
            runSteps(testCase.steps, queue, botStub, new int[1], originalPriorities);
        } finally {
            originalPriorities.forEach(EventPriorities::setPriority);
        }

        Map<String, Object> expectAfter = testCase.expectAfter;
        if (expectAfter.containsKey("dispatchOrder")) {
            @SuppressWarnings("unchecked")
            List<String> expectedOrder = (List<String>) expectAfter.get("dispatchOrder");
            List<BotEvent> fired = botStub.firedEvents;
            assertEquals(expectedOrder.size(), fired.size(), "Dispatch count mismatch");
            for (int i = 0; i < expectedOrder.size(); i++) {
                assertEquals(expectedOrder.get(i), fired.get(i).getClass().getSimpleName(),
                        "Event at index " + i + " mismatch");
            }
        }
        if (expectAfter.containsKey("dispatchedMessages")) {
            @SuppressWarnings("unchecked")
            List<String> expectedMessages = (List<String>) expectAfter.get("dispatchedMessages");
            List<Object> actualMessages = new ArrayList<>();
            for (BotEvent event : botStub.firedEvents) {
                if (event instanceof TeamMessageEvent) actualMessages.add(((TeamMessageEvent) event).getMessage());
            }
            assertEquals(expectedMessages, actualMessages, "Team message dispatch order mismatch");
        }
        if (expectAfter.containsKey("queueSize")) {
            int expectedSize = ((Number) expectAfter.get("queueSize")).intValue();
            int atTurn = expectAfter.containsKey("queueSizeAtTurn") ? ((Number) expectAfter.get("queueSizeAtTurn")).intValue() : 999;
            assertEquals(expectedSize, queue.getEvents(atTurn).size(), "Queue size mismatch");
        }
        if (expectAfter.containsKey("handlerTrace")) {
            assertEquals(expectAfter.get("handlerTrace"), botStub.trace, "Handler trace mismatch");
        }
    }

    private void runSteps(List<Map<String, Object>> steps, EventQueue queue, ScenarioBotStub botStub, int[] sequence,
                          Map<Class<? extends BotEvent>, Integer> originalPriorities) {
        for (Map<String, Object> step : steps) {
            String action = (String) step.get("action");
            if ("addEvent".equals(action)) {
                String eventType = (String) step.get("eventType");
                int turnNumber = ((Number) step.get("turnNumber")).intValue();
                int repeat = step.containsKey("repeat") ? ((Number) step.get("repeat")).intValue() : 1;
                for (int i = 0; i < repeat; i++) {
                    queue.addEvent(createEventAt(eventType, turnNumber, sequence[0]++));
                }
            } else if ("dispatchEvents".equals(action)) {
                queue.dispatchEvents(((Number) step.get("atTurn")).intValue());
            } else if ("dispatchLastEvents".equals(action)) {
                int atTurn = ((Number) step.get("atTurn")).intValue();
                queue.runOutsideHandler(() -> queue.dispatchEvents(atTurn));
            } else if ("stopped".equals(action)) {
                throw new ThreadInterruptedException();
            } else if ("clear".equals(action)) {
                queue.clear();
            } else if ("setInterruptible".equals(action)) {
                queue.setCurrentEventInterruptible((Boolean) step.get("interruptible"));
            } else if ("onEvent".equals(action)) {
                botStub.onNext.put((String) step.get("eventType"),
                        () -> runSteps(nestedSteps(step), queue, botStub, sequence, originalPriorities));
            } else if ("rescan".equals(action)) {
                queue.runInterruptibleBy(ScannedBotEvent.class,
                        () -> runSteps(nestedSteps(step), queue, botStub, sequence, originalPriorities));
            } else if ("setPriority".equals(action)) {
                Class<? extends BotEvent> eventClass = createEventAt((String) step.get("eventType"), 0, 0).getClass();
                originalPriorities.putIfAbsent(eventClass, EventPriorities.getPriority(eventClass));
                EventPriorities.setPriority(eventClass, ((Number) step.get("priority")).intValue());
            } else {
                throw new IllegalArgumentException("Unknown scenario action: " + action);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> nestedSteps(Map<String, Object> step) {
        return (List<Map<String, Object>>) step.get("steps");
    }

    private static class ScenarioBotStub extends TestBot {
        final List<BotEvent> firedEvents = new ArrayList<>();
        final List<String> trace = new ArrayList<>();
        final Map<String, Runnable> onNext = new HashMap<>();

        private void handle(BotEvent e) {
            firedEvents.add(e);
            String name = e.getClass().getSimpleName();
            trace.add("begin " + name + "@" + e.getTurnNumber());
            Runnable handler = onNext.remove(name);
            if (handler != null) handler.run();
            trace.add("end " + name + "@" + e.getTurnNumber());
        }

        @Override public void onTick(TickEvent e)                         { handle(e); }
        @Override public void onDeath(DeathEvent e)                       { handle(e); }
        @Override public void onBotDeath(BotDeathEvent e)                 { handle(e); }
        @Override public void onHitBot(HitBotEvent e)                     { handle(e); }
        @Override public void onHitWall(HitWallEvent e)                   { handle(e); }
        @Override public void onBulletFired(BulletFiredEvent e)           { handle(e); }
        @Override public void onHitByBullet(HitByBulletEvent e)           { handle(e); }
        @Override public void onBulletHit(BulletHitBotEvent e)            { handle(e); }
        @Override public void onBulletHitBullet(BulletHitBulletEvent e)   { handle(e); }
        @Override public void onBulletHitWall(BulletHitWallEvent e)       { handle(e); }
        @Override public void onScannedBot(ScannedBotEvent e)             { handle(e); }
        @Override public void onWonRound(WonRoundEvent e)                 { handle(e); }
        @Override public void onSkippedTurn(SkippedTurnEvent e)           { handle(e); }
        @Override public void onCustomEvent(CustomEvent e)                { handle(e); }
        @Override public void onTeamMessage(TeamMessageEvent e)           { handle(e); }
    }

    private static class TestBot implements IBaseBot {
        private double energy = 100.0;
        private double gunHeat = 0.0;
        private double direction = 0.0;

        void setEnergy(double energy) { this.energy = energy; }
        void setGunHeat(double gunHeat) { this.gunHeat = gunHeat; }
        void setDirection(double direction) { this.direction = direction; }

        @Override public double getEnergy() { return energy; }
        @Override public double getGunHeat() { return gunHeat; }
        @Override public double getDirection() { return direction; }
        
        // Math implementation from BaseBot
        @Override public double calcMaxTurnRate(double speed) {
            return Constants.MAX_TURN_RATE - 0.75 * Math.abs(MathUtil.clamp(speed, -Constants.MAX_SPEED, Constants.MAX_SPEED));
        }
        @Override public double calcBulletSpeed(double firepower) {
            return 20 - 3 * MathUtil.clamp(firepower, Constants.MIN_FIREPOWER, Constants.MAX_FIREPOWER);
        }
        @Override public double calcGunHeat(double firepower) {
            return 1 + (MathUtil.clamp(firepower, Constants.MIN_FIREPOWER, Constants.MAX_FIREPOWER) / 5);
        }
        
        // Dummy implementations for the rest
        @Override public void start() {}
        @Override public void go() {}
        @Override public int getMyId() { return 1; }
        @Override public String getVariant() { return ""; }
        @Override public String getVersion() { return ""; }
        @Override public String getGameType() { return ""; }
        @Override public int getArenaWidth() { return 800; }
        @Override public int getArenaHeight() { return 600; }
        @Override public int getNumberOfRounds() { return 1; }
        @Override public double getGunCoolingRate() { return 0.1; }
        @Override public int getMaxInactivityTurns() { return 450; }
        @Override public int getTurnTimeout() { return 30000; }
        @Override public int getTimeLeft() { return 0; }
        @Override public int getRoundNumber() { return 1; }
        @Override public int getTurnNumber() { return 1; }
        @Override public int getEnemyCount() { return 0; }
        @Override public boolean isDisabled() { return false; }
        @Override public double getX() { return 0; }
        @Override public double getY() { return 0; }
        @Override public double getGunDirection() { return 0; }
        @Override public double getRadarDirection() { return 0; }
        @Override public double getSpeed() { return 0; }
        @Override public Collection<BulletState> getBulletStates() { return Collections.emptyList(); }
        @Override public List<dev.robocode.tankroyale.botapi.events.BotEvent> getEvents() { return Collections.emptyList(); }
        @Override public void clearEvents() {}
        @Override public double getTurnRate() { return 0; }
        @Override public void setTurnRate(double turnRate) {}
        @Override public double getMaxTurnRate() { return 10; }
        @Override public void setMaxTurnRate(double maxTurnRate) {}
        @Override public double getGunTurnRate() { return 0; }
        @Override public void setGunTurnRate(double gunTurnRate) {}
        @Override public double getMaxGunTurnRate() { return 20; }
        @Override public void setMaxGunTurnRate(double maxGunTurnRate) {}
        @Override public double getRadarTurnRate() { return 0; }
        @Override public void setRadarTurnRate(double gunRadarTurnRate) {}
        @Override public double getMaxRadarTurnRate() { return 45; }
        @Override public void setMaxRadarTurnRate(double maxRadarTurnRate) {}
        @Override public double getTargetSpeed() { return 0; }
        @Override public void setTargetSpeed(double targetSpeed) {}
        @Override public double getMaxSpeed() { return 8; }
        @Override public void setMaxSpeed(double maxSpeed) {}
        @Override public boolean setFire(double firepower) { return false; }
        @Override public double getFirepower() { return 0; }
        @Override public void setRescan() {}
        @Override public void setFireAssist(boolean enable) {}
        @Override public void setInterruptible(boolean interruptible) {}
        @Override public void setAdjustGunForBodyTurn(boolean adjust) {}
        @Override public boolean isAdjustGunForBodyTurn() { return false; }
        @Override public void setAdjustRadarForBodyTurn(boolean adjust) {}
        @Override public boolean isAdjustRadarForBodyTurn() { return false; }
        @Override public void setAdjustRadarForGunTurn(boolean adjust) {}
        @Override public boolean isAdjustRadarForGunTurn() { return false; }
        @Override public boolean addCustomEvent(Condition condition) { return false; }
        @Override public boolean removeCustomEvent(Condition condition) { return false; }
        @Override public void setEventPriority(Class<? extends BotEvent> eventClass, int priority) {}
        @Override public int getEventPriority(Class<? extends BotEvent> eventClass) { return 0; }
        @Override public void setStop() {}
        @Override public void setStop(boolean overwrite) {}
        @Override public void setResume() {}
        @Override public Set<Integer> getTeammateIds() { return Collections.emptySet(); }
        @Override public String getBotName(int botId) { return null; }
        @Override public boolean isTeammate(int botId) { return false; }
        @Override public void broadcastTeamMessage(Object message) {}
        @Override public void broadcastTeamMessageBatch(Collection<?> messages) {}
        @Override public void sendTeamMessage(int teammateId, Object message) {}
        @Override public void sendTeamMessageBatch(int teammateId, Collection<?> messages) {}
        @Override public boolean isStopped() { return false; }
        @Override public Color getBodyColor() { return null; }
        @Override public void setBodyColor(Color color) {}
        @Override public Color getTurretColor() { return null; }
        @Override public void setTurretColor(Color color) {}
        @Override public Color getRadarColor() { return null; }
        @Override public void setRadarColor(Color color) {}
        @Override public Color getBulletColor() { return null; }
        @Override public void setBulletColor(Color color) {}
        @Override public Color getScanColor() { return null; }
        @Override public void setScanColor(Color color) {}
        @Override public Color getTracksColor() { return null; }
        @Override public void setTracksColor(Color color) {}
        @Override public Color getGunColor() { return null; }
        @Override public void setGunColor(Color color) {}
        @Override public boolean isDebuggingEnabled() { return false; }
        @Override public dev.robocode.tankroyale.botapi.graphics.IGraphics getGraphics() { return null; }
        @Override public void onConnected(dev.robocode.tankroyale.botapi.events.ConnectedEvent connectedEvent) {}
        @Override public void onDisconnected(dev.robocode.tankroyale.botapi.events.DisconnectedEvent disconnectedEvent) {}
        @Override public void onConnectionError(dev.robocode.tankroyale.botapi.events.ConnectionErrorEvent connectionErrorEvent) {}
        @Override public void onGameStarted(dev.robocode.tankroyale.botapi.events.GameStartedEvent gameStatedEvent) {}
        @Override public void onGameEnded(dev.robocode.tankroyale.botapi.events.GameEndedEvent gameEndedEvent) {}
        @Override public void onRoundStarted(dev.robocode.tankroyale.botapi.events.RoundStartedEvent roundStartedEvent) {}
        @Override public void onRoundEnded(dev.robocode.tankroyale.botapi.events.RoundEndedEvent roundEndedEvent) {}
        @Override public void onTick(dev.robocode.tankroyale.botapi.events.TickEvent tickEvent) {}
        @Override public void onBotDeath(dev.robocode.tankroyale.botapi.events.BotDeathEvent botDeathEvent) {}
        @Override public void onDeath(dev.robocode.tankroyale.botapi.events.DeathEvent deathEvent) {}
        @Override public void onHitBot(dev.robocode.tankroyale.botapi.events.HitBotEvent botHitBotEvent) {}
        @Override public void onHitWall(dev.robocode.tankroyale.botapi.events.HitWallEvent botHitWallEvent) {}
        @Override public void onBulletFired(dev.robocode.tankroyale.botapi.events.BulletFiredEvent bulletFiredEvent) {}
        @Override public void onHitByBullet(dev.robocode.tankroyale.botapi.events.HitByBulletEvent hitByBulletEvent) {}
        @Override public void onBulletHit(dev.robocode.tankroyale.botapi.events.BulletHitBotEvent bulletHitBotEvent) {}
        @Override public void onBulletHitBullet(dev.robocode.tankroyale.botapi.events.BulletHitBulletEvent bulletHitBulletEvent) {}
        @Override public void onBulletHitWall(dev.robocode.tankroyale.botapi.events.BulletHitWallEvent bulletHitWallEvent) {}
        @Override public void onScannedBot(dev.robocode.tankroyale.botapi.events.ScannedBotEvent scannedBotEvent) {}
    }
}
