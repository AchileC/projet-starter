package org.sebsy.cicd;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The demo service: two endpoints, no framework, one logging dependency.
 *
 * <p>{@code /health} is what a deployment probes, {@code /version} is what proves WHICH build is
 * running — the difference between a rollback that worked and one that looks like it did.
 */
public final class App {

  private static final Logger LOG = LogManager.getLogger(App.class);
  private static final int DEFAULT_PORT = 8080;

  private App() {}

  public static void main(String[] args) throws IOException {
    int port = port(System.getenv("PORT"));
    HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
    server.createContext("/health", App::health);
    server.createContext("/version", exchange -> respond(exchange, 200, "{\"version\":\"" + version() + "\"}"));
    server.start();
    LOG.info("demo-cicd {} listening on :{}", version(), port);
  }

  /**
   * The probe a deployment watches. {@code HEALTH=down} makes it answer 503 without touching the
   * code: the rollback lab needs a failure it can cause on purpose, and reproduce.
   */
  static void health(HttpExchange exchange) throws IOException {
    boolean down = "down".equalsIgnoreCase(System.getenv("HEALTH"));
    if (down) {
      LOG.warn("health probe answering DOWN (HEALTH=down)");
      respond(exchange, 503, "{\"status\":\"DOWN\"}");
      return;
    }
    respond(exchange, 200, "{\"status\":\"UP\"}");
  }

  /** The port comes from the environment: the same image runs locally and in production. */
  static int port(String raw) {
    if (raw == null || raw.isBlank()) {
      return DEFAULT_PORT;
    }
    return Integer.parseInt(raw.strip());
  }

  /** The jar manifest holds the version; a run from the IDE has none, hence the fallback. */
  static String version() {
    String fromManifest = App.class.getPackage().getImplementationVersion();
    return fromManifest != null ? fromManifest : "dev";
  }

  private static void respond(HttpExchange exchange, int status, String body) throws IOException {
    byte[] payload = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
    exchange.sendResponseHeaders(status, payload.length);
    try (var out = exchange.getResponseBody()) {
      out.write(payload);
    }
  }
}
