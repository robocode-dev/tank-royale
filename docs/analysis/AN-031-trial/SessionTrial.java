// A throwaway local service for the trial of who owns each bot. Not product code.
//
// It starts bot programs and asks the server to start and stop the battle. The battle itself always runs on the server.
// The same session runs on two launchers:
//   extended - the process manager of the booter in this same process, as if the booter coordinated the battle itself
//   separate - a booter of its own as a child process, which is told what to do through its standard input
//
//   java -cp <booter all jar>;<server all jar> SessionTrial.java <extended|separate> <http port> <server url> <controller secret> <bot secret> <booter jar>
import com.google.gson.*;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;

public class SessionTrial {
    static final Gson GSON = new Gson();
    static final PrintStream OUT = System.out;

    interface Launcher {
        void boot(Path dir);
        void stop(long pid);
    }

    /** Pids this service started and that have not ended, and the folder of each. Both launchers report the same lines. */
    static final Map<Long, String> owned = new ConcurrentHashMap<>();
    static final List<String> exited = new CopyOnWriteArrayList<>();
    static final List<String> launcherLines = new CopyOnWriteArrayList<>();

    static void onLauncherLine(String line) {
        launcherLines.add(line);
        if (line.startsWith("stopped ") || line.startsWith("exited ")) {
            String dir = owned.remove(Long.parseLong(line.substring(line.indexOf(' ') + 1).trim()));
            if (line.startsWith("exited ") && dir != null) exited.add(dir);
        } else if (line.matches("\\d+;.*")) {
            owned.put(Long.parseLong(line.substring(0, line.indexOf(';'))), line.substring(line.indexOf(';') + 1));
        }
    }

    static Launcher extended(String url, String secret) throws Exception {
        System.setProperty("server.url", url);
        System.setProperty("server.secret", secret);
        System.setOut(new PrintStream(new OutputStream() {
            final ByteArrayOutputStream line = new ByteArrayOutputStream();
            @Override public synchronized void write(int b) {
                if (b == '\n') { onLauncherLine(line.toString(StandardCharsets.UTF_8).trim()); line.reset(); } else line.write(b);
            }
        }, true));
        var manager = new dev.robocode.tankroyale.booter.process.ProcessManager();
        manager.registerShutdownHook();
        var reader = new dev.robocode.tankroyale.booter.commands.BootCommand(manager);
        var entry = Class.forName("dev.robocode.tankroyale.booter.commands.Command").getDeclaredMethod("getBootEntry", Path.class);
        entry.setAccessible(true);
        return new Launcher() {
            public void boot(Path dir) {
                manager.createBotProcess(dir, path -> {
                    try { return (dev.robocode.tankroyale.booter.model.BootEntry) entry.invoke(reader, path); }
                    catch (Exception e) { throw new RuntimeException(e); }
                });
            }
            public void stop(long pid) { manager.stopBotProcess(pid); }
        };
    }

    static Launcher separate(String url, String secret, String booterJar) throws Exception {
        var process = new ProcessBuilder(ProcessHandle.current().info().command().orElse("java"),
            "-Dserver.url=" + url, "-Dserver.secret=" + secret, "-jar", booterJar, "boot").redirectError(ProcessBuilder.Redirect.DISCARD).start();
        booterPid = process.pid();
        var commands = new PrintStream(process.getOutputStream(), true);
        var thread = new Thread(() -> process.inputReader().lines().forEach(SessionTrial::onLauncherLine));
        thread.setDaemon(true);
        thread.start();
        return new Launcher() {
            public void boot(Path dir) { commands.println("boot " + dir); }
            public void stop(long pid) { commands.println("stop " + pid); }
        };
    }

    static long booterPid = -1;
    static Launcher launcher;
    static WebSocket server;
    static volatile List<JsonObject> connected = List.of();
    static final BlockingQueue<String> gameEvents = new LinkedBlockingQueue<>();

    // ---- the battle session -------------------------------------------------------------------------------------------

    static volatile String state = "idle", problem = "", arrivalWouldPick = "", processPicked = "";
    static volatile boolean cancelled;
    static volatile JsonElement results = JsonNull.INSTANCE;

    static String address(JsonObject bot) { return bot.get("host").getAsString() + ":" + bot.get("port").getAsInt(); }

    static synchronized boolean start(JsonObject request) {
        if (state.equals("starting") || state.equals("running")) return false;
        state = "starting"; problem = ""; cancelled = false; results = JsonNull.INSTANCE; arrivalWouldPick = ""; processPicked = "";
        exited.clear(); gameEvents.clear();
        new Thread(() -> {
            try { play(request); } catch (Exception e) { state = "failed"; problem = String.valueOf(e.getMessage()); }
            stopOwned();
        }).start();
        return true;
    }

    static void play(JsonObject request) throws Exception {
        var before = connected.stream().map(SessionTrial::address).collect(Collectors.toSet());
        var chosen = new ArrayList<String>();
        var folders = new ArrayList<Path>();
        for (var one : request.getAsJsonArray("participants")) {
            var participant = one.getAsJsonObject();
            if (participant.has("folder")) folders.add(Path.of(participant.get("folder").getAsString()));
            else if (before.contains(participant.get("address").getAsString())) chosen.add(participant.get("address").getAsString());
            else throw new IllegalStateException("no connected bot at " + participant.get("address").getAsString());
        }
        folders.forEach(launcher::boot);

        // Wait for the launched bots. Arrival trusts any newcomer, as the Battle Runner does for a name it expects. Process asks who owns the connection.
        var names = folders.stream().map(f -> f.getFileName().toString()).collect(Collectors.toSet());
        long limit = System.currentTimeMillis() + 20_000;
        List<String> mine = List.of();
        while (mine.size() < folders.size()) {
            if (cancelled) { state = "cancelled"; return; }
            if (!exited.isEmpty()) throw new IllegalStateException("ended before it connected: " + exited);
            if (System.currentTimeMillis() > limit) throw new IllegalStateException("not connected in time");
            var newcomers = connected.stream().filter(b -> !before.contains(address(b)) && names.contains(b.get("name").getAsString())).collect(Collectors.toList());
            if (newcomers.size() >= folders.size() && arrivalWouldPick.isEmpty())
                arrivalWouldPick = newcomers.stream().limit(folders.size()).map(SessionTrial::address).collect(Collectors.joining(","));
            if (!newcomers.isEmpty()) {
                var owners = connectionOwners();
                mine = newcomers.stream().filter(b -> isOwned(owners.get(b.get("port").getAsInt()))).map(SessionTrial::address).collect(Collectors.toList());
            }
            if (mine.size() < folders.size()) Thread.sleep(50);
        }
        processPicked = String.join(",", mine);
        chosen.addAll(mine);

        var start = new JsonObject();
        start.addProperty("type", "StartGame");
        start.add("gameSetup", request.get("gameSetup"));
        var addresses = new JsonArray();
        for (String a : chosen) {
            var o = new JsonObject();
            o.addProperty("host", a.substring(0, a.lastIndexOf(':')));
            o.addProperty("port", Integer.parseInt(a.substring(a.lastIndexOf(':') + 1)));
            addresses.add(o);
        }
        start.add("botAddresses", addresses);
        server.sendText(GSON.toJson(start), true).join();
        while (true) {
            String event = gameEvents.poll(50, TimeUnit.MILLISECONDS);
            if ("started".equals(event)) state = "running";
            if ("ended".equals(event)) { state = "ended"; return; }
            if ("aborted".equals(event)) { state = cancelled ? "cancelled" : "aborted"; return; }
            if (cancelled && state.equals("running")) { server.sendText("{\"type\":\"StopGame\"}", true).join(); state = "stopping"; }
        }
    }

    static void stopOwned() { owned.keySet().forEach(launcher::stop); }

    /** The process that holds each local port, as Windows tells it. */
    static Map<Integer, Long> connectionOwners() throws IOException {
        var result = new HashMap<Integer, Long>();
        var process = new ProcessBuilder("netstat", "-ano").start();
        try (var reader = process.inputReader()) {
            reader.lines().map(l -> l.trim().split("\\s+")).filter(p -> p.length == 5 && p[0].equals("TCP") && p[3].equals("ESTABLISHED"))
                .forEach(p -> result.put(Integer.parseInt(p[1].substring(p[1].lastIndexOf(':') + 1)), Long.parseLong(p[4])));
        }
        return result;
    }

    /** Whether a process is one this service started, or comes from one: the script that starts a bot is its parent. */
    static boolean isOwned(Long pid) {
        var handle = pid == null ? Optional.<ProcessHandle>empty() : ProcessHandle.of(pid);
        for (; handle.isPresent(); handle = handle.get().parent()) if (owned.containsKey(handle.get().pid())) return true;
        return false;
    }

    // ---- the server connection ----------------------------------------------------------------------------------------

    static void connect(String url, String secret) {
        server = HttpClient.newHttpClient().newWebSocketBuilder().buildAsync(URI.create(url), new WebSocket.Listener() {
            final StringBuilder text = new StringBuilder();
            @Override public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
                text.append(data);
                if (last) { onMessage(socket, JsonParser.parseString(text.toString()).getAsJsonObject(), secret); text.setLength(0); }
                socket.request(1);
                return null;
            }
        }).join();
    }

    static void onMessage(WebSocket socket, JsonObject message, String secret) {
        switch (message.get("type").getAsString()) {
            case "ServerHandshake":
                var hello = new JsonObject();
                hello.addProperty("type", "ControllerHandshake");
                hello.add("sessionId", message.get("sessionId"));
                hello.addProperty("name", "Local service trial");
                hello.addProperty("version", "1");
                hello.addProperty("secret", secret);
                socket.sendText(GSON.toJson(hello), true);
                break;
            case "BotListUpdate":
                connected = StreamSupport.stream(message.getAsJsonArray("bots").spliterator(), false).map(JsonElement::getAsJsonObject).collect(Collectors.toList());
                break;
            case "GameStartedEventForObserver": gameEvents.add("started"); break;
            case "GameAbortedEvent": gameEvents.add("aborted"); break;
            case "GameEndedEventForObserver": results = message.get("results"); gameEvents.add("ended"); break;
            default:
        }
    }

    // ---- the operations -----------------------------------------------------------------------------------------------

    static JsonObject status() {
        var status = new JsonObject();
        status.addProperty("state", state);
        status.addProperty("problem", problem);
        status.add("owned", GSON.toJsonTree(new TreeMap<>(owned)));
        status.add("connected", GSON.toJsonTree(connected.stream().map(b -> b.get("name").getAsString() + "@" + address(b)).collect(Collectors.toList())));
        status.addProperty("arrivalWouldPick", arrivalWouldPick);
        status.addProperty("processPicked", processPicked);
        status.addProperty("booterPid", booterPid);
        status.add("results", results);
        status.add("launcherLines", GSON.toJsonTree(launcherLines));
        return status;
    }

    static final String PAGE = "<!doctype html><title>Trial</title><button id=stop onclick=\"call('stop')\">Stop</button><script>"
        + "const call=(what,body)=>fetch('/'+what,{method:'POST',body:JSON.stringify(body??{})}).then(r=>r.status)</script>";

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(args[1]);
        launcher = args[0].equals("extended") ? extended(args[2], args[4]) : separate(args[2], args[4], args[5]);
        connect(args[2], args[3]);
        var hosts = Set.of("localhost:" + port, "127.0.0.1:" + port);
        // Only this machine can reach the loopback address.
        var http = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        http.setExecutor(Executors.newCachedThreadPool());
        http.createContext("/", exchange -> {
            var headers = exchange.getRequestHeaders();
            String host = headers.getFirst("Host"), origin = headers.getFirst("Origin"), site = headers.getFirst("Sec-Fetch-Site");
            byte[] sent = exchange.getRequestBody().readAllBytes(); // read also when it is refused, or the caller sees a broken connection
            int code = 200;
            String answer, type = "application/json", path = exchange.getRequestURI().getPath();
            // The host check stops a foreign name that was made to point at this machine, the origin check stops a page from elsewhere.
            if (host == null || !hosts.contains(host) || (origin != null && !origin.equals("http://" + host)) || "cross-site".equals(site) || "same-site".equals(site)) {
                code = 403; answer = "{\"error\":\"not from here\"}";
            } else if (path.equals("/")) {
                answer = PAGE; type = "text/html";
            } else if (path.equals("/status")) {
                answer = GSON.toJson(status());
            } else if (!exchange.getRequestMethod().equals("POST")) {
                code = 405; answer = "{}";
            } else {
                var body = JsonParser.parseString(new String(sent, StandardCharsets.UTF_8)).getAsJsonObject();
                answer = "{}";
                if (path.equals("/start")) code = start(body) ? 202 : 409;
                else if (path.equals("/stop")) { cancelled = true; code = 202; }
                else if (path.equals("/stop-bot")) {
                    long pid = body.get("pid").getAsLong();
                    if (owned.containsKey(pid)) launcher.stop(pid); else code = 403;
                } else if (path.equals("/stop-bot-unchecked")) launcher.stop(body.get("pid").getAsLong()); // what the booter itself refuses
                else code = 404;
            }
            byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", type);
            exchange.sendResponseHeaders(code, bytes.length);
            try (var out = exchange.getResponseBody()) { out.write(bytes); }
        });
        http.start();
        OUT.println("ready " + ProcessHandle.current().pid());
    }
}
