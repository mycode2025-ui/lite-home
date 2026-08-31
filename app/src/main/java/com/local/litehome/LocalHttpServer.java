package com.local.litehome;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A tiny hand-rolled HTTP server (no external dependencies, matching the rest of this project's
 * "roll your own minimal parser" style) that serves a single self-contained configuration page so
 * Lite Home's settings can be edited from a phone browser on the same LAN. It is only ever started
 * from {@link RemoteConfigActivity} while that screen is in the foreground, and every mutating call
 * must include the on-screen PIN, so nothing changes unless someone can both see the TV and reach it
 * over the local network.
 */
final class LocalHttpServer {
    static final String SHORTCUTS_FILE = "home_apps.conf";
    static final String CUSTOM_WALLPAPER_FILE = "wallpaper_custom.jpg";
    static final int PREFERRED_PORT = 8787;
    private static final int MAX_BODY_BYTES = 8 * 1024 * 1024; // 8 MB, generous for one photo.
    private static final int MAX_WALLPAPER_DIMENSION = 3840;

    private final Context appContext;
    private ServerSocket serverSocket;
    private Thread acceptThread;
    private volatile boolean running;
    private volatile String pin = "";
    private volatile int port;

    LocalHttpServer(Context context) {
        this.appContext = context.getApplicationContext();
    }

    synchronized boolean isRunning() {
        return running;
    }

    synchronized String pin() {
        return pin;
    }

    synchronized int port() {
        return port;
    }

    /** Binds an ephemeral local port and starts accepting connections. Returns the bound port. */
    synchronized int start() throws IOException {
        if (running) return port;
        pin = generatePin();
        serverSocket = bindServerSocket();
        port = serverSocket.getLocalPort();
        running = true;
        acceptThread = new Thread(this::acceptLoop, "litehome-webui-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
        return port;
    }

    private static ServerSocket bindServerSocket() throws IOException {
        try {
            ServerSocket preferred = new ServerSocket();
            preferred.setReuseAddress(true);
            preferred.bind(new InetSocketAddress(PREFERRED_PORT));
            return preferred;
        } catch (IOException ignored) {
            ServerSocket ephemeral = new ServerSocket();
            ephemeral.setReuseAddress(true);
            ephemeral.bind(new InetSocketAddress(0));
            return ephemeral;
        }
    }

    synchronized void stop() {
        running = false;
        pin = "";
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {}
        }
        serverSocket = null;
    }

    private void acceptLoop() {
        ServerSocket socket = serverSocket;
        while (running && socket != null) {
            try {
                Socket client = socket.accept();
                client.setSoTimeout(15_000);
                client.setTcpNoDelay(true);
                Thread worker = new Thread(() -> handleClient(client), "litehome-webui-client");
                worker.setDaemon(true);
                worker.start();
            } catch (IOException closed) {
                break; // Socket was closed by stop(), or a transient accept failure; either way exit.
            }
        }
    }

    private void handleClient(Socket socket) {
        try (Socket ignored = socket) {
            Request request = readRequest(socket.getInputStream());
            // Request is fully buffered; don't let later weather/app lookups abort the reply.
            socket.setSoTimeout(0);
            OutputStream out = socket.getOutputStream();
            if (request == null) {
                writeResponse(out, 400, "text/plain; charset=utf-8", bytes("Bad Request"));
                return;
            }
            try {
                route(request, out);
            } catch (Exception error) {
                writeJson(out, 500, "{\"error\":\"" + jsonEscape("处理失败，请稍后重试") + "\"}");
            }
        } catch (Exception error) {
            // Client already gone; avoid crashing the accept loop.
        }
    }

    private void route(Request request, OutputStream out) throws IOException {
        try {
            if ("GET".equals(request.method) && "/".equals(request.path)) {
                servePage(out);
            } else if ("GET".equals(request.method) && "/api/state".equals(request.path)) {
                requirePin(request);
                writeJson(out, 200, buildStateJson());
            } else if ("POST".equals(request.method) && "/api/number-key".equals(request.path)) {
                handleNumberKey(request, out);
            } else if ("POST".equals(request.method) && "/api/shortcut".equals(request.path)) {
                handleShortcut(request, out);
            } else if ("POST".equals(request.method) && "/api/weather".equals(request.path)) {
                handleWeather(request, out);
            } else if ("POST".equals(request.method) && "/api/wallpaper".equals(request.path)) {
                handleWallpaperSelect(request, out);
            } else if ("POST".equals(request.method) && "/api/wallpaper/upload".equals(request.path)) {
                handleWallpaperUpload(request, out);
            } else {
                writeJson(out, 404, "{\"error\":\"未知接口\"}");
            }
        } catch (ApiException apiError) {
            writeJson(out, apiError.status, "{\"error\":\"" + jsonEscape(apiError.getMessage()) + "\"}");
        }
    }

    private void servePage(OutputStream out) throws IOException {
        byte[] page = readRawResource();
        writeResponse(out, 200, "text/html; charset=utf-8", page);
    }

    private byte[] readRawResource() throws IOException {
        try (InputStream in = appContext.getResources().openRawResource(R.raw.remote_config);
             ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            byte[] chunk = new byte[4096];
            int read;
            while ((read = in.read(chunk)) != -1) buffer.write(chunk, 0, read);
            return buffer.toByteArray();
        }
    }

    private void requirePin(Request request) throws ApiException {
        String supplied = request.method.equals("GET")
                ? request.query.get("pin")
                : request.form().get("pin");
        String expected = pin;
        if (expected.isEmpty() || supplied == null || !expected.equals(supplied.trim())) {
            throw new ApiException(403, "PIN 码不正确");
        }
    }

    // ---------------------------------------------------------------- number key binding

    private void handleNumberKey(Request request, OutputStream out) throws IOException, ApiException {
        requirePin(request);
        Map<String, String> form = request.form();
        int digit = parseDigit(form.get("digit"));
        String pkg = orDefault(form.get("pkg"), "").trim();
        SharedPreferences preferences = preferences();
        if (pkg.isEmpty()) {
            preferences.edit().remove(NumberKeyMapping.prefKey(digit)).apply();
        } else {
            List<AppEntry> apps = AppCatalog.load(appContext);
            boolean installed = false;
            for (AppEntry app : apps) if (app.packageName.equals(pkg)) { installed = true; break; }
            if (!installed) throw new ApiException(400, "应用不存在或已卸载");
            preferences.edit().putString(NumberKeyMapping.prefKey(digit), pkg).apply();
        }
        writeJson(out, 200, "{\"ok\":true}");
    }

    // ---------------------------------------------------------------- home shortcuts

    private void handleShortcut(Request request, OutputStream out) throws IOException, ApiException {
        requirePin(request);
        Map<String, String> form = request.form();
        int slot = parseSlot(form.get("slot"));
        String stableId = orDefault(form.get("id"), "").trim();
        if (stableId.isEmpty()) throw new ApiException(400, "请选择一个应用");
        List<AppEntry> apps = AppCatalog.load(appContext);
        AppEntry chosen = null;
        for (AppEntry app : apps) if (app.stableId().equals(stableId)) { chosen = app; break; }
        if (chosen == null) throw new ApiException(400, "应用不存在或已卸载");

        List<AppEntry> shortcuts = new ArrayList<>(resolveShortcuts(apps));
        while (shortcuts.size() <= slot) shortcuts.add(null);
        int duplicate = -1;
        for (int i = 0; i < shortcuts.size(); i++) {
            AppEntry existing = shortcuts.get(i);
            if (existing != null && existing.stableId().equals(chosen.stableId())) { duplicate = i; break; }
        }
        if (duplicate >= 0 && duplicate != slot) shortcuts.set(duplicate, shortcuts.get(slot));
        shortcuts.set(slot, chosen);
        while (shortcuts.size() > 0 && shortcuts.get(shortcuts.size() - 1) == null) {
            shortcuts.remove(shortcuts.size() - 1);
        }
        writeShortcuts(shortcuts);
        preferences().edit().putBoolean("shortcuts_dirty", true).apply();
        writeJson(out, 200, "{\"ok\":true}");
    }

    // ---------------------------------------------------------------- weather city

    private void handleWeather(Request request, OutputStream out) throws IOException, ApiException {
        requirePin(request);
        String city = orDefault(request.form().get("city"), "").trim();
        SharedPreferences.Editor editor = preferences().edit();
        if (city.isEmpty()) {
            editor.remove("weather_city").remove("weather_adcode");
        } else {
            WeatherClient.SearchResult result;
            try {
                result = WeatherClient.searchCity(city);
            } catch (Exception searchFailure) {
                throw new ApiException(400, "未找到该城市或区县，请检查名称");
            }
            if (result == null) throw new ApiException(400, "未找到该城市或区县，请检查名称");
            editor.putString("weather_city", result.name);
            if (result.adcode != null && !result.adcode.isEmpty()) editor.putString("weather_adcode", result.adcode);
            else editor.remove("weather_adcode");
        }
        editor.putBoolean("weather_refresh", true).apply();
        writeJson(out, 200, "{\"ok\":true}");
    }

    // ---------------------------------------------------------------- wallpaper

    private void handleWallpaperSelect(Request request, OutputStream out) throws IOException, ApiException {
        requirePin(request);
        int selected = parseWallpaperIndex(request.form().get("selected"));
        if (selected == 6 && !customWallpaperFile().exists()) {
            throw new ApiException(400, "请先上传自定义图片");
        }
        preferences().edit().putInt("wallpaper", selected).apply();
        writeJson(out, 200, "{\"ok\":true}");
    }

    private void handleWallpaperUpload(Request request, OutputStream out) throws IOException, ApiException {
        String boundary = extractBoundary(request.headers.get("content-type"));
        if (boundary == null) throw new ApiException(400, "请求格式不正确");
        Map<String, byte[]> parts = parseMultipart(request.body, boundary);
        byte[] pinBytes = parts.get("pin");
        String suppliedPin = pinBytes == null ? "" : new String(pinBytes, StandardCharsets.UTF_8).trim();
        if (pin.isEmpty() || !pin.equals(suppliedPin)) throw new ApiException(403, "PIN 码不正确");
        byte[] imageBytes = parts.get("image");
        if (imageBytes == null || imageBytes.length == 0) throw new ApiException(400, "请先选择图片");

        Bitmap decoded = decodeScaledBitmap(imageBytes);
        if (decoded == null) throw new ApiException(400, "无法识别的图片格式");
        try (FileOutputStream fileOut = new FileOutputStream(customWallpaperFile())) {
            decoded.compress(Bitmap.CompressFormat.JPEG, 90, fileOut);
        } finally {
            decoded.recycle();
        }
        preferences().edit().putInt("wallpaper", 6).putBoolean("wallpaper_custom_dirty", true).apply();
        writeJson(out, 200, "{\"ok\":true}");
    }

    private Bitmap decodeScaledBitmap(byte[] imageBytes) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        int sample = 1;
        while (bounds.outWidth / sample > MAX_WALLPAPER_DIMENSION
                || bounds.outHeight / sample > MAX_WALLPAPER_DIMENSION) {
            sample *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.length, options);
    }

    private File customWallpaperFile() {
        return new File(appContext.getFilesDir(), CUSTOM_WALLPAPER_FILE);
    }

    // ---------------------------------------------------------------- shared helpers

    private SharedPreferences preferences() {
        return appContext.getSharedPreferences("home", Context.MODE_PRIVATE);
    }

    private String buildStateJson() {
        List<AppEntry> apps = AppCatalog.load(appContext);
        SharedPreferences preferences = preferences();
        StringBuilder json = new StringBuilder(1024);
        json.append('{').append("\"apps\":[");
        for (int i = 0; i < apps.size(); i++) {
            AppEntry app = apps.get(i);
            if (i > 0) json.append(',');
            json.append('{')
                    .append("\"id\":\"").append(jsonEscape(app.stableId())).append("\",")
                    .append("\"pkg\":\"").append(jsonEscape(app.packageName)).append("\",")
                    .append("\"label\":\"").append(jsonEscape(app.label)).append("\"")
                    .append('}');
        }
        json.append("],\"numberKeys\":{");
        for (int digit = 0; digit < NumberKeyMapping.DIGIT_COUNT; digit++) {
            if (digit > 0) json.append(',');
            String bound = preferences.getString(NumberKeyMapping.prefKey(digit), "");
            json.append('"').append(digit).append("\":\"").append(jsonEscape(bound)).append('"');
        }
        json.append("},\"shortcuts\":[");
        List<AppEntry> shortcuts = resolveShortcuts(apps);
        for (int slot = 0; slot < 5; slot++) {
            if (slot > 0) json.append(',');
            String id = slot < shortcuts.size() && shortcuts.get(slot) != null
                    ? shortcuts.get(slot).stableId() : "";
            json.append('"').append(jsonEscape(id)).append('"');
        }
        json.append("],");
        json.append("\"weatherCity\":\"").append(jsonEscape(preferences.getString("weather_city", ""))).append("\",");
        json.append("\"wallpaper\":{\"selected\":").append(preferences.getInt("wallpaper", 0))
                .append(",\"hasCustom\":").append(customWallpaperFile().exists()).append('}');
        json.append('}');
        return json.toString();
    }

    private List<AppEntry> resolveShortcuts(List<AppEntry> apps) {
        List<String> savedIds = new ArrayList<>();
        File file = new File(appContext.getFilesDir(), SHORTCUTS_FILE);
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            for (String line; (line = reader.readLine()) != null; ) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) savedIds.add(line);
            }
        } catch (IOException ignored) {}
        LinkedHashSet<String> added = new LinkedHashSet<>();
        List<AppEntry> shortcuts = new ArrayList<>();
        for (String id : savedIds) {
            AppEntry app = AppCatalog.findBySavedId(apps, id);
            if (app != null && added.add(app.stableId())) shortcuts.add(app);
            if (shortcuts.size() == 5) break;
        }
        for (AppEntry app : apps) {
            if (shortcuts.size() == 5) break;
            if (added.add(app.stableId())) shortcuts.add(app);
        }
        return shortcuts;
    }

    private void writeShortcuts(List<AppEntry> shortcuts) throws IOException {
        File file = new File(appContext.getFilesDir(), SHORTCUTS_FILE);
        try (PrintWriter writer = new PrintWriter(file)) {
            writer.println("# LiteHome 4.0 shortcut components");
            for (AppEntry app : shortcuts) if (app != null) writer.println(app.stableId());
        }
    }

    private static int parseDigit(String raw) throws ApiException {
        int digit = parseNonNegativeInt(raw, "digit");
        if (digit < 0 || digit >= NumberKeyMapping.DIGIT_COUNT) throw new ApiException(400, "无效的数字键");
        return digit;
    }

    private static int parseSlot(String raw) throws ApiException {
        int slot = parseNonNegativeInt(raw, "slot");
        if (slot < 0 || slot >= 5) throw new ApiException(400, "无效的快捷方式位置");
        return slot;
    }

    private static int parseWallpaperIndex(String raw) throws ApiException {
        int selected = parseNonNegativeInt(raw, "selected");
        if (selected < 0 || selected > 6) throw new ApiException(400, "无效的壁纸编号");
        return selected;
    }

    private static int parseNonNegativeInt(String raw, String field) throws ApiException {
        try {
            return Integer.parseInt(raw.trim());
        } catch (Exception malformed) {
            throw new ApiException(400, "缺少参数：" + field);
        }
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private void writeJson(OutputStream out, int status, String json) throws IOException {
        writeResponse(out, status, "application/json; charset=utf-8", bytes(json));
    }

    private static void writeResponse(OutputStream out, int status, String contentType, byte[] body)
            throws IOException {
        String statusText = status == 200 ? "OK" : status == 400 ? "Bad Request"
                : status == 403 ? "Forbidden" : status == 404 ? "Not Found" : "Error";
        StringBuilder header = new StringBuilder(128);
        header.append("HTTP/1.1 ").append(status).append(' ').append(statusText).append("\r\n")
                .append("Content-Type: ").append(contentType).append("\r\n")
                .append("Content-Length: ").append(body.length).append("\r\n")
                .append("Connection: close\r\n")
                .append("Cache-Control: no-store\r\n\r\n");
        out.write(header.toString().getBytes(StandardCharsets.US_ASCII));
        out.write(body);
        out.flush();
    }

    /** Bare-bones request line + header + body reader; only what the API above needs. */
    private static Request readRequest(InputStream in) throws IOException {
        String requestLine = readLine(in);
        if (requestLine == null || requestLine.isEmpty()) return null;
        String[] parts = requestLine.split(" ");
        if (parts.length < 2) return null;
        Request request = new Request();
        request.method = parts[0];
        String target = parts[1];
        int questionMark = target.indexOf('?');
        request.path = questionMark >= 0 ? target.substring(0, questionMark) : target;
        request.query = parseFormBody(questionMark >= 0 ? target.substring(questionMark + 1) : "");

        String line;
        while ((line = readLine(in)) != null && !line.isEmpty()) {
            int colon = line.indexOf(':');
            if (colon > 0) {
                request.headers.put(line.substring(0, colon).trim().toLowerCase(Locale.ROOT),
                        line.substring(colon + 1).trim());
            }
        }
        int contentLength = 0;
        String contentLengthHeader = request.headers.get("content-length");
        if (contentLengthHeader != null) {
            try {
                contentLength = Integer.parseInt(contentLengthHeader.trim());
            } catch (NumberFormatException ignored) {}
        }
        if (contentLength < 0 || contentLength > MAX_BODY_BYTES) throw new IOException("body too large");
        byte[] body = new byte[contentLength];
        int offset = 0;
        while (offset < contentLength) {
            int read = in.read(body, offset, contentLength - offset);
            if (read < 0) break;
            offset += read;
        }
        request.body = body;
        return request;
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int current;
        while ((current = in.read()) != -1) {
            if (current == '\n') {
                byte[] bytes = buffer.toByteArray();
                int length = bytes.length;
                if (length > 0 && bytes[length - 1] == '\r') length--;
                return new String(bytes, 0, length, StandardCharsets.ISO_8859_1);
            }
            buffer.write(current);
        }
        return buffer.size() == 0 ? null : buffer.toString("ISO-8859-1");
    }

    private static final class Request {
        String method = "";
        String path = "";
        Map<String, String> query = new LinkedHashMap<>();
        Map<String, String> headers = new LinkedHashMap<>();
        byte[] body = new byte[0];

        Map<String, String> form() {
            return parseFormBody(new String(body, StandardCharsets.UTF_8));
        }
    }

    private static final class ApiException extends Exception {
        final int status;

        ApiException(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    // ------------------------------------------------------------ pure, unit-testable helpers

    /** Parses an {@code a=1&b=2} body (or query string), URL-decoding keys and values. */
    static Map<String, String> parseFormBody(String body) {
        Map<String, String> result = new LinkedHashMap<>();
        if (body == null || body.isEmpty()) return result;
        for (String pair : body.split("&")) {
            if (pair.isEmpty()) continue;
            int equals = pair.indexOf('=');
            String key = equals >= 0 ? pair.substring(0, equals) : pair;
            String value = equals >= 0 ? pair.substring(equals + 1) : "";
            result.put(urlDecode(key), urlDecode(value));
        }
        return result;
    }

    static String urlDecode(String value) {
        try {
            return URLDecoder.decode(value, "UTF-8");
        } catch (Exception malformed) {
            return value;
        }
    }

    /** {@code Map.getOrDefault} needs API 24; minSdk here is 23, so use a plain null check. */
    static String orDefault(String value, String fallback) {
        return value == null ? fallback : value;
    }

    /** Extracts the multipart boundary token from a {@code Content-Type} header value. */
    static String extractBoundary(String contentTypeHeader) {
        if (contentTypeHeader == null) return null;
        int index = contentTypeHeader.toLowerCase(Locale.ROOT).indexOf("boundary=");
        if (index < 0) return null;
        String boundary = contentTypeHeader.substring(index + "boundary=".length()).trim();
        int semicolon = boundary.indexOf(';');
        if (semicolon >= 0) boundary = boundary.substring(0, semicolon).trim();
        if (boundary.length() >= 2 && boundary.startsWith("\"") && boundary.endsWith("\"")) {
            boundary = boundary.substring(1, boundary.length() - 1);
        }
        return boundary.isEmpty() ? null : boundary;
    }

    private static final Pattern DISPOSITION_NAME = Pattern.compile("name=\"([^\"]*)\"");

    /** Splits a {@code multipart/form-data} body into named parts (field name to raw bytes). */
    static Map<String, byte[]> parseMultipart(byte[] body, String boundary) {
        Map<String, byte[]> parts = new LinkedHashMap<>();
        byte[] delimiter = ("--" + boundary).getBytes(StandardCharsets.US_ASCII);
        byte[] headerSeparator = "\r\n\r\n".getBytes(StandardCharsets.US_ASCII);
        List<Integer> positions = findAll(body, delimiter);
        for (int i = 0; i + 1 < positions.size(); i++) {
            int partStart = positions.get(i) + delimiter.length;
            int partEnd = positions.get(i + 1);
            if (partStart >= partEnd || partStart >= body.length) continue;
            int headerEnd = indexOf(body, headerSeparator, partStart, partEnd);
            if (headerEnd < 0) continue;
            String headerText = new String(body, partStart, headerEnd - partStart, StandardCharsets.ISO_8859_1);
            Matcher matcher = DISPOSITION_NAME.matcher(headerText);
            if (!matcher.find()) continue;
            String name = matcher.group(1);
            int contentStart = headerEnd + headerSeparator.length;
            int contentEnd = partEnd;
            if (contentEnd - contentStart >= 2
                    && body[contentEnd - 2] == '\r' && body[contentEnd - 1] == '\n') {
                contentEnd -= 2;
            }
            if (contentEnd < contentStart) contentEnd = contentStart;
            byte[] content = new byte[contentEnd - contentStart];
            System.arraycopy(body, contentStart, content, 0, content.length);
            parts.put(name, content);
        }
        return parts;
    }

    private static List<Integer> findAll(byte[] haystack, byte[] needle) {
        List<Integer> positions = new ArrayList<>();
        if (needle.length == 0) return positions;
        int from = 0;
        while (true) {
            int found = indexOf(haystack, needle, from, haystack.length);
            if (found < 0) break;
            positions.add(found);
            from = found + needle.length;
        }
        return positions;
    }

    private static int indexOf(byte[] haystack, byte[] needle, int from, int to) {
        int limit = to - needle.length;
        outer:
        for (int i = Math.max(0, from); i <= limit; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) continue outer;
            }
            return i;
        }
        return -1;
    }

    static String jsonEscape(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"': out.append("\\\""); break;
                case '\\': out.append("\\\\"); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (c < 0x20) out.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    else out.append(c);
            }
        }
        return out.toString();
    }

    static String generatePin() {
        SecureRandom random = new SecureRandom();
        return String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
    }

    /** Non-loopback IPv4 addresses of this device's active network interfaces, for display only. */
    static List<String> localIpAddresses() {
        List<String> addresses = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface iface = interfaces.nextElement();
                if (!iface.isUp() || iface.isLoopback()) continue;
                Enumeration<InetAddress> ifaceAddresses = iface.getInetAddresses();
                while (ifaceAddresses.hasMoreElements()) {
                    InetAddress address = ifaceAddresses.nextElement();
                    if (address instanceof Inet4Address && !address.isLoopbackAddress()) {
                        addresses.add(address.getHostAddress());
                    }
                }
            }
        } catch (SocketException ignored) {}
        return addresses;
    }
}
