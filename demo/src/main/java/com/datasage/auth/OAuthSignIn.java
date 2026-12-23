package com.datasage.auth;

import com.datasage.config.Database;
import com.fasterxml.jackson.databind.*;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Browser authorization with one-use state and PKCE; provider tokens are never persisted. */
public final class OAuthSignIn {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    private final ObjectMapper json = new ObjectMapper();

    public Account signIn(String provider, Consumer<String> browser) throws AuthException {
        if (!"google".equals(provider)) throw new AuthException("Unsupported sign-in provider.");
        HttpServer server = null;
        try {
            var settings = Database.configuration();
            String prefix = provider.toUpperCase(Locale.ROOT);
            String client = settings.getOrDefault(prefix + "_CLIENT_ID", "");
            String secret = settings.getOrDefault(prefix + "_CLIENT_SECRET", "");
            if (client.isBlank() || secret.isBlank())
                throw new AuthException("Sign-in with " + prefix + " is not configured yet. Add its client ID and secret to .env.");
            String state = random(), verifier = random();
            CompletableFuture<String> code = new CompletableFuture<>();
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            String redirect = "http://127.0.0.1:" + server.getAddress().getPort() + "/oauth/callback";
            server.createContext("/oauth/callback", exchange -> {
                int status = 400;
                String reply = "Invalid sign-in response. Return to DataSage and try again.";
                try {
                    if (exchange.getRequestMethod().equals("GET") && exchange.getRequestURI().getPath().equals("/oauth/callback")) {
                        var params = query(exchange.getRequestURI().getRawQuery());
                        if (state.equals(params.get("state")) && !code.isDone()) {
                            if (params.containsKey("error")) {
                                code.completeExceptionally(new AuthException("Sign-in was cancelled or denied. Please try again."));
                                reply = "Sign-in cancelled. You can return to DataSage."; status = 200;
                            } else if (!params.getOrDefault("code", "").isBlank()) {
                                code.complete(params.get("code")); status = 200;
                                reply = "Authorization received. Return to DataSage to finish signing in.";
                            }
                        }
                    }
                } catch (IllegalArgumentException ignored) { }
                byte[] body = reply.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
                exchange.getResponseHeaders().set("Cache-Control", "no-store");
                exchange.sendResponseHeaders(status, body.length);
                try (var out = exchange.getResponseBody()) { out.write(body); }
            });
            server.start();
            String authorization = "https://accounts.google.com/o/oauth2/v2/auth";
            browser.accept(authorization + "?" + form(Map.of("client_id", client, "redirect_uri", redirect,
                    "response_type", "code", "scope", "openid email profile",
                    "state", state, "code_challenge", challenge(verifier), "code_challenge_method", "S256")));
            String received = code.get(180, TimeUnit.SECONDS);
            String endpoint = "https://oauth2.googleapis.com/token";
            JsonNode tokens = request(HttpRequest.newBuilder(URI.create(endpoint))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form(Map.of("client_id", client, "client_secret", secret,
                            "code", received, "redirect_uri", redirect, "grant_type", "authorization_code", "code_verifier", verifier)))));
            String token = tokens.path("access_token").asText();
            if (token.isBlank()) throw new AuthException("The provider could not authorize sign-in. Please try again.");
            JsonNode profile = get("https://openidconnect.googleapis.com/v1/userinfo", token);
            String subject = profile.path("sub").asText();
            String email = null;
            if (profile.path("email_verified").asBoolean(false)) email = profile.path("email").asText();
            return new OAuthAccounts().signIn(provider, subject, email);
        } catch (AuthException ex) { throw ex; }
        catch (TimeoutException ex) { throw new AuthException("Sign-in timed out. Please try again."); }
        catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw new AuthException("Sign-in cancelled."); }
        catch (ExecutionException ex) {
            if (ex.getCause() instanceof AuthException auth) throw auth;
            throw new AuthException("Unable to finish sign-in. Please try again.");
        } catch (java.sql.SQLException ex) { throw new AuthException("Account service is unavailable. Check the database setup, including the OAuth migration."); }
        catch (Exception ex) { throw new AuthException("Unable to reach the sign-in provider. Check your connection and OAuth configuration."); }
        finally { if (server != null) server.stop(0); }
    }
    private JsonNode get(String url, String token) throws Exception {
        return request(HttpRequest.newBuilder(URI.create(url)).header("Authorization", "Bearer " + token).GET());
    }
    private JsonNode request(HttpRequest.Builder request) throws Exception {
        var response = http.send(request.timeout(Duration.ofSeconds(20)).header("Accept", "application/json")
                .header("User-Agent", "DataSage").build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new AuthException("The provider rejected sign-in. Please try again or check the OAuth configuration.");
        return json.readTree(response.body());
    }
    static Map<String,String> query(String raw) {
        Map<String,String> result = new HashMap<>();
        if (raw == null || raw.length() > 16384) return result;
        for (String part : raw.split("&")) {
            String[] pair = part.split("=", 2);
            String key = URLDecoder.decode(pair[0], StandardCharsets.UTF_8);
            if (result.putIfAbsent(key, pair.length > 1 ? URLDecoder.decode(pair[1], StandardCharsets.UTF_8) : "") != null)
                throw new IllegalArgumentException("Duplicate parameter");
        }
        return result;
    }
    static String challenge(String verifier) throws NoSuchAlgorithmException {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
    }
    static String form(Map<String,String> values) {
        return values.entrySet().stream().map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8)).collect(java.util.stream.Collectors.joining("&"));
    }
    private static String random() { byte[] value = new byte[32]; new SecureRandom().nextBytes(value); return Base64.getUrlEncoder().withoutPadding().encodeToString(value); }
}
