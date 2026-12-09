// Theory: knowledge/05-io/http.md
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

public final class HttpSemanticsProbe {
    private static final int CAP = 64;
    private static final Duration WAIT = Duration.ofSeconds(5);
    private static final String TYPE = "text/plain; charset=UTF-8";
    private static final String V1 = "\"v1\"", V2 = "\"v2\"", OLD = "\"old\"";
    private static final byte[] INITIAL = {(byte) 0xC3, (byte) 0xA9}, VALUE = {54, 55}, EMPTY = {};
    private static final HexFormat HEX = HexFormat.of().withUpperCase();
    private static String stage = "startup";

    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }
    private static String hex(byte[] b) { return b.length == 0 ? "-" : HEX.formatHex(b); }
    private static void bytes(byte[] actual, byte[] expected) { check(Arrays.equals(actual, expected), "body bytes"); }
    private static byte[] bounded(InputStream in) throws IOException {
        byte[] body = in.readNBytes(CAP + 1);
        if (body.length > CAP) throw new IOException("body cap exceeded");
        return body;
    }

    // State is accessed only by the single handler executor after initialization.
    private static final class Handler {
        byte[] value = INITIAL.clone(); String tag = V1;
        final AtomicReference<Throwable> failure = new AtomicReference<>();
        void handle(HttpExchange exchange) {
            try (exchange) {
                byte[] input;
                try (InputStream in = exchange.getRequestBody()) { input = bounded(in); }
                String path = exchange.getRequestURI().getRawPath(), method = exchange.getRequestMethod();
                check(exchange.getRequestURI().getRawQuery() == null, "unexpected query");
                String none = exchange.getRequestHeaders().getFirst("If-None-Match");
                String match = exchange.getRequestHeaders().getFirst("If-Match");
                if (path.equals("/value")) {
                    switch (method) {
                        case "GET", "HEAD" -> {
                            bytes(input, EMPTY); check(match == null, "unsupported If-Match on retrieval");
                            check(none == null || Set.of(V1, "W/" + V1, OLD, V2).contains(none), "unsupported If-None-Match");
                            boolean same = none != null && (none.equals(tag) || none.equals("W/" + tag));
                            exchange.getResponseHeaders().set("ETag", tag);
                            exchange.getResponseHeaders().set("Cache-Control", "no-cache");
                            if (same) respond(exchange, 304, EMPTY);
                            else {
                                exchange.getResponseHeaders().set("Content-Type", TYPE);
                                respond(exchange, 200, method.equals("HEAD") ? EMPTY : value);
                            }
                        }
                        case "PUT" -> {
                            check(none == null && match != null && Set.of(V1, OLD, "W/" + V1).contains(match), "unsupported PUT precondition");
                            bytes(input, VALUE);
                            if (!tag.equals(match)) respond(exchange, 412, VALUE);
                            else { value = input.clone(); tag = V2; respond(exchange, 204, EMPTY); }
                        }
                        case "POST" -> {
                            bytes(input, VALUE); check(none == null && match == null, "unexpected POST condition");
                            exchange.getResponseHeaders().set("Allow", "GET, HEAD, PUT");
                            respond(exchange, 405, VALUE);
                        }
                        default -> throw new IOException("unsupported probe method");
                    }
                } else if (path.equals("/redirect") || path.equals("/error")) {
                    check(method.equals("GET") && none == null && match == null, "unexpected method/condition");
                    bytes(input, EMPTY);
                    if (path.equals("/redirect")) {
                        exchange.getResponseHeaders().set("Location", "/value"); respond(exchange, 303, EMPTY);
                    } else respond(exchange, 500, VALUE);
                } else throw new IOException("unexpected path");
            } catch (Throwable ex) { failure.compareAndSet(null, ex); }
        }
        private static void respond(HttpExchange e, int status, byte[] body) throws IOException {
            e.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            try (OutputStream out = e.getResponseBody()) { if (body.length != 0) out.write(body); }
        }
    }

    private record Targets(URI value, URI redirect, URI error) { }
    private static URI uri(InetSocketAddress address, String path) throws URISyntaxException {
        return new URI("http", null, address.getAddress().getHostAddress(), address.getPort(), path, null, null);
    }
    private static HttpRequest request(URI uri, String method, String key, String tag, byte[] body) {
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                .method(method, body.length == 0 ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body));
        if (key != null) b.header(key, tag);
        return b.build();
    }
    private static <T> void common(HttpResponse<T> r, URI target, int status) {
        check(r.statusCode() == status && r.uri().equals(target) && r.version() == HttpClient.Version.HTTP_1_1, "response status/URI/version");
    }
    private static String field(HttpResponse<?> r, String name) { return r.headers().firstValue(name).orElseThrow(); }
    private static void metadata(HttpResponse<?> r, String tag, boolean type) {
        check(field(r, "ETag").equals(tag) && field(r, "Cache-Control").equals("no-cache"), "tag/cache metadata");
        if (type) check(field(r, "Content-Type").equals(TYPE), "Content-Type");
    }
    private static HttpResponse<byte[]> buffered(HttpClient client, URI target, String method, String key, String tag,
                                                  byte[] input, int status, byte[] expected) throws IOException, InterruptedException {
        HttpResponse<byte[]> r = client.send(request(target, method, key, tag, input), HttpResponse.BodyHandlers.ofByteArray());
        common(r, target, status); bytes(r.body(), expected); return r;
    }
    private static HttpResponse<byte[]> get(HttpClient client, URI target, String validator, int status, byte[] body, String tag)
            throws IOException, InterruptedException {
        HttpResponse<byte[]> r = buffered(client, target, "GET", validator == null ? null : "If-None-Match", validator, EMPTY, status, body);
        metadata(r, tag, status == 200); return r;
    }
    private record Initial(String record, byte[] bytes, String tag) { }
    private static Initial c01(HttpClient c, URI value) throws IOException, InterruptedException {
        stage = "C01 GET/HEAD/POST";
        var g = get(c, value, null, 200, INITIAL, V1);
        var h = buffered(c, value, "HEAD", null, null, EMPTY, 200, EMPTY); metadata(h, V1, true);
        var p = buffered(c, value, "POST", null, null, VALUE, 405, VALUE);
        Set<String> allow = new HashSet<>();
        for (String line : p.headers().allValues("Allow")) for (String token : line.split(",", -1)) allow.add(token.trim());
        check(allow.equals(Set.of("GET", "HEAD", "PUT")), "Allow token set");
        String ordered = String.join(",", List.of("GET", "HEAD", "PUT").stream().filter(allow::contains).toList());
        return new Initial("C01 get=" + g.statusCode() + " bytes=" + hex(g.body()) + " version=" + g.version()
                + " type=utf8 tag=" + field(g, "ETag") + " cache=" + field(g, "Cache-Control") + " head=" + h.statusCode()
                + " headBody=" + hex(h.body()) + " metadata=true post=" + p.statusCode() + " allow=" + ordered + " error=" + hex(p.body()), g.body().clone(), field(g, "ETag"));
    }
    private static String c02(HttpClient c, URI value, Initial initial) throws IOException, InterruptedException {
        stage = "C02 conditional retrieval";
        var strong = get(c, value, initial.tag(), 304, EMPTY, V1);
        var weak = get(c, value, "W/" + initial.tag(), 304, EMPTY, V1);
        var nonmatch = get(c, value, OLD, 200, INITIAL, V1);
        stage = "C02 rejected PUT and unchanged GET";
        var stale = buffered(c, value, "PUT", "If-Match", OLD, VALUE, 412, VALUE);
        var afterStale = get(c, value, null, 200, INITIAL, V1);
        var weakPut = buffered(c, value, "PUT", "If-Match", "W/" + initial.tag(), VALUE, 412, VALUE);
        var afterWeak = get(c, value, null, 200, INITIAL, V1);
        stage = "C02 valid PUT and new validators";
        var put = buffered(c, value, "PUT", "If-Match", initial.tag(), VALUE, 204, EMPTY);
        var old = get(c, value, initial.tag(), 200, VALUE, V2);
        var current = get(c, value, field(old, "ETag"), 304, EMPTY, V2);
        bytes(initial.bytes(), INITIAL); check(initial.tag().equals(V1), "retained original validator");
        return "C02 none=" + strong.statusCode() + "," + weak.statusCode() + "," + nonmatch.statusCode()
                + " noneBodies=" + hex(strong.body()) + "," + hex(weak.body()) + "," + hex(nonmatch.body())
                + " match=" + stale.statusCode() + "," + weakPut.statusCode() + " rejectedBodies=" + hex(stale.body()) + "," + hex(weakPut.body())
                + " unchanged=" + hex(afterStale.body()) + "," + hex(afterWeak.body()) + " put=" + put.statusCode() + " putBody=" + hex(put.body())
                + " old=" + old.statusCode() + " bytes=" + hex(old.body()) + " tag=" + field(old, "ETag") + " current=" + current.statusCode()
                + " currentBody=" + hex(current.body()) + " retained=" + hex(initial.bytes()) + " metadata=true";
    }
    private static String c03(HttpClient c, Targets t) throws IOException, InterruptedException {
        stage = "C03 redirect";
        var redirect = buffered(c, t.redirect(), "GET", null, null, EMPTY, 303, EMPTY);
        String location = field(redirect, "Location"); boolean history = redirect.previousResponse().isEmpty();
        check(location.equals("/value") && history, "relative redirect/history");
        URI target = redirect.uri().resolve(location); boolean owned = target.equals(t.value()); check(owned, "redirect target");
        stage = "C03 streaming follow";
        var follow = c.send(request(target, "GET", null, null, EMPTY), HttpResponse.BodyHandlers.ofInputStream());
        byte[] actual; boolean eof;
        try (InputStream in = follow.body()) {
            common(follow, target, 200); metadata(follow, V2, true);
            actual = bounded(in); bytes(actual, VALUE); eof = in.read() == -1; check(eof, "stream EOF");
        }
        stage = "C03 HTTP error response";
        var error = buffered(c, t.error(), "GET", null, null, EMPTY, 500, VALUE);
        return "C03 redirect=" + redirect.statusCode() + " location=" + location + " body=" + hex(redirect.body()) + " historyEmpty=" + history
                + " target=" + owned + " follow=" + follow.statusCode() + " bytes=" + hex(actual) + " eof=" + eof
                + " error=" + error.statusCode() + " errorBody=" + hex(error.body()) + " metadata=true";
    }
    private static final class ValidationException extends Exception {
        private static final long serialVersionUID = 1L;
        final int actual, expected;
        ValidationException(int actual, int expected) { this.actual = actual; this.expected = expected; }
    }
    private static String c04(HttpClient c, URI target) throws IOException, InterruptedException, ValidationException {
        stage = "C04 request timeout argument";
        String zero;
        try { HttpRequest.newBuilder(target).timeout(Duration.ZERO); throw new IllegalStateException("zero timeout accepted"); }
        catch (IllegalArgumentException ex) { check(ex.getClass() == IllegalArgumentException.class, "timeout exception type"); zero = ex.getClass().getSimpleName(); }
        stage = "C04 distinct streaming validation";
        var response = c.send(request(target, "GET", null, null, EMPTY), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body()) {
            common(response, target, 200); metadata(response, V2, true);
            int actual = in.read(); check(actual == 54, "first byte");
            int expected = 55;
            if (actual != expected) throw new ValidationException(actual, expected);
        } catch (ValidationException ex) {
            if (ex.actual != 54 || ex.expected != 55 || ex.getSuppressed().length != 0) throw ex;
            return "C04 zero=" + zero + " validation=" + ex.getClass().getSimpleName() + " actual=" + ex.actual
                    + " expected=" + ex.expected + " suppressed=" + ex.getSuppressed().length;
        }
        throw new IllegalStateException("missing validation failure");
    }

    @FunctionalInterface private interface Cleanup { void run() throws Throwable; }
    private static final class Failures {
        Throwable primary; boolean interrupted;
        void add(Throwable ex) {
            if (ex instanceof InterruptedException) interrupted = true;
            if (primary == null) primary = ex; else if (primary != ex) primary.addSuppressed(ex);
        }
        void attempt(Cleanup action) { try { action.run(); } catch (Throwable ex) { add(ex); } }
        void clearInterrupt() { if (Thread.interrupted()) add(new InterruptedException("interrupted during ownership cleanup")); }
    }
    private static void terminateClient(HttpClient c, Failures f) {
        f.attempt(c::shutdown);
        boolean graceful = false;
        try { graceful = c.awaitTermination(WAIT); } catch (Throwable ex) { f.add(ex); }
        if (!graceful) {
            f.clearInterrupt(); f.attempt(c::shutdownNow);
            f.attempt(() -> check(c.awaitTermination(WAIT), "client termination wait"));
        }
        f.attempt(() -> check(c.isTerminated(), "client terminated"));
    }
    private static void terminateExecutor(ExecutorService e, Failures f) {
        f.attempt(e::shutdown);
        boolean graceful = false;
        try { graceful = e.awaitTermination(WAIT.toSeconds(), TimeUnit.SECONDS); } catch (Throwable ex) { f.add(ex); }
        if (!graceful) {
            f.clearInterrupt(); f.attempt(e::shutdownNow);
            f.attempt(() -> check(e.awaitTermination(WAIT.toSeconds(), TimeUnit.SECONDS), "executor termination wait"));
        }
        f.attempt(() -> check(e.isTerminated(), "executor terminated"));
    }
    public static void main(String[] args) throws Throwable {
        HttpServer server = null; ExecutorService executor = null; HttpClient client = null;
        Handler handler = new Handler(); Failures failures = new Failures(); String output = null;
        try {
            check(args.length == 0, "no external arguments");
            stage = "bind loopback"; InetAddress loopback = InetAddress.getLoopbackAddress(); check(loopback.isLoopbackAddress(), "loopback");
            server = HttpServer.create(); server.bind(new InetSocketAddress(loopback, 0), 0);
            InetSocketAddress actual = server.getAddress(); check(actual.getAddress().equals(loopback) && actual.getPort() > 0, "bound endpoint");
            Targets targets = new Targets(uri(actual, "/value"), uri(actual, "/redirect"), uri(actual, "/error"));
            stage = "server start"; executor = Executors.newSingleThreadExecutor(); server.setExecutor(executor);
            server.createContext("/value", handler::handle); server.createContext("/redirect", handler::handle); server.createContext("/error", handler::handle); server.start();
            stage = "client creation"; client = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).version(HttpClient.Version.HTTP_1_1)
                    .followRedirects(HttpClient.Redirect.NEVER).connectTimeout(WAIT).build();
            check(client.proxy().orElseThrow() == HttpClient.Builder.NO_PROXY && client.version() == HttpClient.Version.HTTP_1_1
                    && client.followRedirects() == HttpClient.Redirect.NEVER && client.connectTimeout().orElseThrow().equals(WAIT)
                    && client.authenticator().isEmpty() && client.cookieHandler().isEmpty(), "client configuration");
            Initial initial = c01(client, targets.value());
            output = String.join("\n", initial.record(), c02(client, targets.value(), initial), c03(client, targets), c04(client, targets.value()));
        } catch (Throwable ex) { failures.add(ex); }
        finally {
            String failureStage = stage; failures.clearInterrupt();
            if (client != null) { HttpClient owned = client; failures.attempt(() -> terminateClient(owned, failures)); }
            failures.clearInterrupt();
            if (server != null) { HttpServer owned = server; failures.attempt(() -> owned.stop(0)); }
            if (executor != null) { ExecutorService owned = executor; failures.attempt(() -> terminateExecutor(owned, failures)); }
            Throwable handlerFailure = handler.failure.get(); if (handlerFailure != null) failures.add(handlerFailure);
            failures.clearInterrupt(); if (failures.interrupted) Thread.currentThread().interrupt();
            if (failures.primary != null) { System.err.println("IO-HTTP failed at " + failureStage + " or cleanup"); throw failures.primary; }
        }
        check(output != null && client != null && executor != null && client.isTerminated() && executor.isTerminated() && handler.failure.get() == null, "final ownership");
        output += " clientTerminated=" + client.isTerminated() + " executorTerminated=" + executor.isTerminated() + " handlerFailure=" + (handler.failure.get() != null) + "\n";
        check(StandardCharsets.US_ASCII.newEncoder().canEncode(output), "ASCII output");
        System.out.writeBytes(output.getBytes(StandardCharsets.US_ASCII)); check(!System.out.checkError(), "stdout error");
    }
}
