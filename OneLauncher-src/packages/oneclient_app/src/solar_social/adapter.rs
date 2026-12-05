//! The Solar backend under OneClient's chat logic: the same method names and `oneclient_polyplus` model types the
//! chat hooks used with Poly+, answered by the Solar server actions (chat_*, friend_*).

use std::collections::HashMap;
use std::sync::{Arc, Mutex, RwLock};
use std::time::{Duration, Instant};

use chrono::{DateTime, FixedOffset};
use oneclient_polyplus::{
    BlockedPlayer, CursorPage, Friend, FriendRequest, GroupKind, GroupMessage, GroupSummary,
    IncomingSessionInvite, LastMessage, PlayerStatus, RelationshipKind, ResolvedPlayer,
};

use super::{
    Channel, ChatLine, ChatUnread, ClubState, FriendEntry, FriendsState, History, Interner, Uuid,
    dm_channel, parse_uuid, undashed,
};

/// Server `MAX_BODY` in chat.ts.
pub const MAX_MESSAGE_LENGTH: usize = 256;

/// friends_state answers this fresh are shared (load_roster asks for friends + both request lists at once).
const STATE_FRESH: Duration = Duration::from_secs(2);

const ACCESS_LOST: [&str; 4] = [
    "Unknown chat.",
    "You can only message friends.",
    "You're not in that party any more.",
    "You're not in that club any more.",
];

const UNSUPPORTED: &str = "Not available in Solar Client.";

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct SocialError {
    pub status: u16,
    pub message: String,
}

impl SocialError {
    /// A server error text; losing access to a chat counts as 403 so the chat logic drops the conversation.
    #[must_use]
    pub fn from_server(message: String) -> Self {
        let status = if ACCESS_LOST.contains(&message.as_str()) { 403 } else { 400 };
        Self { status, message }
    }

    fn unsupported() -> Self {
        Self { status: 400, message: UNSUPPORTED.to_string() }
    }

    #[must_use]
    pub fn status(&self) -> Option<u16> {
        Some(self.status)
    }

    #[must_use]
    pub fn is_forbidden(&self) -> bool {
        self.status == 403
    }

    #[must_use]
    pub fn is_not_found(&self) -> bool {
        self.status == 404
    }

    #[must_use]
    pub fn is_unauthorized(&self) -> bool {
        self.status == 401
    }
}

impl std::fmt::Display for SocialError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.write_str(&self.message)
    }
}

impl std::error::Error for SocialError {}

type Res<T> = Result<T, SocialError>;

fn server<T>(r: Result<T, String>) -> Res<T> {
    r.map_err(SocialError::from_server)
}

fn epoch() -> DateTime<FixedOffset> {
    DateTime::UNIX_EPOCH.fixed_offset()
}

fn time(at: Option<&str>) -> DateTime<FixedOffset> {
    at.and_then(|a| DateTime::parse_from_rfc3339(a).ok()).unwrap_or_else(epoch)
}

fn uuid_or_nil(s: &str) -> Uuid {
    parse_uuid(s).unwrap_or(Uuid::nil())
}

// ---- pure mapping ----

pub(crate) fn channel_to_group(c: &Channel, me: Uuid, ids: &mut Interner) -> GroupSummary {
    let kind = match c.kind.as_str() {
        "dm" => GroupKind::Dm,
        "party" => GroupKind::Party,
        "club" => GroupKind::Group,
        _ => GroupKind::Unknown,
    };
    let members = match c.with.as_deref().and_then(parse_uuid) {
        Some(with) => vec![me, with],
        None => vec![me],
    };
    GroupSummary {
        id: ids.id(&c.channel),
        kind,
        name: Some(c.title.clone()),
        members,
        last_message: c.last.as_ref().map(|l| LastMessage {
            content: l.body.clone(),
            sender: uuid_or_nil(&l.sender),
            sent_at: time(l.at.as_deref()),
        }),
        unread: c.unread > 0,
        special: false,
        awaiting_reply: false,
    }
}

/// `ChatState::set_messages` sorts by id, so the server's oldest-first order can stay as it is.
pub(crate) fn line_to_message(l: &ChatLine) -> GroupMessage {
    GroupMessage {
        id: l.id,
        sender: uuid_or_nil(&l.sender),
        content: l.body.clone(),
        sent_at: time(l.at.as_deref()),
        edited_at: None,
        session_invite: None,
    }
}

/// The message chat_send just stored: the newest line from me in the page it returns. The server cleans the text
/// (colour codes, tabs, invisible characters), so the body can differ from what was typed; it holds a per-sender
/// lock while inserting, so the newest own line is the one just sent.
pub(crate) fn pick_sent(h: &History, me: Uuid) -> Option<ChatLine> {
    let me = undashed(me);
    h.messages.iter().rev().find(|l| l.sender == me).cloned()
}

pub(crate) fn friend_of(e: &FriendEntry) -> Friend {
    Friend {
        player: uuid_or_nil(&e.uuid),
        kind: RelationshipKind::Friend,
        since: time(e.last_seen.as_deref()),
        online: e.online,
    }
}

// ---- the client ----

#[derive(Default)]
struct Cache {
    channels: Interner,
    requests: Interner,
    friends: Option<(Instant, FriendsState)>,
    unread: HashMap<i32, u32>,
    local_dms: HashMap<i32, GroupSummary>,
    last_channels: Vec<Channel>,
    names: HashMap<Uuid, String>,
}

pub struct SolarChatClient {
    me: Uuid,
    cache: Mutex<Cache>,
    state_turn: tokio::sync::Mutex<()>,
}

static CLIENT: RwLock<Option<Arc<SolarChatClient>>> = RwLock::new(None);

/// The signed-in Microsoft account's client, or `None` (signed out / offline account).
#[must_use]
pub fn client() -> Option<Arc<SolarChatClient>> {
    CLIENT.read().ok().and_then(|c| c.clone())
}

/// Called when the launcher's chat owner changes (`Actions::sync_chat_owner`).
pub fn set_owner(owner: Option<Uuid>) {
    let Ok(mut current) = CLIENT.write() else { return };
    if current.as_ref().map(|c| c.me) == owner {
        return;
    }
    *current = owner.map(|me| Arc::new(SolarChatClient::new(me)));
    if let Ok(mut club) = super::CLUB.write() {
        *club = None;
    }
}

impl SolarChatClient {
    #[must_use]
    pub fn new(me: Uuid) -> Self {
        Self { me, cache: Mutex::new(Cache::default()), state_turn: tokio::sync::Mutex::new(()) }
    }

    #[must_use]
    pub fn me(&self) -> Uuid {
        self.me
    }

    fn with<R>(&self, f: impl FnOnce(&mut Cache) -> R) -> R {
        let mut cache = self.cache.lock().unwrap_or_else(std::sync::PoisonError::into_inner);
        f(&mut cache)
    }

    fn channel_of(&self, group: i32) -> Res<String> {
        self.with(|c| c.channels.key(group).map(str::to_string))
            .ok_or_else(|| SocialError::from_server("Unknown chat.".into()))
    }

    #[must_use]
    pub fn group_for_channel(&self, channel: &str) -> i32 {
        self.with(|c| c.channels.id(channel))
    }

    #[must_use]
    pub fn channel_for_group(&self, group: i32) -> Option<String> {
        self.with(|c| c.channels.key(group).map(str::to_string))
    }

    /// The channels the last conversation refresh saw (the poll's toast source).
    #[must_use]
    pub fn last_channels(&self) -> Vec<Channel> {
        self.with(|c| c.last_channels.clone())
    }

    #[must_use]
    pub fn unread_count(&self, group: i32) -> u32 {
        self.with(|c| c.unread.get(&group).copied().unwrap_or(0))
    }

    #[must_use]
    pub fn presence(&self, player: Uuid) -> Option<FriendEntry> {
        let key = undashed(player);
        self.with(|c| c.friends.as_ref().and_then(|(_, s)| s.friends.iter().find(|f| f.uuid == key).cloned()))
    }

    /// The last friends state (party, invites…) any call brought back.
    #[must_use]
    pub fn friends_snapshot(&self) -> Option<FriendsState> {
        self.with(|c| c.friends.as_ref().map(|(_, s)| s.clone()))
    }

    fn note_names<'a>(&self, names: impl IntoIterator<Item = (&'a str, &'a str)>) {
        self.with(|c| {
            for (uuid, name) in names {
                if let Some(id) = parse_uuid(uuid) {
                    c.names.insert(id, name.to_string());
                }
            }
        });
    }

    /// Stores a friends state any action returned (they all return the full state).
    pub fn keep_state(&self, s: FriendsState) {
        let mut names: Vec<(String, String)> = Vec::new();
        names.extend(s.friends.iter().map(|f| (f.uuid.clone(), f.name.clone())));
        names.extend(s.incoming.iter().chain(&s.outgoing).map(|r| (r.uuid.clone(), r.name.clone())));
        if let Some(p) = &s.party {
            names.extend(p.members.iter().map(|m| (m.uuid.clone(), m.name.clone())));
        }
        names.push((s.me.uuid.clone(), s.me.name.clone()));
        self.note_names(names.iter().map(|(u, n)| (u.as_str(), n.as_str())));
        self.with(|c| c.friends = Some((Instant::now(), s)));
    }

    pub fn keep_club(&self, s: &ClubState) {
        if let Some(club) = &s.club {
            self.note_names(club.members.iter().map(|m| (m.uuid.as_str(), m.name.as_str())));
        }
    }

    async fn state(&self) -> Res<FriendsState> {
        let _turn = self.state_turn.lock().await;
        if let Some(s) = self.with(|c| c.friends.as_ref().filter(|(at, _)| at.elapsed() < STATE_FRESH).map(|(_, s)| s.clone())) {
            return Ok(s);
        }
        let s = server(super::friends_state().await)?;
        self.keep_state(s.clone());
        Ok(s)
    }

    fn request(&self, r: &super::RequestEntry) -> FriendRequest {
        FriendRequest {
            id: self.with(|c| c.requests.id(&r.uuid)),
            player: uuid_or_nil(&r.uuid),
            created_at: time(r.at.as_deref()),
        }
    }

    fn request_uuid(&self, id: i32) -> Res<String> {
        self.with(|c| c.requests.key(id).map(str::to_string))
            .ok_or_else(|| SocialError::from_server("Unknown player.".into()))
    }

    // ---- roster ----

    pub async fn friends(&self) -> Res<Vec<Friend>> {
        Ok(self.state().await?.friends.iter().map(friend_of).collect())
    }

    pub async fn incoming_requests(&self) -> Res<Vec<FriendRequest>> {
        let s = self.state().await?;
        Ok(s.incoming.iter().map(|r| self.request(r)).collect())
    }

    pub async fn outgoing_requests(&self) -> Res<Vec<FriendRequest>> {
        let s = self.state().await?;
        Ok(s.outgoing.iter().map(|r| self.request(r)).collect())
    }

    pub async fn blocked(&self) -> Res<Vec<BlockedPlayer>> {
        Ok(Vec::new())
    }

    async fn friends_action(&self, r: Result<FriendsState, String>) -> Res<()> {
        let s = server(r)?;
        self.keep_state(s);
        Ok(())
    }

    pub async fn add_friend(&self, name: &str) -> Res<()> {
        self.friends_action(super::friend_add(name.trim().to_string()).await).await
    }

    pub async fn accept_request(&self, id: i32) -> Res<()> {
        let uuid = self.request_uuid(id)?;
        self.friends_action(super::friend_accept(uuid).await).await
    }

    pub async fn decline_request(&self, id: i32) -> Res<()> {
        let uuid = self.request_uuid(id)?;
        self.friends_action(super::friend_remove(uuid).await).await
    }

    pub async fn cancel_request(&self, id: i32) -> Res<()> {
        self.decline_request(id).await
    }

    pub async fn remove_friend(&self, player: Uuid) -> Res<()> {
        self.friends_action(super::friend_remove(undashed(player)).await).await
    }

    pub async fn resolve_players(&self, ids: &[Uuid]) -> Res<Vec<ResolvedPlayer>> {
        Ok(self.with(|c| {
            ids.iter()
                .filter_map(|id| c.names.get(id).map(|name| ResolvedPlayer { id: *id, username: name.clone() }))
                .collect()
        }))
    }

    // ---- conversations ----

    /// Conversations from `chat_channels`, plus DMs opened here that have no message yet (the server leaves
    /// empty DMs out); a local DM drops out of that list once the server lists it.
    pub fn page_from_channels(&self, channels: &[Channel]) -> Vec<GroupSummary> {
        let me = self.me;
        let club_members: Vec<Uuid> = super::CLUB
            .read()
            .ok()
            .and_then(|c| c.as_ref().and_then(|s| s.club.as_ref()).map(|club| club.members.iter().filter_map(|m| parse_uuid(&m.uuid)).collect()))
            .unwrap_or_default();
        self.with(|c| {
            let party_members: Vec<Uuid> = c
                .friends
                .as_ref()
                .and_then(|(_, s)| s.party.as_ref())
                .map(|p| p.members.iter().filter_map(|m| parse_uuid(&m.uuid)).collect())
                .unwrap_or_default();
            let mut items: Vec<GroupSummary> =
                channels.iter().map(|ch| channel_to_group(ch, me, &mut c.channels)).collect();
            // party / club heads and "n online" in the thread header
            for g in &mut items {
                let members = match g.kind {
                    GroupKind::Party => &party_members,
                    GroupKind::Group => &club_members,
                    _ => continue,
                };
                if !members.is_empty() {
                    g.members = members.clone();
                }
            }
            for (ch, g) in channels.iter().zip(&items) {
                c.unread.insert(g.id, ch.unread);
                if let Some(l) = &ch.last {
                    if let Some(id) = parse_uuid(&l.sender) {
                        c.names.insert(id, l.name.clone());
                    }
                }
            }
            c.last_channels = channels.to_vec();
            c.local_dms.retain(|id, _| !items.iter().any(|g| g.id == *id));
            items.extend(c.local_dms.values().cloned());
            items
        })
    }

    pub async fn groups_page(&self, _cursor: Option<&str>, _limit: u64) -> Res<CursorPage<GroupSummary>> {
        let channels = server(super::chat_channels().await)?;
        Ok(CursorPage { items: self.page_from_channels(&channels), cursor: None })
    }

    /// The DM with `player` without a server call (its id is fixed); kept locally until it has a message.
    pub fn open_dm_local(&self, player: Uuid, name: &str) -> GroupSummary {
        let channel = Channel {
            channel: dm_channel(self.me, player),
            kind: "dm".into(),
            title: name.to_string(),
            with: Some(undashed(player)),
            unread: 0,
            last: None,
        };
        let me = self.me;
        self.with(|c| {
            let g = channel_to_group(&channel, me, &mut c.channels);
            c.local_dms.insert(g.id, g.clone());
            g
        })
    }

    pub async fn open_direct_message(&self, player: Uuid) -> Res<GroupSummary> {
        let name = self.with(|c| c.names.get(&player).cloned()).unwrap_or_default();
        Ok(self.open_dm_local(player, &name))
    }

    fn keep_history(&self, h: &History) {
        self.note_names(h.messages.iter().map(|l| (l.sender.as_str(), l.name.as_str())));
    }

    pub async fn messages(&self, group: i32, before: Option<i64>, _limit: Option<u64>) -> Res<Vec<GroupMessage>> {
        let channel = self.channel_of(group)?;
        let h = server(super::chat_history(channel, before).await)?;
        self.keep_history(&h);
        Ok(h.messages.iter().map(line_to_message).collect())
    }

    pub async fn send_message(&self, group: i32, content: &str, _key: Uuid) -> Res<GroupMessage> {
        let channel = self.channel_of(group)?;
        let h = server(super::chat_send(channel, content.to_string()).await)?;
        self.keep_history(&h);
        pick_sent(&h, self.me)
            .map(|l| line_to_message(&l))
            .ok_or_else(|| SocialError::from_server("Sent, but the message didn't come back. Reopen the chat.".into()))
    }

    pub async fn mark_read(&self, group: i32, message_id: i64) -> Res<()> {
        let channel = self.channel_of(group)?;
        let u: ChatUnread = server(super::chat_read(channel, message_id).await)?;
        let _ = u;
        self.with(|c| c.unread.insert(group, 0));
        Ok(())
    }

    // ---- Poly+-only features: not on the Solar server ----

    pub async fn edit_message(&self, _group: i32, _id: i64, _content: &str) -> Res<GroupMessage> {
        Err(SocialError::unsupported())
    }

    pub async fn delete_message(&self, _group: i32, _id: i64) -> Res<()> {
        Err(SocialError::unsupported())
    }

    pub async fn block(&self, _player: Uuid) -> Res<()> {
        Err(SocialError::unsupported())
    }

    pub async fn unblock(&self, _player: Uuid) -> Res<()> {
        Err(SocialError::unsupported())
    }

    pub async fn create_group(&self, _name: &str, _members: &[Uuid]) -> Res<GroupSummary> {
        Err(SocialError::unsupported())
    }

    pub async fn add_member(&self, _group: i32, _player: Uuid) -> Res<()> {
        Err(SocialError::unsupported())
    }

    pub async fn remove_member(&self, _group: i32, _player: Uuid) -> Res<()> {
        Err(SocialError::unsupported())
    }

    pub async fn rename_group(&self, _group: i32, _name: &str) -> Res<()> {
        Err(SocialError::unsupported())
    }

    /// No world invites on the Solar server: an empty list keeps the old invite paths idle.
    pub async fn incoming_session_invites(&self) -> Res<Vec<IncomingSessionInvite>> {
        Ok(Vec::new())
    }

    pub async fn decline_session_invite(&self, _id: i32) -> Res<()> {
        Ok(())
    }

    pub async fn is_special_chat_target(&self) -> Res<bool> {
        Ok(false)
    }

    pub async fn status(&self) -> Res<PlayerStatus> {
        Ok(PlayerStatus::Online)
    }

    pub async fn set_status(&self, _status: PlayerStatus) -> Res<()> {
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::chat::ChatState;

    fn u(n: u8) -> Uuid {
        Uuid::from_bytes([n; 16])
    }

    fn line(id: i64, sender: Uuid, body: &str) -> ChatLine {
        ChatLine { id, sender: undashed(sender), name: "x".into(), body: body.into(), at: None }
    }

    fn dm(me: Uuid, them: Uuid, unread: u32, last: Option<ChatLine>) -> Channel {
        Channel {
            channel: dm_channel(me, them),
            kind: "dm".into(),
            title: "Pepa".into(),
            with: Some(undashed(them)),
            unread,
            last,
        }
    }

    #[test]
    fn server_errors_keep_their_text() {
        let e = SocialError::from_server("Slow down a little.".into());
        assert_eq!(e.to_string(), "Slow down a little.");
        assert_eq!(e.status(), Some(400));
        assert!(!e.is_forbidden());
    }

    #[test]
    fn lost_access_is_forbidden() {
        for m in [
            "Unknown chat.",
            "You can only message friends.",
            "You're not in that party any more.",
            "You're not in that club any more.",
        ] {
            assert!(SocialError::from_server(m.into()).is_forbidden(), "{m}");
        }
    }

    #[test]
    fn club_channel_maps_to_group() {
        let (me, them) = (u(1), u(2));
        let mut ids = Interner::default();
        let club = Channel {
            channel: "club:3".into(),
            kind: "club".into(),
            title: "Sun".into(),
            with: None,
            unread: 2,
            last: Some(line(9, them, "hi")),
        };
        let g = channel_to_group(&club, me, &mut ids);
        assert_eq!(g.kind, GroupKind::Group);
        assert!(g.unread);
        assert_eq!(g.name.as_deref(), Some("Sun"));
        assert_eq!(g.last_message.as_ref().unwrap().content, "hi");
        assert_eq!(ids.key(g.id), Some("club:3"));

        let d = channel_to_group(&dm(me, them, 0, None), me, &mut ids);
        assert_eq!(d.kind, GroupKind::Dm);
        assert!(!d.unread);
        assert_eq!(d.members, vec![me, them]);
    }

    #[test]
    fn history_maps_in_chat_state_order() {
        let them = u(2);
        let page: Vec<GroupMessage> = [line(5, them, "a"), line(6, them, "b")].iter().map(line_to_message).collect();
        assert_eq!(page[0].sender, them);
        let mut chat = ChatState::default();
        chat.set_messages(7, page, None);
        assert_eq!(chat.oldest_message(7), Some(5));
        assert_eq!(chat.newest_message(7), Some(6));
    }

    #[test]
    fn pick_sent_finds_own_newest() {
        let (me, them) = (u(1), u(2));
        let h = History {
            channel: "party:1".into(),
            more: false,
            messages: vec![line(3, me, "hey"), line(4, them, "hey"), line(5, me, "hey"), line(6, them, "x")],
        };
        assert_eq!(pick_sent(&h, me).map(|l| l.id), Some(5));
        assert_eq!(pick_sent(&History { channel: "party:1".into(), more: false, messages: vec![line(4, them, "hey")] }, me), None);
    }

    #[test]
    fn pick_sent_accepts_text_the_server_cleaned() {
        // typed a colour code and a tab; the server stored "hey there"
        let (me, them) = (u(1), u(2));
        let h = History { channel: "party:1".into(), more: false, messages: vec![line(7, me, "hey there"), line(8, them, "yo")] };
        assert_eq!(pick_sent(&h, me).map(|l| l.id), Some(7));
    }

    #[test]
    fn local_dm_survives_resync() {
        let (me, friend) = (u(1), u(2));
        let client = SolarChatClient::new(me);
        let opened = client.open_dm_local(friend, "Pepa");
        assert_eq!(opened.kind, GroupKind::Dm);

        let party = Channel {
            channel: "party:1".into(),
            kind: "party".into(),
            title: "Party".into(),
            with: None,
            unread: 0,
            last: None,
        };
        let groups = client.page_from_channels(std::slice::from_ref(&party));
        assert!(groups.iter().any(|g| g.id == opened.id), "empty DM kept");

        let with_dm = [party, dm(me, friend, 0, Some(line(1, me, "hi")))];
        let groups = client.page_from_channels(&with_dm);
        assert_eq!(groups.iter().filter(|g| g.id == opened.id).count(), 1);
    }
}
