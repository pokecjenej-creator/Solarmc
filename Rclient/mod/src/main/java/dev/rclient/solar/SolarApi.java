package dev.rclient.solar;

import com.google.gson.JsonObject;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Solar Client server calls used by the in-game menu (news, wardrobe). Authenticated actions send the game's
 * Minecraft access token in X-MC-Token, exactly like the launcher; the token goes nowhere else and is never logged.
 * All calls are asynchronous; callers apply results on the client thread.
 */
public final class SolarApi {
    private SolarApi() {}

    static final String ENDPOINT = "https://api.solarmc.fun/";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    /** A failed call; the message is meant for the player. */
    public static final class Error extends RuntimeException {
        public Error(String message) { super(message); }
    }

    public static CompletableFuture<List<Json.NewsItem>> news() {
        return call("news", null, null).thenApply(Json::parseNews);
    }

    /** Public: the partner servers admins pinned (same list the launcher shows on Home). */
    public static CompletableFuture<List<Json.FeaturedServer>> featured() {
        return call("featured", null, null).thenApply(Json::parseFeaturedServers);
    }

    public static CompletableFuture<Json.Wardrobe> wardrobe(String mcToken) {
        // dev/game test: -Drclient.testStore and -Drclient.testCosmetics answer without the network
        String testStore = System.getProperty("rclient.testStore"), testCosmetics = System.getProperty("rclient.testCosmetics");
        if (testStore != null && testCosmetics != null) {
            return CompletableFuture.supplyAsync(() -> Json.parseWardrobe(testStore, testCosmetics));
        }
        CompletableFuture<String> store = call("store", mcToken, null);
        CompletableFuture<String> cosmetics = call("cosmetics", mcToken, null);
        return store.thenCombine(cosmetics, Json::parseWardrobe);
    }

    /** Equips itemId ("none" to unequip) in slot cape/hat/aura/boots, then returns the fresh wardrobe. */
    public static CompletableFuture<Json.Wardrobe> equip(String mcToken, String slot, String itemId) {
        JsonObject extra = new JsonObject();
        extra.addProperty("slot", slot);
        extra.addProperty("item", itemId);
        return call("equip_item", mcToken, extra).thenCompose(ignored -> wardrobe(mcToken));
    }

    /** Community event playtime: you're on an event server (host is only ever an event server, see EventPing). */
    public static CompletableFuture<String> serverPing(String mcToken, String host) {
        JsonObject extra = new JsonObject();
        extra.addProperty("server", host);
        return call("server_ping", mcToken, extra);
    }

    /** Today's login streak and quests. Dev/game test: -Drclient.testDaily=&lt;json reply&gt; answers without the network. */
    public static CompletableFuture<Json.Daily> daily(String mcToken) {
        String test = System.getProperty("rclient.testDaily");
        if (test != null) return CompletableFuture.supplyAsync(() -> Json.parseDaily(test));
        return call("daily", mcToken, null).thenApply(Json::parseDaily);
    }

    /** Claims today's login reward; the reply's claimed is the coins paid. */
    public static CompletableFuture<Json.Daily> claimDaily(String mcToken) {
        if (System.getProperty("rclient.testDaily") != null) return daily(mcToken);
        return call("daily_claim", mcToken, null).thenApply(Json::parseDaily);
    }

    /** The advent calendar's 24 doors. Dev/game test: -Drclient.testAdvent=&lt;json reply&gt; answers without the network. */
    public static CompletableFuture<Json.Advent> advent(String mcToken) {
        String test = System.getProperty("rclient.testAdvent");
        if (test != null) return CompletableFuture.supplyAsync(() -> Json.parseAdvent(test));
        return call("advent", mcToken, null).thenApply(Json::parseAdvent);
    }

    /** Opens door {@code day}; the reply's claimed is what it held (the server refuses doors that aren't open yet). */
    public static CompletableFuture<Json.Advent> openAdventDoor(String mcToken, int day) {
        if (System.getProperty("rclient.testAdvent") != null) return advent(mcToken);
        JsonObject extra = new JsonObject();
        extra.addProperty("day", day);
        return call("advent_claim", mcToken, extra).thenApply(Json::parseAdvent);
    }

    /** Pinned partner server addresses (public, the same list as the launcher's Home). */
    public static CompletableFuture<List<String>> featuredServers() {
        return call("featured", null, null).thenApply(Json::parsePartnerAddresses);
    }

    /** A friends/party action (friends_sync, friend_add, party_invite, ...); every one returns the full friends state. */
    public static CompletableFuture<FriendsJson.State> friends(String action, String mcToken, JsonObject extra) {
        return call(action, mcToken, extra).thenApply(body -> {
            if (action.equals("friends_sync")) Chat.onSync(ChatJson.summaryOfSync(body)); // Solar Chat unread count
            return FriendsJson.parse(body);
        });
    }

    /** A Solar Chat action (chat_channels, chat_history, chat_send, chat_read, chat_unread); the raw reply (see ChatJson). */
    public static CompletableFuture<String> chat(String action, String mcToken, JsonObject extra) {
        return call(action, mcToken, extra);
    }

    /** A Solar Clubs action (club_state, club_create, club_top, ...); every one returns the club state. */
    public static CompletableFuture<ClubsJson.State> clubs(String action, String mcToken, JsonObject extra) {
        return call(action, mcToken, extra).thenApply(ClubsJson::parse);
    }

    /** outfits / outfit_save {name} / outfit_apply {id} / outfit_delete {id}; each returns the outfit list. */
    public static CompletableFuture<SocialJson.Outfits> outfits(String action, String mcToken, JsonObject extra) {
        return call(action, mcToken, extra).thenApply(SocialJson::parseOutfits);
    }

    /** Buys a store item for a friend with your coins. */
    public static CompletableFuture<SocialJson.GiftSent> gift(String mcToken, String itemId, String friendUuid) {
        JsonObject extra = new JsonObject();
        extra.addProperty("item", itemId);
        extra.addProperty("to_uuid", friendUuid);
        return call("gift", mcToken, extra).thenApply(SocialJson::parseGiftSent);
    }

    /** Gifts you got that haven't been shown yet; with ids, marks those as shown first. */
    public static CompletableFuture<List<SocialJson.Gift>> gifts(String mcToken, List<Long> seenIds) {
        if (seenIds == null || seenIds.isEmpty()) return call("gifts_pending", mcToken, null).thenApply(SocialJson::parseGifts);
        JsonObject extra = new JsonObject();
        com.google.gson.JsonArray ids = new com.google.gson.JsonArray();
        for (Long id : seenIds) ids.add(id);
        extra.add("ids", ids);
        return call("gifts_seen", mcToken, extra).thenApply(SocialJson::parseGifts);
    }

    public static CompletableFuture<SocialJson.Leaderboard> leaderboard(String mcToken) {
        return call("leaderboard", mcToken, null).thenApply(SocialJson::parseLeaderboard);
    }

    /** Posts a ready JSON body (with its "action") signed in as this player; used by the emote sharing. */
    public static CompletableFuture<String> post(String jsonBody, String mcToken) {
        JsonObject body = com.google.gson.JsonParser.parseString(jsonBody).getAsJsonObject();
        String action = body.get("action").getAsString();
        body.remove("action");
        return call(action, mcToken, body);
    }

    private static CompletableFuture<String> call(String action, String mcToken, JsonObject extra) {
        JsonObject body = extra == null ? new JsonObject() : extra.deepCopy();
        body.addProperty("action", action);
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(ENDPOINT))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()));
        if (mcToken != null) req.header("X-MC-Token", mcToken);
        return HTTP.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString())
                .handle((res, err) -> {
                    if (err != null) throw new Error("Can't reach the Solar Client server.");
                    return handle(res.statusCode(), res.body());
                });
    }

    /** Returns the body of a successful reply, or throws {@link Error} with the server's message. */
    static String handle(int status, String body) {
        if (status >= 200 && status < 300) return body;
        String message = Json.error(body);
        throw new Error(message != null ? message : "The Solar Client server sent an unexpected answer.");
    }

    /** The player-facing message of a failed future. */
    public static String message(Throwable t) {
        Throwable c = t instanceof CompletionException && t.getCause() != null ? t.getCause() : t;
        return c instanceof Error ? c.getMessage() : "Something went wrong.";
    }
}
