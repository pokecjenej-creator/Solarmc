//! Rclient playtime + referral client.
//!
//! Talks to the Rclient server function (Supabase). Every request carries the default
//! account's Minecraft access token; the server checks it with Mojang, so a player can only
//! act as their own account. Playtime is counted server-side from heartbeats sent while a
//! game started from this launcher is running.

use std::time::Duration;

use serde::Deserialize;
use serde_json::{Value, json};

use crate::launcher;

const API: &str = "https://api.solarmc.fun/";
const HEARTBEAT_EVERY: Duration = Duration::from_secs(60);

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct PlayerHours {
    pub name: String,
    pub hours: f64,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct Me {
    pub name: String,
    pub code: String,
    pub hours: f64,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Team {
    pub hours: f64,
    pub invites: u32,
    pub rank_hours: u32,
    pub rank_invites: u32,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Summary {
    pub me: Me,
    pub inviter: Option<PlayerHours>,
    pub invitees: Vec<PlayerHours>,
    pub team: Team,
    pub can_redeem: bool,
    #[serde(default)]
    pub is_admin: bool,
    #[serde(default)]
    pub tags: Vec<String>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct BoardRow {
    pub name: String,
    pub hours: f64,
    pub invites: u32,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Leaderboard {
    pub by_hours: Vec<BoardRow>,
    pub by_invites: Vec<BoardRow>,
}

pub(crate) async fn call(action: &str, extra: Value) -> Result<Value, String> {
    let state = launcher::state().map_err(|e| e.to_string())?;
    let account = state
        .auth
        .default_account_for_launch()
        .await
        .map_err(|e| e.to_string())?
        .filter(|a| a.is_microsoft() && !a.access_token.is_empty())
        .ok_or_else(|| "Sign in with a Microsoft (Minecraft) account to use Solar features.".to_string())?;

    let mut body = json!({ "action": action });
    if let (Value::Object(b), Value::Object(e)) = (&mut body, extra) {
        b.extend(e);
    }

    let response = state
        .services
        .requester
        .http()
        .post(API)
        .header("X-MC-Token", account.access_token)
        .json(&body)
        .timeout(Duration::from_secs(20))
        .send()
        .await
        .map_err(|_| "Can't reach the Solar Client server. Check your internet connection.".to_string())?;

    let ok = response.status().is_success();
    let value: Value = response
        .json()
        .await
        .map_err(|_| "The Solar Client server sent an unexpected answer.".to_string())?;
    if ok {
        Ok(value)
    } else {
        Err(value
            .get("error")
            .and_then(Value::as_str)
            .unwrap_or("Request failed.")
            .to_string())
    }
}

pub(crate) fn parse<T: for<'de> Deserialize<'de>>(v: Value) -> Result<T, String> {
    serde_json::from_value(v).map_err(|e| format!("Unexpected server data: {e}"))
}

pub async fn summary() -> Result<Summary, String> {
    launcher::off_ui(async { parse(call("me", json!({})).await?) }).await
}

pub async fn leaderboard() -> Result<Leaderboard, String> {
    launcher::off_ui(async { parse(call("leaderboard", json!({})).await?) }).await
}

pub async fn redeem(code: String) -> Result<Summary, String> {
    launcher::off_ui(async move { parse(call("redeem", json!({ "code": code })).await?) }).await
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct Cape {
    pub id: String,
    pub name: String,
    pub requirement: String,
    pub unlocked: bool,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct Cosmetics {
    pub equipped: String,
    pub hours: f64,
    pub invites: u32,
    pub capes: Vec<Cape>,
}

pub async fn cosmetics() -> Result<Cosmetics, String> {
    launcher::off_ui(async { parse(call("cosmetics", json!({})).await?) }).await
}

/// `cape` is a cape id, or "none" to wear no Rclient cape.
pub async fn equip(cape: String) -> Result<Cosmetics, String> {
    launcher::off_ui(async move { parse(call("equip", json!({ "cape": cape })).await?) }).await
}

// ---------------- cosmetics store (Solar coins) ----------------

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct StoreItem {
    pub id: String,
    /// "cape", "hat", "aura", "boots", "back" (wings and backpacks), "face", "pet" or "emote"
    pub slot: String,
    pub name: String,
    pub price: u32,
    pub description: String,
    pub owned: bool,
    /// "mythic", "neon", "nature" or "sweet" for the 1.0.47 collections, "" for the rest
    #[serde(default)]
    pub collection: String,
    /// sold in the store (event, gift and Solar+ items are not); servers before 1.0.47 do not say
    #[serde(default)]
    pub buyable: bool,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct Equipped {
    pub cape: String,
    pub hat: String,
    pub aura: String,
    pub boots: String,
    // 1.0.22 slots: older servers do not send them
    #[serde(default = "none")]
    pub back: String,
    #[serde(default = "none")]
    pub face: String,
    #[serde(default = "none")]
    pub pet: String,
}

fn none() -> String {
    "none".to_string()
}

impl Equipped {
    pub fn get(&self, slot: &str) -> &str {
        match slot {
            "cape" => &self.cape,
            "hat" => &self.hat,
            "aura" => &self.aura,
            "back" => &self.back,
            "face" => &self.face,
            "pet" => &self.pet,
            "boots" => &self.boots,
            // emotes are owned, never equipped
            _ => "none",
        }
    }
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Store {
    pub coins: i64,
    pub coins_per_hour: u32,
    pub coins_per_invite: u32,
    pub equipped: Equipped,
    pub items: Vec<StoreItem>,
    /// this week's discounted items (servers before 1.0.45 send none)
    #[serde(default)]
    pub offer: Option<Offer>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Offer {
    /// Monday the offer started, "2026-12-07"
    pub week: String,
    /// when it ends (RFC 3339, the next Monday 00:00 UTC)
    pub ends_at: String,
    pub items: Vec<OfferItem>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct OfferItem {
    pub id: String,
    /// the offer price
    pub price: u32,
    /// the normal price
    pub was: u32,
    /// percent off
    pub off: u32,
}

pub async fn store() -> Result<Store, String> {
    launcher::off_ui(async { parse(call("store", json!({})).await?) }).await
}

pub async fn buy(item: String) -> Result<Store, String> {
    launcher::off_ui(async move { parse(call("buy", json!({ "item": item })).await?) }).await
}

/// `item` is an item id, or "none" to take the slot off.
pub async fn equip_item(slot: String, item: String) -> Result<Store, String> {
    launcher::off_ui(async move { parse(call("equip_item", json!({ "slot": slot, "item": item })).await?) }).await
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Release {
    pub version: String,
    pub notes: String,
    /// "staged" (nobody has it) or "released"
    pub status: String,
    /// "everyone", "admins", "tag" or "player"
    pub audience: Option<String>,
    /// the tag, or the player's name
    pub audience_value: Option<String>,
    pub released_by: Option<String>,
    pub platforms: Vec<String>,
}

#[derive(Deserialize)]
struct ReleaseList {
    releases: Vec<Release>,
}

pub async fn admin_releases() -> Result<Vec<Release>, String> {
    launcher::off_ui(async { parse::<ReleaseList>(call("admin_releases", json!({})).await?).map(|l| l.releases) }).await
}

/// `audience`: "everyone", "admins", "tag" (value = tag) or "player" (value = Minecraft name).
pub async fn admin_release(version: String, audience: String, value: String) -> Result<Vec<Release>, String> {
    launcher::off_ui(async move {
        parse::<ReleaseList>(
            call("admin_release", json!({ "version": version, "audience": audience, "value": value })).await?,
        )
        .map(|l| l.releases)
    })
    .await
}

pub async fn admin_unrelease(version: String) -> Result<Vec<Release>, String> {
    launcher::off_ui(async move {
        parse::<ReleaseList>(call("admin_unrelease", json!({ "version": version })).await?).map(|l| l.releases)
    })
    .await
}

// ---------------- partners: pinned modpacks and servers ----------------

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct Featured {
    pub id: i64,
    /// "modpack" (value = Modrinth slug) or "server" (value = address)
    pub kind: String,
    pub title: String,
    pub value: String,
    pub description: String,
    pub pinned: bool,
}

#[derive(Deserialize)]
struct FeaturedList {
    featured: Vec<Featured>,
}

/// Public: the pinned partner modpacks and servers shown on Home.
pub async fn featured() -> Result<Vec<Featured>, String> {
    launcher::off_ui(async { parse::<FeaturedList>(call_public("featured").await?).map(|l| l.featured) }).await
}

pub async fn admin_featured() -> Result<Vec<Featured>, String> {
    launcher::off_ui(async { parse::<FeaturedList>(call("admin_featured", json!({})).await?).map(|l| l.featured) }).await
}

pub async fn admin_featured_add(kind: String, title: String, value: String, description: String) -> Result<Vec<Featured>, String> {
    launcher::off_ui(async move {
        parse::<FeaturedList>(
            call("admin_featured_add", json!({ "kind": kind, "title": title, "value": value, "description": description })).await?,
        )
        .map(|l| l.featured)
    })
    .await
}

pub async fn admin_featured_pin(id: i64, pinned: bool) -> Result<Vec<Featured>, String> {
    launcher::off_ui(async move {
        parse::<FeaturedList>(call("admin_featured_pin", json!({ "id": id, "pinned": pinned })).await?).map(|l| l.featured)
    })
    .await
}

pub async fn admin_featured_delete(id: i64) -> Result<Vec<Featured>, String> {
    launcher::off_ui(async move {
        parse::<FeaturedList>(call("admin_featured_delete", json!({ "id": id })).await?).map(|l| l.featured)
    })
    .await
}

pub async fn admin_give_coins(name: String, amount: i64) -> Result<AdminStats, String> {
    launcher::off_ui(async move { parse(call("admin_give_coins", json!({ "name": name, "amount": amount })).await?) }).await
}

// ---------------- skins (straight to Mojang, like the official launcher) ----------------

async fn minecraft_token() -> Result<String, String> {
    let state = launcher::state().map_err(|e| e.to_string())?;
    state
        .auth
        .default_account_for_launch()
        .await
        .map_err(|e| e.to_string())?
        .filter(|a| a.is_microsoft() && !a.access_token.is_empty())
        .map(|a| a.access_token)
        .ok_or_else(|| "Sign in with a Microsoft (Minecraft) account to change your skin.".to_string())
}

/// Uploads a 64x64 / 64x32 skin PNG from disk as the account's Minecraft skin.
pub async fn upload_skin_file(path: std::path::PathBuf, slim: bool) -> Result<(), String> {
    launcher::off_ui(async move {
        let png = std::fs::read(&path).map_err(|e| format!("Couldn't read the file: {e}"))?;
        if png.len() < 8 || &png[1..4] != b"PNG" {
            return Err("That file isn't a PNG skin.".to_string());
        }
        let token = minecraft_token().await?;
        let state = launcher::state().map_err(|e| e.to_string())?;
        let variant = if slim { oneclient_mc::SkinVariant::Slim } else { oneclient_mc::SkinVariant::Classic };
        oneclient_mc::upload_skin(&state.services.requester, &token, png, variant)
            .await
            .map(|_| ())
            .map_err(|e| format!("Mojang refused the skin: {e}"))
    })
    .await
}

/// Copies another player's current skin onto the signed-in account.
pub async fn copy_skin_from(name: String, slim: bool) -> Result<(), String> {
    launcher::off_ui(async move {
        let state = launcher::state().map_err(|e| e.to_string())?;
        let client = &state.services.requester;
        let (uuid, _) = oneclient_mc::resolve_username(client, &name)
            .await
            .map_err(|_| format!("No Minecraft player is called {name}."))?;
        let profile = oneclient_mc::fetch_player_profile(client, &uuid)
            .await
            .map_err(|e| e.to_string())?;
        let url = profile.skin_url.ok_or_else(|| format!("{name} uses the default skin."))?;
        let token = minecraft_token().await?;
        let variant = if slim || profile.is_slim { oneclient_mc::SkinVariant::Slim } else { oneclient_mc::SkinVariant::Classic };
        oneclient_mc::set_skin_from_url(client, &token, &url, variant)
            .await
            .map(|_| ())
            .map_err(|e| format!("Mojang refused the skin: {e}"))
    })
    .await
}

// ---------------- news, announcements, admin ----------------

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct NewsItem {
    pub id: i64,
    pub title: String,
    pub body: String,
    pub author: String,
    pub created_at: String,
}

#[derive(Deserialize)]
struct NewsList {
    news: Vec<NewsItem>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Announcement {
    pub id: i64,
    pub message: String,
    pub author: String,
}

#[derive(Deserialize)]
struct AnnouncementList {
    announcements: Vec<Announcement>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct AdminPlayer {
    pub name: String,
    pub hours: f64,
    pub invites: u32,
    pub cape: String,
    pub tags: Vec<String>,
    pub granted: Vec<String>,
    pub admin: bool,
    pub online: bool,
    #[serde(default)]
    pub coins: i64,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct AdminTotals {
    pub players: u32,
    pub online: u32,
    pub hours: f64,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct CapeName {
    pub id: String,
    pub name: String,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct AdminStats {
    pub players: Vec<AdminPlayer>,
    pub totals: AdminTotals,
    pub capes: Vec<CapeName>,
    /// lower-case tag -> "#RRGGBB" for every tag in use (servers from 1.0.20)
    #[serde(default, rename = "tagColors")]
    pub tag_colors: std::collections::BTreeMap<String, String>,
    /// colours to choose from for a tag
    #[serde(default, rename = "tagPalette")]
    pub tag_palette: Vec<String>,
}

/// Public: no sign-in needed to read news.
async fn call_public(action: &str) -> Result<Value, String> {
    call_public_with(action, json!({})).await
}

/// A public action with extra fields in the body (e.g. which event).
async fn call_public_with(action: &str, extra: Value) -> Result<Value, String> {
    let state = launcher::state().map_err(|e| e.to_string())?;
    let mut body = json!({ "action": action });
    if let (Value::Object(b), Value::Object(e)) = (&mut body, extra) {
        b.extend(e);
    }
    let response = state
        .services
        .requester
        .http()
        .post(API)
        .json(&body)
        .timeout(Duration::from_secs(20))
        .send()
        .await
        .map_err(|_| "Can't reach the Solar Client server.".to_string())?;
    response.json().await.map_err(|_| "The Solar Client server sent an unexpected answer.".to_string())
}

pub async fn news() -> Result<Vec<NewsItem>, String> {
    launcher::off_ui(async { parse::<NewsList>(call_public("news").await?).map(|l| l.news) }).await
}

pub async fn admin_stats() -> Result<AdminStats, String> {
    launcher::off_ui(async { parse(call("admin_stats", json!({})).await?) }).await
}

pub async fn admin_news_post(title: String, body: String) -> Result<Vec<NewsItem>, String> {
    launcher::off_ui(async move {
        parse::<NewsList>(call("admin_news_post", json!({ "title": title, "body": body })).await?).map(|l| l.news)
    })
    .await
}

pub async fn admin_news_delete(id: i64) -> Result<Vec<NewsItem>, String> {
    launcher::off_ui(async move { parse::<NewsList>(call("admin_news_delete", json!({ "id": id })).await?).map(|l| l.news) })
        .await
}

pub async fn admin_announce(message: String, hours: u32) -> Result<(), String> {
    launcher::off_ui(async move { call("admin_announce", json!({ "message": message, "hours": hours })).await.map(|_| ()) })
        .await
}

pub async fn admin_give_cape(name: String, cape: String, remove: bool) -> Result<AdminStats, String> {
    launcher::off_ui(async move {
        parse(call("admin_give_cape", json!({ "name": name, "cape": cape, "remove": remove })).await?)
    })
    .await
}

pub async fn admin_set_tags(name: String, tags: Vec<String>) -> Result<AdminStats, String> {
    launcher::off_ui(async move { parse(call("admin_set_tags", json!({ "name": name, "tags": tags })).await?) }).await
}

/// Colour of a tag in the in-game tab list (`color` is "#RRGGBB").
pub async fn admin_tag_color(tag: String, color: String) -> Result<AdminStats, String> {
    launcher::off_ui(async move { parse(call("admin_tag_color", json!({ "tag": tag, "color": color })).await?) }).await
}

pub async fn admin_set_admin(name: String, admin: bool) -> Result<AdminStats, String> {
    launcher::off_ui(async move { parse(call("admin_set_admin", json!({ "name": name, "admin": admin })).await?) }).await
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct ImageUpload {
    upload_url: String,
    public_url: String,
    content_type: String,
}

/// Uploads an image for news/announcements to the public bucket and returns its public URL.
pub async fn admin_upload_image(path: std::path::PathBuf) -> Result<String, String> {
    launcher::off_ui(async move {
        let ext = path
            .extension()
            .and_then(|e| e.to_str())
            .unwrap_or("")
            .to_ascii_lowercase();
        let bytes = tokio::fs::read(&path).await.map_err(|e| format!("Can't read the image: {e}"))?;
        if bytes.len() > 8 * 1024 * 1024 {
            return Err("The image is too big (max 8 MB).".into());
        }
        let up: ImageUpload = parse(call("admin_image_upload", json!({ "ext": ext })).await?)?;
        let state = launcher::state().map_err(|e| e.to_string())?;
        let response = state
            .services
            .requester
            .http()
            .put(&up.upload_url)
            .header("Content-Type", up.content_type)
            .body(bytes)
            .timeout(Duration::from_secs(120))
            .send()
            .await
            .map_err(|_| "Image upload failed. Check your internet connection.".to_string())?;
        if !response.status().is_success() {
            return Err(format!("Image upload failed ({}).", response.status()));
        }
        Ok(up.public_url)
    })
    .await
}

/// Discord-style text -> Markdown the launcher renders: every line break counts, and `-# text` is small print.
pub fn discord_markdown(text: &str) -> String {
    let mut out = String::with_capacity(text.len() + 16);
    let mut in_code = false;
    for line in text.lines() {
        if line.trim_start().starts_with("```") {
            in_code = !in_code;
            out.push_str(line);
        } else if in_code || line.trim().is_empty() {
            out.push_str(line);
        } else if let Some(small) = line.strip_prefix("-# ") {
            out.push_str(&format!("*{}*  ", small.trim()));
        } else {
            out.push_str(line);
            out.push_str("  ");
        }
        out.push('\n');
    }
    out
}

/// Markdown -> plain text for notifications (images become "[image]").
pub fn plain_text(text: &str) -> String {
    let mut out = String::new();
    for line in text.lines() {
        let mut l = line.trim_start_matches(['#', '>']).trim_start().to_string();
        l = l.strip_prefix("-# ").map(str::to_string).unwrap_or(l);
        while let Some(start) = l.find("![") {
            let Some(end) = l[start..].find(')') else { break };
            l.replace_range(start..start + end + 1, "[image]");
        }
        for mark in ["**", "__", "~~", "`", "*"] {
            l = l.replace(mark, "");
        }
        if !l.trim().is_empty() {
            if !out.is_empty() {
                out.push('\n');
            }
            out.push_str(l.trim());
        }
    }
    out
}

fn last_announcement_file() -> Option<std::path::PathBuf> {
    oneclient_common::paths::data_dir().ok().map(|d| d.join("solar-last-announcement"))
}

/// Shows new admin announcements as notifications (once each), checking every five minutes.
pub fn spawn_announcements() {
    tokio::spawn(async {
        let mut tick = tokio::time::interval(Duration::from_secs(300));
        loop {
            tick.tick().await;
            let Ok(state) = launcher::state() else { continue };
            let file = last_announcement_file();
            let since: i64 = file
                .as_ref()
                .and_then(|f| std::fs::read_to_string(f).ok())
                .and_then(|s| s.trim().parse().ok())
                .unwrap_or(0);
            let Ok(value) = call("announcements", json!({ "since": since })).await else { continue };
            let Ok(list) = parse::<AnnouncementList>(value) else { continue };
            let mut newest = since;
            for a in list.announcements.iter().rev() {
                state
                    .services
                    .events
                    .notify(format!("Announcement from {}", a.author))
                    .body(plain_text(&a.message))
                    .send();
                newest = newest.max(a.id);
            }
            if newest > since
                && let Some(f) = &file
            {
                let _ = std::fs::write(f, newest.to_string());
            }
        }
    });
}

/// Sends a heartbeat every minute while any game launched from Rclient is running.
pub fn spawn_heartbeat() {
    tokio::spawn(async {
        let mut tick = tokio::time::interval(HEARTBEAT_EVERY);
        loop {
            tick.tick().await;
            let Ok(state) = launcher::state() else { continue };
            if state.games.running_ids().is_empty() {
                continue;
            }
            if let Err(err) = call("heartbeat", json!({})).await {
                tracing::debug!("rclient heartbeat failed: {err}");
            }
        }
    });
}

pub fn format_hours(hours: f64) -> String {
    if hours < 1.0 {
        format!("{} min", (hours * 60.0).round() as i64)
    } else {
        format!("{hours:.1} h")
    }
}

// ---------------- community events (Corrupted Universe, Winter Holidays) ----------------

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct EventReward {
    pub hours: i64,
    pub id: String,
    pub slot: String,
    pub name: String,
    pub description: String,
    pub unlocked: bool,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct EventCoinReward {
    pub hours: i64,
    pub coins: i64,
    pub claimed: bool,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct EventTop {
    pub name: String,
    pub hours: f64,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CommunityEvent {
    #[serde(default)]
    pub id: String,
    pub name: String,
    /// the event server, or "" for playtime events (every minute with Solar Client counts)
    #[serde(default)]
    pub server: String,
    pub goal_hours: i64,
    pub hours: f64,
    pub players: i64,
    pub online: i64,
    #[serde(default)]
    pub my_hours: f64,
    /// false until an admin launches the event (hours only count while it runs)
    #[serde(default)]
    pub active: bool,
    #[serde(default)]
    pub coin_rewards: Vec<EventCoinReward>,
    pub rewards: Vec<EventReward>,
    pub top: Vec<EventTop>,
    /// playtime events run by date: ISO start and end (end = first moment after the last day)
    #[serde(default)]
    pub starts_at: Option<String>,
    #[serde(default)]
    pub ends_at: Option<String>,
}

/// The Corrupted Universe event: community hours, rewards and top players (with your own hours when signed in).
pub async fn community_event() -> Result<CommunityEvent, String> {
    community_event_by_id("cu").await
}

/// Any community event by id ("cu", "holiday").
pub async fn community_event_by_id(id: &'static str) -> Result<CommunityEvent, String> {
    launcher::off_ui(async move {
        let v = match call("event", json!({ "event": id })).await {
            Ok(v) => v,
            // not signed in: the event is public, just without your own hours
            Err(_) => call_public_with("event", json!({ "event": id })).await?,
        };
        parse::<CommunityEvent>(v)
    })
    .await
}

// ---------------- advent calendar (1-24 December, catch-up until 6 January) ----------------

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct AdventItem {
    pub id: String,
    pub slot: String,
    pub name: String,
    #[serde(default)]
    pub description: String,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct AdventDoor {
    pub day: u32,
    #[serde(default)]
    pub coins: i64,
    /// a winter cosmetic instead of coins (days 6, 12, 18, 24)
    #[serde(default)]
    pub item: Option<AdventItem>,
    #[serde(default)]
    pub claimed: bool,
    /// the server lets you open it now
    #[serde(default)]
    pub openable: bool,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct AdventOpened {
    pub day: u32,
    #[serde(default)]
    pub coins: i64,
    #[serde(default)]
    pub item: Option<AdventItem>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AdventState {
    pub year: i32,
    pub today: String,
    /// doors that have come (catch-up included)
    pub open: u32,
    /// false before 1 December and after the last catch-up day
    pub active: bool,
    #[serde(default)]
    pub last_day: String,
    #[serde(default)]
    pub reset_at: String,
    /// playtime still needed today before doors open
    #[serde(default)]
    pub need_minutes: i64,
    #[serde(default)]
    pub coins: i64,
    pub doors: Vec<AdventDoor>,
    /// what advent_claim just opened
    #[serde(default)]
    pub claimed: Option<AdventOpened>,
}

impl AdventState {
    pub fn ready(&self) -> usize {
        self.doors.iter().filter(|d| d.openable).count()
    }
}

pub async fn advent() -> Result<AdventState, String> {
    launcher::off_ui(async { parse::<AdventState>(call("advent", json!({})).await?) }).await
}

/// Opens one door; the server refuses doors that haven't come yet or were opened already.
pub async fn advent_claim(day: u32) -> Result<AdventState, String> {
    launcher::off_ui(async move { parse::<AdventState>(call("advent_claim", json!({ "day": day })).await?) }).await
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AdminEvent {
    pub id: String,
    pub name: String,
    pub server: String,
    pub active: bool,
    pub hours: f64,
    pub goal_hours: i64,
}

#[derive(Deserialize)]
struct AdminEventList {
    events: Vec<AdminEvent>,
}

/// A store item as the weekly-offer editor lists it.
#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct AdminOfferItem {
    pub id: String,
    pub name: String,
    pub slot: String,
    pub price: u32,
}

/// This week's offer, whether an admin picked it (else it is automatic), and every store item to pick from.
#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct AdminOffer {
    pub offer: Offer,
    pub pinned: bool,
    pub items: Vec<AdminOfferItem>,
}

pub async fn admin_offer() -> Result<AdminOffer, String> {
    launcher::off_ui(async { parse(call("admin_offer", json!({})).await?) }).await
}

/// Sets this week's offer as (item id, percent off); an empty list goes back to the automatic offer.
pub async fn admin_offer_set(items: Vec<(String, u32)>) -> Result<AdminOffer, String> {
    let items: Vec<_> = items.into_iter().map(|(id, off)| json!({ "id": id, "off": off })).collect();
    launcher::off_ui(async move { parse(call("admin_offer_set", json!({ "items": items })).await?) }).await
}

pub async fn admin_events() -> Result<Vec<AdminEvent>, String> {
    launcher::off_ui(async { parse::<AdminEventList>(call("admin_events", json!({})).await?).map(|l| l.events) }).await
}

/// Launches (active = true) or stops a community event. Launching also posts a news item.
pub async fn admin_event_set(event: String, active: bool) -> Result<Vec<AdminEvent>, String> {
    launcher::off_ui(async move {
        parse::<AdminEventList>(call("admin_event_set", json!({ "event": event, "active": active })).await?).map(|l| l.events)
    })
    .await
}

// ---------------- Solar+ (pay what you want on Ko-fi; server: solar-plus.ts) ----------------

/// Your Solar+: the code to put in the Ko-fi message, the tier that counts now (0 = none) and until when.
#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlusStatus {
    pub code: String,
    pub tier: u8,
    #[serde(default)]
    pub until: Option<String>,
    #[serde(default)]
    pub kofi_url: Option<String>,
    #[serde(default)]
    pub coins: i64,
}

pub async fn plus_status() -> Result<PlusStatus, String> {
    launcher::off_ui(async { parse(call("plus_status", json!({})).await?) }).await
}

/// A Ko-fi payment that came without a valid Solar+ code (admins give it to a player).
#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct KofiPayment {
    pub txn: String,
    pub amount: f64,
    pub currency: String,
    pub czk: f64,
    #[serde(default)]
    pub code: Option<String>,
    #[serde(default)]
    pub from: String,
    #[serde(default)]
    pub at: String,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlusAdmin {
    #[serde(default)]
    pub kofi_url: Option<String>,
    #[serde(default)]
    pub unassigned: Vec<KofiPayment>,
}

/// Admin: the Ko-fi page and the unassigned payments; `kofi_url` also saves a new Ko-fi page.
pub async fn admin_plus(kofi_url: Option<String>) -> Result<PlusAdmin, String> {
    launcher::off_ui(async move {
        let body = match kofi_url {
            Some(u) => json!({ "kofiUrl": u }),
            None => json!({}),
        };
        parse(call("admin_plus", body).await?)
    })
    .await
}

pub async fn admin_plus_assign(txn: String, name: String) -> Result<PlusAdmin, String> {
    launcher::off_ui(async move { parse(call("admin_plus_assign", json!({ "txn": txn, "name": name })).await?) }).await
}

#[cfg(test)]
mod plus_tests {
    use super::*;

    #[test]
    fn plus_status_reads_the_server_reply() {
        let s: PlusStatus = parse(json!({
            "code": "SOLAR-AB12CD", "tier": 2, "until": "2027-01-05T12:00:00Z",
            "kofiUrl": "https://ko-fi.com/solar", "coins": 3000
        }))
        .unwrap();
        assert_eq!(s.code, "SOLAR-AB12CD");
        assert_eq!(s.tier, 2);
        assert_eq!(s.kofi_url.as_deref(), Some("https://ko-fi.com/solar"));
        let none: PlusStatus = parse(json!({ "code": "SOLAR-AB12CD", "tier": 0, "until": null, "kofiUrl": null })).unwrap();
        assert_eq!((none.tier, none.until, none.kofi_url), (0, None, None));
    }

    #[test]
    fn admin_plus_reads_unassigned_payments() {
        let a: PlusAdmin = parse(json!({ "kofiUrl": null, "unassigned": [
            { "txn": "t1", "amount": 4.0, "currency": "EUR", "czk": 100.0, "code": null, "from": "Pepa", "at": "2026-12-06T10:00:00Z" }
        ]}))
        .unwrap();
        assert_eq!(a.unassigned.len(), 1);
        assert_eq!(a.unassigned[0].czk, 100.0);
    }
}