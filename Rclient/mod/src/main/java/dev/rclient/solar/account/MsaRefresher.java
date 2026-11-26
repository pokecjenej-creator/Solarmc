package dev.rclient.solar.account;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Gets a usable Minecraft session for a launcher account, renewing the login the same way the launcher does
 * (Microsoft refresh token -> Xbox Live -> XSTS -> Minecraft) but only when the stored token has expired or expires
 * within 5 minutes. Tokens only ever go to Microsoft/Xbox/Mojang and are never logged. Blocking: call off-thread.
 */
public final class MsaRefresher {
    static final String CLIENT_ID = "9419b7ee-1448-4d1b-b52a-550d8f36ab56";
    static final String SCOPES = "XboxLive.SignIn XboxLive.offline_access";
    static final String TOKEN_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token";
    static final String XBL_URL = "https://user.auth.xboxlive.com/user/authenticate";
    static final String XSTS_URL = "https://xsts.auth.xboxlive.com/xsts/authorize";
    static final String LOGIN_URL = "https://api.minecraftservices.com/authentication/login_with_xbox";
    static final String PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile";
    private static final Duration MARGIN = Duration.ofMinutes(5);
    private static final long XERR_NO_XBOX = 2148916233L;

    /** Minimal HTTP seam (tests use a fake). Throws UncheckedIOException when the network fails. */
    public interface Http {
        record Response(int status, String body) {}

        Response post(String url, Map<String, String> headers, String body);

        Response get(String url, Map<String, String> headers);
    }

    public record Session(UUID id, String username, String accessToken, Instant expires) {
        @Override
        public String toString() { // keep the token out of logs
            return "Session[" + username + ", " + id + "]";
        }
    }

    /** Message is meant for the player. */
    public static final class AuthException extends RuntimeException {
        public AuthException(String message) { super(message); }
    }

    private final Http http;

    public MsaRefresher(Http http) {
        this.http = http;
    }

    public MsaRefresher() {
        this(new JavaHttp());
    }

    public Session sessionFor(LauncherAccounts.Account a, Instant now) {
        if (a.expires() != null && !a.expires().isBefore(now.plus(MARGIN)) && !a.accessToken().isEmpty()) {
            return new Session(a.id(), a.username(), a.accessToken(), a.expires());
        }
        try {
            String form = "client_id=" + enc(CLIENT_ID) + "&refresh_token=" + enc(a.refreshToken())
                    + "&grant_type=refresh_token&scope=" + enc(SCOPES);
            Http.Response msa = http.post(TOKEN_URL, Map.of("Content-Type", "application/x-www-form-urlencoded",
                    "Accept", "application/json"), form);
            if (msa.status() != 200) {
                String err = field(msa.body(), "error");
                throw new AuthException("invalid_grant".equals(err) ? "Sign in to this account again in the launcher"
                        : "Microsoft sign-in failed");
            }
            String msaToken = field(msa.body(), "access_token");

            JsonObject xblReq = new JsonObject();
            JsonObject xblProps = new JsonObject();
            xblProps.addProperty("AuthMethod", "RPS");
            xblProps.addProperty("SiteName", "user.auth.xboxlive.com");
            xblProps.addProperty("RpsTicket", "d=" + msaToken);
            xblReq.add("Properties", xblProps);
            xblReq.addProperty("RelyingParty", "http://auth.xboxlive.com");
            xblReq.addProperty("TokenType", "JWT");
            Http.Response xbl = http.post(XBL_URL, json(), xblReq.toString());
            if (xbl.status() != 200) throw new AuthException("Xbox Live sign-in failed");
            String xblToken = field(xbl.body(), "Token");

            JsonObject xstsReq = new JsonObject();
            JsonObject xstsProps = new JsonObject();
            xstsProps.addProperty("SandboxId", "RETAIL");
            JsonArray tokens = new JsonArray();
            tokens.add(xblToken);
            xstsProps.add("UserTokens", tokens);
            xstsReq.add("Properties", xstsProps);
            xstsReq.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
            xstsReq.addProperty("TokenType", "JWT");
            Http.Response xsts = http.post(XSTS_URL, json(), xstsReq.toString());
            if (xsts.status() != 200) {
                String xerr = field(xsts.body(), "XErr");
                throw new AuthException(String.valueOf(XERR_NO_XBOX).equals(xerr)
                        ? "This Microsoft account has no Xbox profile" : "Xbox Live sign-in failed");
            }
            JsonObject xstsBody = JsonParser.parseString(xsts.body()).getAsJsonObject();
            String uhs = xstsBody.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0).getAsJsonObject().get("uhs").getAsString();

            JsonObject loginReq = new JsonObject();
            loginReq.addProperty("identityToken", "XBL3.0 x=" + uhs + ";" + xstsBody.get("Token").getAsString());
            Http.Response login = http.post(LOGIN_URL, json(), loginReq.toString());
            if (login.status() != 200) throw new AuthException("Minecraft sign-in failed");
            JsonObject loginBody = JsonParser.parseString(login.body()).getAsJsonObject();
            String mcToken = loginBody.get("access_token").getAsString();
            long expiresIn = loginBody.has("expires_in") ? loginBody.get("expires_in").getAsLong() : 86400;

            Http.Response profile = http.get(PROFILE_URL, Map.of("Authorization", "Bearer " + mcToken));
            if (profile.status() == 404) throw new AuthException("This account doesn't own Minecraft");
            if (profile.status() != 200) throw new AuthException("Minecraft sign-in failed");
            JsonObject p = JsonParser.parseString(profile.body()).getAsJsonObject();
            return new Session(uuid(p.get("id").getAsString()), p.get("name").getAsString(), mcToken, now.plusSeconds(expiresIn));
        } catch (UncheckedIOException e) {
            throw new AuthException("Can't reach Microsoft");
        } catch (AuthException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new AuthException("Sign-in failed (unexpected reply)");
        }
    }

    private static Map<String, String> json() {
        return Map.of("Content-Type", "application/json", "Accept", "application/json");
    }

    private static String field(String body, String key) {
        try {
            JsonObject o = JsonParser.parseString(body).getAsJsonObject();
            return o.has(key) ? o.get(key).getAsString() : "";
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static UUID uuid(String s) {
        if (s.length() == 32) s = s.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5");
        return UUID.fromString(s);
    }

    /** Real HTTP over java.net.http. */
    static final class JavaHttp implements Http {
        private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

        @Override
        public Response post(String url, Map<String, String> headers, String body) {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
                    .POST(HttpRequest.BodyPublishers.ofString(body));
            headers.forEach(b::header);
            return send(b.build());
        }

        @Override
        public Response get(String url, Map<String, String> headers) {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20)).GET();
            headers.forEach(b::header);
            return send(b.build());
        }

        private static Response send(HttpRequest req) {
            try {
                HttpResponse<String> r = CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
                return new Response(r.statusCode(), r.body());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new UncheckedIOException(new IOException("interrupted"));
            }
        }
    }
}
