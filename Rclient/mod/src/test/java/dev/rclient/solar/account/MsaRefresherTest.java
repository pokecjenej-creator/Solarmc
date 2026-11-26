package dev.rclient.solar.account;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MsaRefresherTest {
    private static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");
    private static final UUID ID = UUID.fromString("0e3b3a4c-1111-4222-8333-944455556666");

    /** Answers by URL prefix and records every call in order. */
    static final class FakeHttp implements MsaRefresher.Http {
        final List<String> calls = new ArrayList<>();
        final List<String> bodies = new ArrayList<>();
        final Map<String, Response> answers = new HashMap<>();

        FakeHttp answer(String url, int status, String body) {
            answers.put(url, new Response(status, body));
            return this;
        }

        private Response respond(String url) {
            calls.add(url);
            Response r = answers.get(url);
            if (r == null) throw new AssertionError("unexpected call " + url);
            return r;
        }

        @Override
        public Response post(String url, Map<String, String> headers, String body) {
            bodies.add(body);
            return respond(url);
        }

        @Override
        public Response get(String url, Map<String, String> headers) {
            return respond(url);
        }
    }

    private static FakeHttp happyChain() {
        return new FakeHttp()
                .answer(MsaRefresher.TOKEN_URL, 200, "{\"access_token\":\"msa\",\"refresh_token\":\"rt2\",\"expires_in\":3600}")
                .answer(MsaRefresher.XBL_URL, 200, "{\"Token\":\"xbl\",\"DisplayClaims\":{\"xui\":[{\"uhs\":\"UHS\"}]}}")
                .answer(MsaRefresher.XSTS_URL, 200, "{\"Token\":\"xsts\",\"DisplayClaims\":{\"xui\":[{\"uhs\":\"UHS\"}]}}")
                .answer(MsaRefresher.LOGIN_URL, 200, "{\"access_token\":\"mc-new\",\"expires_in\":86400}")
                .answer(MsaRefresher.PROFILE_URL, 200, "{\"id\":\"0e3b3a4c11114222833394445555666" + "6\",\"name\":\"Alex\"}");
    }

    private static LauncherAccounts.Account account(Instant expires) {
        return new LauncherAccounts.Account(ID, "Alex", "mc-old", "rt1", expires, "microsoft", false, false);
    }

    @Test
    void validTokenSkipsNetwork() {
        FakeHttp http = new FakeHttp();
        MsaRefresher.Session s = new MsaRefresher(http).sessionFor(account(NOW.plus(Duration.ofHours(1))), NOW);
        assertTrue(http.calls.isEmpty());
        assertEquals("mc-old", s.accessToken());
        assertEquals("Alex", s.username());
        assertEquals(ID, s.id());
    }

    @Test
    void expiredRunsFullChain() {
        FakeHttp http = happyChain();
        MsaRefresher.Session s = new MsaRefresher(http).sessionFor(account(NOW.minus(Duration.ofHours(2))), NOW);
        assertEquals(List.of(MsaRefresher.TOKEN_URL, MsaRefresher.XBL_URL, MsaRefresher.XSTS_URL,
                MsaRefresher.LOGIN_URL, MsaRefresher.PROFILE_URL), http.calls);
        assertEquals("mc-new", s.accessToken());
        assertEquals("Alex", s.username());
        assertEquals(ID, s.id());
        assertEquals(NOW.plusSeconds(86400), s.expires());
        String tokenForm = http.bodies.get(0);
        assertTrue(tokenForm.contains("client_id=9419b7ee-1448-4d1b-b52a-550d8f36ab56"), tokenForm);
        assertTrue(tokenForm.contains("grant_type=refresh_token"), tokenForm);
        assertTrue(tokenForm.contains("refresh_token=rt1"), tokenForm);
        assertTrue(tokenForm.contains("scope=XboxLive.SignIn+XboxLive.offline_access"), tokenForm);
        assertTrue(http.bodies.get(3).contains("XBL3.0 x=UHS;xsts"), http.bodies.get(3));
    }

    @Test
    void nearlyExpiredRefreshes() {
        FakeHttp http = happyChain();
        new MsaRefresher(http).sessionFor(account(NOW.plus(Duration.ofMinutes(4))), NOW);
        assertEquals(5, http.calls.size());
    }

    @Test
    void invalidGrantMessage() {
        FakeHttp http = new FakeHttp().answer(MsaRefresher.TOKEN_URL, 400, "{\"error\":\"invalid_grant\"}");
        MsaRefresher.AuthException e = assertThrows(MsaRefresher.AuthException.class,
                () -> new MsaRefresher(http).sessionFor(account(NOW.minusSeconds(10)), NOW));
        assertEquals("Sign in to this account again in the launcher", e.getMessage());
    }

    @Test
    void noXboxProfileMessage() {
        FakeHttp http = happyChain().answer(MsaRefresher.XSTS_URL, 401, "{\"XErr\":2148916233}");
        MsaRefresher.AuthException e = assertThrows(MsaRefresher.AuthException.class,
                () -> new MsaRefresher(http).sessionFor(account(NOW.minusSeconds(10)), NOW));
        assertEquals("This Microsoft account has no Xbox profile", e.getMessage());
    }

    @Test
    void noMinecraftMessage() {
        FakeHttp http = happyChain().answer(MsaRefresher.PROFILE_URL, 404, "{\"error\":\"NOT_FOUND\"}");
        MsaRefresher.AuthException e = assertThrows(MsaRefresher.AuthException.class,
                () -> new MsaRefresher(http).sessionFor(account(NOW.minusSeconds(10)), NOW));
        assertEquals("This account doesn't own Minecraft", e.getMessage());
    }

    @Test
    void networkFailureMessage() {
        MsaRefresher.Http broken = new MsaRefresher.Http() {
            @Override public Response post(String url, Map<String, String> headers, String body) { throw new java.io.UncheckedIOException(new java.io.IOException("down")); }
            @Override public Response get(String url, Map<String, String> headers) { throw new java.io.UncheckedIOException(new java.io.IOException("down")); }
        };
        MsaRefresher.AuthException e = assertThrows(MsaRefresher.AuthException.class,
                () -> new MsaRefresher(broken).sessionFor(account(NOW.minusSeconds(10)), NOW));
        assertEquals("Can't reach Microsoft", e.getMessage());
    }
}
