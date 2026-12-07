//! Solar Social: friends, parties, Solar Chat and Clubs from the launcher.
//!
//! Calls the same `rclient` server actions the mod uses (friends.ts, chat.ts, clubs.ts); nothing here needs a
//! server change. Every call carries the signed-in Microsoft account's token through `rclient_net::call`.

use std::collections::HashMap;

use serde::Deserialize;
use serde_json::{Value, json};
pub use uuid::Uuid;

use crate::launcher;
use crate::rclient_net::{call, parse};

pub mod adapter;
pub mod join;
pub mod poll;

pub use adapter::{MAX_MESSAGE_LENGTH, SocialError, SolarChatClient, client, set_owner};

/// The last club state (Club tab, friend menu "Invite to club"); refreshed by the poll and club actions.
pub static CLUB: std::sync::RwLock<Option<ClubState>> = std::sync::RwLock::new(None);

// ---- wire types (mirror friends.ts / chat.ts / clubs.ts; uuids are 32 lower-case hex) ----

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct MeRef {
    pub uuid: String,
    #[serde(default)]
    pub name: String,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct FriendEntry {
    pub uuid: String,
    pub name: String,
    pub online: bool,
    pub r#where: String,
    #[serde(default)]
    pub server: Option<String>,
    /// Minecraft version the friend plays on, when the server reports it (see `join`).
    #[serde(default)]
    pub version: Option<String>,
    #[serde(default)]
    pub last_seen: Option<String>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct RequestEntry {
    pub uuid: String,
    pub name: String,
    #[serde(default)]
    pub at: Option<String>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct PartyMember {
    pub uuid: String,
    pub name: String,
    pub online: bool,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct PartyState {
    pub id: i64,
    pub leader: String,
    #[serde(default)]
    pub server: Option<String>,
    pub members: Vec<PartyMember>,
    #[serde(default)]
    pub invited: Vec<RequestEntry>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PartyInvite {
    pub party: i64,
    pub from: String,
    pub from_name: String,
    #[serde(default)]
    pub at: Option<String>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct FriendsState {
    pub me: MeRef,
    pub friends: Vec<FriendEntry>,
    pub incoming: Vec<RequestEntry>,
    pub outgoing: Vec<RequestEntry>,
    pub party: Option<PartyState>,
    #[serde(default)]
    pub invites: Vec<PartyInvite>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct ChatLine {
    pub id: i64,
    pub sender: String,
    pub name: String,
    pub body: String,
    #[serde(default)]
    pub at: Option<String>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct Channel {
    pub channel: String,
    pub kind: String,
    pub title: String,
    #[serde(default)]
    pub with: Option<String>,
    #[serde(default)]
    pub unread: u32,
    #[serde(default)]
    pub last: Option<ChatLine>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct ChannelList {
    pub channels: Vec<Channel>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct History {
    pub channel: String,
    pub more: bool,
    pub messages: Vec<ChatLine>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct RecentLine {
    pub id: i64,
    pub channel: String,
    pub sender: String,
    pub name: String,
    pub body: String,
    #[serde(default)]
    pub at: Option<String>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct ChatUnread {
    pub unread: u32,
    #[serde(default)]
    pub recent: Vec<RecentLine>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct ClubMember {
    pub uuid: String,
    pub name: String,
    pub role: String,
    pub online: bool,
    #[serde(default)]
    pub hours: f64,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct Club {
    pub id: i64,
    pub name: String,
    pub tag: String,
    pub color: String,
    pub owner: String,
    #[serde(default)]
    pub description: Option<String>,
    pub open: bool,
    pub role: String,
    pub members: Vec<ClubMember>,
    #[serde(default)]
    pub invited: Vec<RequestEntry>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ClubInvite {
    pub club: i64,
    pub name: String,
    pub tag: String,
    pub color: String,
    pub from: String,
    pub from_name: String,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct ClubState {
    pub me: MeRef,
    pub club: Option<Club>,
    #[serde(default)]
    pub invites: Vec<ClubInvite>,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct OpenClub {
    pub id: i64,
    pub name: String,
    pub tag: String,
    pub color: String,
    pub open: bool,
    #[serde(default)]
    pub description: Option<String>,
    pub members: u32,
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ClubTop {
    #[serde(flatten)]
    pub state: ClubState,
    #[serde(default)]
    pub open_clubs: Vec<OpenClub>,
}

#[derive(Clone, Debug, Default, PartialEq)]
pub struct ClubSettings {
    pub description: Option<String>,
    pub open: Option<bool>,
    pub color: Option<String>,
}

// ---- pure helpers ----

#[must_use]
pub fn undashed(u: Uuid) -> String {
    u.simple().to_string()
}

#[must_use]
pub fn parse_uuid(s: &str) -> Option<Uuid> {
    Uuid::parse_str(s).ok()
}

/// The server's DM channel id: `dm:<a>:<b>` with both uuids undashed and sorted.
#[must_use]
pub fn dm_channel(x: Uuid, y: Uuid) -> String {
    let (a, b) = (undashed(x), undashed(y));
    if a < b { format!("dm:{a}:{b}") } else { format!("dm:{b}:{a}") }
}

/// Stable string ↔ i32 ids for this session (the chat logic keys conversations and requests by i32).
#[derive(Clone, Debug, Default)]
pub struct Interner {
    ids: HashMap<String, i32>,
    keys: Vec<String>,
}

impl Interner {
    pub fn id(&mut self, key: &str) -> i32 {
        if let Some(id) = self.ids.get(key) {
            return *id;
        }
        self.keys.push(key.to_string());
        let id = i32::try_from(self.keys.len()).unwrap_or(i32::MAX);
        self.ids.insert(key.to_string(), id);
        id
    }

    #[must_use]
    pub fn key(&self, id: i32) -> Option<&str> {
        let index = usize::try_from(id).ok()?.checked_sub(1)?;
        self.keys.get(index).map(String::as_str)
    }
}

// ---- calls ----

async fn act<T: for<'de> Deserialize<'de> + Send + 'static>(action: &'static str, extra: Value) -> Result<T, String> {
    launcher::off_ui(async move { parse(call(action, extra).await?) }).await
}

pub async fn friends_state() -> Result<FriendsState, String> {
    act("friends_state", json!({})).await
}

pub async fn friends_sync_menu() -> Result<FriendsState, String> {
    act("friends_sync", json!({ "where": "menu" })).await
}

pub async fn friend_add(name: String) -> Result<FriendsState, String> {
    act("friend_add", json!({ "name": name })).await
}

pub async fn friend_accept(uuid: String) -> Result<FriendsState, String> {
    act("friend_accept", json!({ "uuid": uuid })).await
}

pub async fn friend_remove(uuid: String) -> Result<FriendsState, String> {
    act("friend_remove", json!({ "uuid": uuid })).await
}

pub async fn party_invite(uuid: String) -> Result<FriendsState, String> {
    act("party_invite", json!({ "uuid": uuid })).await
}

pub async fn party_accept(id: i64) -> Result<FriendsState, String> {
    act("party_accept", json!({ "party": id })).await
}

pub async fn party_decline(id: i64) -> Result<FriendsState, String> {
    act("party_decline", json!({ "party": id })).await
}

pub async fn party_leave() -> Result<FriendsState, String> {
    act("party_leave", json!({})).await
}

pub async fn party_kick(uuid: String) -> Result<FriendsState, String> {
    act("party_kick", json!({ "uuid": uuid })).await
}

pub async fn chat_channels() -> Result<Vec<Channel>, String> {
    act::<ChannelList>("chat_channels", json!({})).await.map(|l| l.channels)
}

pub async fn chat_history(channel: String, before: Option<i64>) -> Result<History, String> {
    let extra = match before {
        Some(before) => json!({ "channel": channel, "before": before }),
        None => json!({ "channel": channel }),
    };
    act("chat_history", extra).await
}

pub async fn chat_send(channel: String, body: String) -> Result<History, String> {
    act("chat_send", json!({ "channel": channel, "body": body })).await
}

pub async fn chat_read(channel: String, last_id: i64) -> Result<ChatUnread, String> {
    act("chat_read", json!({ "channel": channel, "last_id": last_id })).await
}

pub async fn chat_unread() -> Result<ChatUnread, String> {
    act("chat_unread", json!({})).await
}

pub async fn club_state() -> Result<ClubState, String> {
    act("club_state", json!({})).await
}

pub async fn club_top() -> Result<ClubTop, String> {
    act("club_top", json!({})).await
}

pub async fn club_create(name: String, tag: String) -> Result<ClubState, String> {
    act("club_create", json!({ "name": name, "tag": tag })).await
}

pub async fn club_invite(name: String) -> Result<ClubState, String> {
    act("club_invite", json!({ "name": name })).await
}

pub async fn club_accept(id: i64) -> Result<ClubState, String> {
    act("club_accept", json!({ "club": id })).await
}

pub async fn club_decline(id: i64) -> Result<ClubState, String> {
    act("club_decline", json!({ "club": id })).await
}

pub async fn club_join(id: i64) -> Result<ClubState, String> {
    act("club_join", json!({ "club": id })).await
}

pub async fn club_leave() -> Result<ClubState, String> {
    act("club_leave", json!({})).await
}

pub async fn club_kick(uuid: String) -> Result<ClubState, String> {
    act("club_kick", json!({ "uuid": uuid })).await
}

pub async fn club_promote(uuid: String) -> Result<ClubState, String> {
    act("club_promote", json!({ "uuid": uuid })).await
}

pub async fn club_demote(uuid: String) -> Result<ClubState, String> {
    act("club_demote", json!({ "uuid": uuid })).await
}

pub async fn club_settings(settings: ClubSettings) -> Result<ClubState, String> {
    let mut extra = serde_json::Map::new();
    if let Some(d) = settings.description {
        extra.insert("description".into(), json!(d));
    }
    if let Some(o) = settings.open {
        extra.insert("open".into(), json!(o));
    }
    if let Some(c) = settings.color {
        extra.insert("color".into(), json!(c));
    }
    act("club_settings", Value::Object(extra)).await
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    fn u(n: u8) -> Uuid {
        Uuid::from_bytes([n; 16])
    }

    #[test]
    fn dm_channel_sorts_and_undashes() {
        let (a, b) = (u(0x11), u(0xab));
        let lo = "11".repeat(16);
        let hi = "ab".repeat(16);
        assert_eq!(dm_channel(b, a), dm_channel(a, b));
        assert_eq!(dm_channel(a, b), format!("dm:{lo}:{hi}"));
        assert_eq!(undashed(a), lo);
        assert_eq!(parse_uuid(&hi), Some(b));
        assert_eq!(parse_uuid("nope"), None);
    }

    #[test]
    fn parses_friends_state() {
        let v = json!({
            "me": {"uuid": "11".repeat(16), "name": "Me", "hideServer": false},
            "friends": [{"uuid": "22".repeat(16), "name": "Pepa", "online": true, "where": "multiplayer",
                "server": "mc.hypixel.net", "lastSeen": "2026-12-04T10:00:00.000Z"}],
            "incoming": [{"uuid": "33".repeat(16), "name": "Karel", "at": "2026-12-04T09:00:00.000Z"}],
            "outgoing": [],
            "party": {"id": 7, "leader": "11".repeat(16), "server": null, "serverAt": null,
                "members": [{"uuid": "11".repeat(16), "name": "Me", "online": true},
                            {"uuid": "22".repeat(16), "name": "Pepa", "online": true}],
                "invited": []},
            "invites": [{"party": 9, "from": "44".repeat(16), "fromName": "Jirka", "at": null}],
            "chat": {"unread": 0, "recent": []}
        });
        let s: FriendsState = serde_json::from_value(v).unwrap();
        assert_eq!(s.friends[0].r#where, "multiplayer");
        assert_eq!(s.friends[0].server.as_deref(), Some("mc.hypixel.net"));
        assert_eq!(s.incoming[0].name, "Karel");
        assert_eq!(s.party.as_ref().unwrap().members.len(), 2);
        assert_eq!(s.invites[0].from_name, "Jirka");
    }

    #[test]
    fn parses_channels_and_history() {
        let v = json!({"channels": [
            {"channel": "party:7", "kind": "party", "title": "Party", "with": null, "unread": 0, "last": null},
            {"channel": format!("dm:{}:{}", "11".repeat(16), "22".repeat(16)), "kind": "dm", "title": "Pepa",
             "with": "22".repeat(16), "unread": 3,
             "last": {"id": 41, "sender": "22".repeat(16), "name": "Pepa", "body": "ahoj", "at": null}}
        ]});
        let c: ChannelList = serde_json::from_value(v).unwrap();
        assert_eq!(c.channels.len(), 2);
        assert_eq!(c.channels[0].last, None);
        assert_eq!(c.channels[1].unread, 3);
        assert_eq!(c.channels[1].last.as_ref().unwrap().id, 41);

        let h: History = serde_json::from_value(json!({"channel": "party:7", "more": true, "messages": [
            {"id": 5, "sender": "22".repeat(16), "name": "Pepa", "body": "a", "at": null, "mine": false}
        ]}))
        .unwrap();
        assert!(h.more);
        assert_eq!(h.messages[0].id, 5);
    }

    #[test]
    fn parses_club_state_without_club() {
        let s: ClubState =
            serde_json::from_value(json!({"me": {"uuid": "11".repeat(16), "name": "Me"}, "club": null, "invites": []}))
                .unwrap();
        assert_eq!(s.club, None);
        let t: ClubTop = serde_json::from_value(json!({
            "me": {"uuid": "11".repeat(16), "name": "Me"}, "club": null, "invites": [],
            "top": [], "openClubs": [{"id": 3, "name": "Sun", "tag": "SUN", "color": "#FFC400", "open": true,
                "description": null, "members": 4, "hours": 1.5}]
        }))
        .unwrap();
        assert_eq!(t.open_clubs[0].tag, "SUN");
    }

    #[test]
    fn interner_round_trips() {
        let mut i = Interner::default();
        let a = i.id("party:4");
        assert_eq!(a, 1);
        assert_eq!(i.id("party:4"), a);
        let b = i.id("club:2");
        assert_ne!(a, b);
        assert_eq!(i.key(a), Some("party:4"));
        assert_eq!(i.key(999), None);
    }
}
