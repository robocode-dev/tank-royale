package dev.robocode.tankroyale.botapi.internal;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.robocode.tankroyale.botapi.*;
import dev.robocode.tankroyale.botapi.events.ConnectedEvent;
import dev.robocode.tankroyale.botapi.events.ConnectionErrorEvent;
import dev.robocode.tankroyale.botapi.events.DisconnectedEvent;
import dev.robocode.tankroyale.botapi.events.GameEndedEvent;
import dev.robocode.tankroyale.botapi.events.GameStartedEvent;
import dev.robocode.tankroyale.botapi.events.RoundEndedEvent;
import dev.robocode.tankroyale.botapi.events.SkippedTurnEvent;
import dev.robocode.tankroyale.botapi.internal.json.JsonConverter;
import dev.robocode.tankroyale.botapi.mapper.EventMapper;
import dev.robocode.tankroyale.botapi.mapper.GameSetupMapper;
import dev.robocode.tankroyale.schema.BotReady;
import dev.robocode.tankroyale.schema.BotName;
import dev.robocode.tankroyale.schema.GameEndedEventForBot;
import dev.robocode.tankroyale.schema.GameStartedEventForBot;
import dev.robocode.tankroyale.schema.Message;
import dev.robocode.tankroyale.schema.RoundEndedEventForBot;
import dev.robocode.tankroyale.schema.RoundStartedEvent;
import dev.robocode.tankroyale.schema.TickEventForBot;
import dev.robocode.tankroyale.schema.ServerHandshake;

import java.net.URI;
import java.net.http.WebSocket;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;

import static dev.robocode.tankroyale.botapi.mapper.ResultsMapper.map;

final class WebSocketHandler implements WebSocket.Listener {

    private final BaseBotInternals baseBotInternals;
    private final URI serverUrl;
    private final String serverSecret;
    private final IBaseBot baseBot;
    private final BotInfo botInfo;
    private final BotEventHandlers botEventHandlers;
    private final InternalEventHandlers internalEventHandlers;
    private final CountDownLatch closedLatch;

    private WebSocket socket;
    private final StringBuilder payload = new StringBuilder();

    WebSocketHandler(
            BaseBotInternals baseBotInternals,
            URI serverUrl,
            String serverSecret,
            IBaseBot baseBot,
            BotInfo botInfo,
            BotEventHandlers botEventHandlers,
            InternalEventHandlers internalEventHandlers,
            CountDownLatch closedLatch) {
        this.baseBotInternals = baseBotInternals;
        this.serverUrl = serverUrl;
        this.serverSecret = serverSecret;
        this.baseBot = baseBot;
        this.botInfo = botInfo;
        this.botEventHandlers = botEventHandlers;
        this.internalEventHandlers = internalEventHandlers;
        this.closedLatch = closedLatch;
    }

    @Override
    public void onOpen(WebSocket websocket) {
        this.socket = websocket; // To prevent null pointer exception
        baseBotInternals.setSocket(websocket); // Before any message can start the bot

        publishOutsideTurn(botEventHandlers.onConnected, new ConnectedEvent(serverUrl));
        WebSocket.Listener.super.onOpen(websocket);
    }

    @Override
    public CompletionStage<?> onClose(WebSocket websocket, int statusCode, String reason) {
        var disconnectedEvent = new DisconnectedEvent(serverUrl, true, statusCode, reason);

        publishOutsideTurn(botEventHandlers.onDisconnected, disconnectedEvent);
        internalEventHandlers.onDisconnected.publish(disconnectedEvent); // triggers stopThread()

        // The bot thread no longer owns the round after stopThread(), so drain its final-tick
        // events here — otherwise they are lost.
        baseBotInternals.flushFinalTurnEvents();

        closedLatch.countDown();
        return null;
    }

    @Override
    public void onError(WebSocket websocket, Throwable error) {
        publishOutsideTurn(botEventHandlers.onConnectionError, new ConnectionErrorEvent(serverUrl, error));

        // No more messages arrive after an error, so the bot must stop as it does when disconnected
        baseBotInternals.stopThread();
        baseBotInternals.flushFinalTurnEvents();

        closedLatch.countDown();
    }

    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        payload.append(data);
        if (last) {
            JsonObject jsonMsg = JsonConverter.fromJson(payload.toString(), JsonObject.class);
            payload.delete(0, payload.length()); // clear payload buffer

            JsonElement jsonType = jsonMsg.get("type");
            if (jsonType != null) {
                String type = jsonType.getAsString();
                dev.robocode.tankroyale.schema.Message.Type messageType;
                try {
                    messageType = dev.robocode.tankroyale.schema.Message.Type.fromValue(type);
                } catch (IllegalArgumentException ex) {
                    throw new BotException("Unsupported WebSocket message type: " + type);
                }
                switch (messageType) {
                    case TICK_EVENT_FOR_BOT:
                        handleTick(jsonMsg);
                        break;
                    case ROUND_STARTED_EVENT:
                        handleRoundStarted(jsonMsg);
                        break;
                    case ROUND_ENDED_EVENT_FOR_BOT:
                        handleRoundEnded(jsonMsg);
                        break;
                    case GAME_STARTED_EVENT_FOR_BOT:
                        handleGameStarted(jsonMsg);
                        break;
                    case GAME_ENDED_EVENT_FOR_BOT:
                        handleGameEnded(jsonMsg);
                        break;
                    case SKIPPED_TURN_EVENT:
                        handleSkippedTurn(jsonMsg);
                        break;
                    case SERVER_HANDSHAKE:
                        handleServerHandshake(jsonMsg);
                        break;
                    case GAME_ABORTED_EVENT:
                        handleGameAborted();
                        break;
                    default:
                        throw new BotException("Unsupported WebSocket message type: " + type);
                }
            }
        }
        return WebSocket.Listener.super.onText(webSocket, data, last);
    }

    /**
     * Calls the bot's handler for an event that does not belong to a turn. When there is no turn left to wait for,
     * a blocking call ends the handler with an exception. It must not reach the WebSocket, which would stop delivering
     * messages to the bot.
     */
    private static <T> void publishOutsideTurn(EventHandler<T> handler, T event) {
        try {
            handler.publish(event);
        } catch (ThreadInterruptedException ignored) {
            // Only the handler ends
        }
    }

    private void handleTick(JsonObject jsonMsg) {
        boolean disabled = baseBotInternals.isEventHandlingDisabled();
        if (disabled) return;

        baseBotInternals.setTickStartNanoTime(System.nanoTime());

        var tickEventForBot = JsonConverter.fromJson(jsonMsg, TickEventForBot.class);

        var mappedTickEvent = EventMapper.map(tickEventForBot, baseBot);

        baseBotInternals.addEventsFromTick(mappedTickEvent);

        baseBotInternals.setTickEvent(mappedTickEvent);
        baseBotInternals.addTurnMade(tickEventForBot.getGunTurnMade(), tickEventForBot.getRadarTurnMade());

        mappedTickEvent.getEvents().forEach(internalEventHandlers::fireEvent);

        // Trigger next turn (not tick-event!)
        internalEventHandlers.onNextTurn.publish(mappedTickEvent);
    }

    private void handleRoundStarted(JsonObject jsonMsg) {
        var schemaEvent = JsonConverter.fromJson(jsonMsg, RoundStartedEvent.class);

        var mappedRoundStartedEvent = new dev.robocode.tankroyale.botapi.events.RoundStartedEvent(schemaEvent.getRoundNumber());

        internalEventHandlers.onRoundStarted.publish(mappedRoundStartedEvent);
        publishOutsideTurn(botEventHandlers.onRoundStarted, mappedRoundStartedEvent);
    }

    private void handleRoundEnded(JsonObject jsonMsg) {
        var schemaEvent = JsonConverter.fromJson(jsonMsg, RoundEndedEventForBot.class);

        var mappedRoundEndedEvent = new RoundEndedEvent(
                schemaEvent.getRoundNumber(), schemaEvent.getTurnNumber(),
                schemaEvent.getResults() != null ? map(schemaEvent.getResults()) : null);

        publishOutsideTurn(botEventHandlers.onRoundEnded, mappedRoundEndedEvent);
        internalEventHandlers.onRoundEnded.publish(mappedRoundEndedEvent); // triggers stopThread()

        // Dispatch any queued events (e.g. WonRoundEvent from the last tick). Bot thread is now
        // stopped so there is no concurrent dispatch race. Must run before ROUND_STARTED clears
        // the event queue.
        baseBotInternals.flushFinalTurnEvents();

        // Transfer any remaining stdout/stderr from event handlers (e.g. onWonRound) before the round ends
        baseBotInternals.transferStdOutToBotIntent();
    }

    private void handleGameStarted(JsonObject jsonMsg) {
        var gameStartedEventForBot = JsonConverter.fromJson(jsonMsg, GameStartedEventForBot.class);

        baseBotInternals.prepareNewGame();

        baseBotInternals.setMyId(gameStartedEventForBot.getMyId());

        Set<Integer> teammateIds = gameStartedEventForBot.getTeammateIds() == null ?
                Set.of() : new HashSet<>(gameStartedEventForBot.getTeammateIds());
        baseBotInternals.setTeammateIds(teammateIds);

        Map<Integer, String> botNames = new HashMap<>();
        if (gameStartedEventForBot.getBotNames() != null) {
            for (BotName botName : gameStartedEventForBot.getBotNames()) {
                botNames.put(botName.getBotId(), botName.getName());
            }
        }
        baseBotInternals.setBotNames(botNames);

        baseBotInternals.setGameSetup(GameSetupMapper.map(gameStartedEventForBot.getGameSetup()));

        InitialPosition initialPosition = new InitialPosition(
                gameStartedEventForBot.getStartX(),
                gameStartedEventForBot.getStartY(),
                gameStartedEventForBot.getStartDirection());
        baseBotInternals.setInitialPosition(initialPosition);

        publishOutsideTurn(botEventHandlers.onGameStarted,
                new GameStartedEvent(gameStartedEventForBot.getMyId(), initialPosition, baseBotInternals.getGameSetup()));

        // Send ready signal
        var ready = new BotReady();
        ready.setType(Message.Type.BOT_READY);

        String msg = JsonConverter.toJson(ready);
        socket.sendText(msg, true);
    }

    private void handleGameEnded(JsonObject jsonMsg) {
        // Send the game ended event
        var gameEndedEventForBot = JsonConverter.fromJson(jsonMsg, GameEndedEventForBot.class);

        var mappedGameEnded = new GameEndedEvent(
                gameEndedEventForBot.getNumberOfRounds(),
                map(gameEndedEventForBot.getResults()));

        publishOutsideTurn(botEventHandlers.onGameEnded, mappedGameEnded);
        internalEventHandlers.onGameEnded.publish(mappedGameEnded); // triggers stopThread()

        baseBotInternals.flushFinalTurnEvents();
    }

    private void handleGameAborted() {
        publishOutsideTurn(botEventHandlers.onGameAborted, null);
        internalEventHandlers.onGameAborted.publish(null); // triggers stopThread()

        baseBotInternals.flushFinalTurnEvents();
    }

    private void handleSkippedTurn(JsonObject jsonMsg) {
        var skippedTurnEvent = JsonConverter.fromJson(jsonMsg, dev.robocode.tankroyale.schema.SkippedTurnEvent.class);

        baseBotInternals.addEvent((SkippedTurnEvent) EventMapper.map(skippedTurnEvent, baseBot));
    }

    private void handleServerHandshake(JsonObject jsonMsg) {
        var serverHandshake = JsonConverter.fromJson(jsonMsg, ServerHandshake.class);
        baseBotInternals.setServerHandshake(serverHandshake);

        verifyServerVersionCompatibility(serverHandshake.getVersion());

        // Validate bot info before sending bot handshake
        validateBotInfo();

        // Reply by sending bot handshake
        var isDroid = baseBot instanceof Droid;
        var botHandshake = BotHandshakeFactory.create(serverHandshake.getSessionId(), botInfo, isDroid, serverSecret);
        String msg = JsonConverter.toJson(botHandshake);

        socket.sendText(msg, true);
    }

    /**
     * Verifies that the server uses a protocol version compatible with this Bot API.
     * Per SemVer, versions are compatible when the major versions are equal; for the 0.x range
     * anything may change between minor versions, so there the minor versions must be equal as
     * well. Without this check, an incompatible server and Bot API silently misinterpret each
     * other's messages, and the bot appears to join the battle but stands idle without ever
     * scoring.
     */
    private void verifyServerVersionCompatibility(String serverVersion) {
        var apiVersion = WebSocketHandler.class.getPackage().getImplementationVersion();
        var api = parseMajorMinorVersion(apiVersion);
        var server = parseMajorMinorVersion(serverVersion);
        if (api == null || server == null) {
            return; // a version is unavailable (e.g. running from class files); cannot verify
        }
        boolean incompatible = api[0] != server[0] || (api[0] == 0 && api[1] != server[1]);
        if (incompatible) {
            var message = String.format(
                    "Protocol version mismatch: Bot API version %s is not compatible with server version %s. " +
                            "The major versions must be equal (and the minor versions as well for major version 0).",
                    apiVersion, serverVersion);
            System.err.println(message);
            throw new BotException(message);
        }
    }

    private static int[] parseMajorMinorVersion(String version) {
        if (version == null) {
            return null;
        }
        var matcher = java.util.regex.Pattern.compile("^\\s*(\\d+)(?:\\.(\\d+))?").matcher(version);
        if (!matcher.find()) {
            return null;
        }
        var minor = matcher.group(2);
        return new int[]{Integer.parseInt(matcher.group(1)), minor == null ? 0 : Integer.parseInt(minor)};
    }

    private void validateBotInfo() {
        // If the bot is booted, botInfo might be partially filled by the booter
        // but the bot code must ensure name, version, and authors are present.
        if (isBlank(botInfo.getName())) {
            throwMissingPropertyException("name");
        }
        if (isBlank(botInfo.getVersion())) {
            throwMissingPropertyException("version");
        }
        if (botInfo.getAuthors() == null || botInfo.getAuthors().isEmpty() || isAllBlank(botInfo.getAuthors())) {
            throwMissingPropertyException("authors");
        }
    }

    private void throwMissingPropertyException(String propertyName) {
        throw new BotException(
                String.format("Required bot property '%s' is missing. " +
                        "This property is required in order for the bot to be recognized when booting it up and " +
                        "when it needs to join the game. You must set this property in your bot code " +
                        "or provide a .json configuration file.", propertyName));
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static boolean isAllBlank(Iterable<String> iterable) {
        for (String s : iterable) {
            if (!isBlank(s)) {
                return false;
            }
        }
        return true;
    }
}
