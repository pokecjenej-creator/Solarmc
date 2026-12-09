//! Polling for Solar Social (replaces Poly+'s websocket).
//!
//! Every second the event pump asks [`tick`] what is due (see [`poll_plan`] for the intervals). Only one call of each
//! kind is in flight at a time. Nothing is sent without a signed-in Microsoft account, and the "in menu" presence is
//! only sent while no Minecraft is running, so the mod's own presence and party prompts stay untouched.

use std::collections::{HashMap, HashSet};
use std::sync::Mutex;
use std::time::{Duration, Instant};

use freya::prelude::spawn_in_window;
use freya::radio::RadioStation;

use super::{Channel, ChatLine, RequestEntry, Uuid, client, parse_uuid, undashed};
use crate::chat::ChatToast;
use crate::hooks::Actions;
use crate::state::{AppChannel, AppState};

#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash, PartialOrd, Ord)]
pub enum PollKind {
    History,
    Lists,
    Unread,
    Club,
    Presence,
}

impl PollKind {
    const ALL: [Self; 5] = [Self::History, Self::Lists, Self::Unread, Self::Club, Self::Presence];

    fn every(self) -> Duration {
        Duration::from_secs(match self {
            Self::History => 4,
            Self::Lists => 15,
            Self::Unread => 120,
            Self::Club => 30,
            Self::Presence => 60,
        })
    }
}

#[derive(Clone, Debug, Default)]
pub struct PollClock {
    last: HashMap<PollKind, Instant>,
}

impl PollClock {
    pub fn mark(&mut self, kind: PollKind, at: Instant) {
        self.last.insert(kind, at);
    }

    /// Makes `kind` due on the next tick (the page opened, a tab switched…).
    pub fn reset(&mut self, kind: PollKind) {
        self.last.remove(&kind);
    }

    fn due(&self, kind: PollKind, now: Instant) -> bool {
        self.last.get(&kind).is_none_or(|at| now.saturating_duration_since(*at) >= kind.every())
    }
}

/// What to call now: History every 4 s (page open with a conversation), Lists every 15 s and Club every 30 s
/// (page open), Unread every 60 s (page closed), Presence every 20 s (no game running); nothing when signed out.
#[must_use]
pub fn poll_plan(
    now: Instant,
    clock: &PollClock,
    page_open: bool,
    conversation_open: bool,
    signed_in: bool,
    game_running: bool,
) -> Vec<PollKind> {
    if !signed_in {
        return Vec::new();
    }
    PollKind::ALL
        .into_iter()
        .filter(|k| match k {
            PollKind::History => page_open && conversation_open,
            PollKind::Lists | PollKind::Club => page_open,
            PollKind::Unread => !page_open,
            PollKind::Presence => !game_running,
        })
        .filter(|k| clock.due(*k, now))
        .collect()
}

/// A Java command line that is a Minecraft client (vanilla, Fabric, Forge) or carries a game access token.
#[must_use]
pub fn looks_like_minecraft(cmdline: &[String]) -> bool {
    // Prism/MultiMC pass the real main class and token over stdin, so their entry points are markers too
    const MARKS: [&str; 9] = [
        "net.minecraft.client.main.Main",
        "net.minecraft.launchwrapper",
        "net.fabricmc.loader",
        "org.quiltmc.loader",
        "cpw.mods",
        "org.prismlauncher.EntryPoint",
        "org.multimc.EntryPoint",
        "--accessToken",
        ".minecraft",
    ];
    cmdline.iter().any(|arg| MARKS.iter().any(|m| arg.contains(m)))
}

/// How long page polling continues after the launcher loses focus (chat on a second monitor).
const UNFOCUSED_GRACE: Duration = Duration::from_secs(120);

/// The Friends page is being looked at: mounted, and the launcher focused now or within the grace period. A hidden,
/// minimised or tray launcher isn't focused, so it falls back to the background plan.
#[must_use]
pub fn watching(page_mounted: bool, focused: bool, last_focus: Option<Instant>, now: Instant) -> bool {
    page_mounted
        && (focused || last_focus.is_some_and(|at| now.saturating_duration_since(at) <= UNFOCUSED_GRACE))
}

/// A game the launcher started, or any Java process that looks like Minecraft (started some other way).
#[must_use]
pub fn game_running(launcher_games: bool) -> bool {
    if launcher_games {
        return true;
    }
    use sysinfo::{ProcessRefreshKind, ProcessesToUpdate, System, UpdateKind};
    let mut sys = System::new();
    sys.refresh_processes_specifics(
        ProcessesToUpdate::All,
        true,
        ProcessRefreshKind::nothing().with_cmd(UpdateKind::Always),
    );
    sys.processes().values().any(|p| {
        let name = p.name().to_string_lossy().to_lowercase();
        name.starts_with("java")
            && looks_like_minecraft(&p.cmd().iter().map(|a| a.to_string_lossy().into_owned()).collect::<Vec<_>>())
    })
}

/// Channels whose newest message is new since `before` and from someone else, except the one on screen. A channel
/// missing from `before` isn't toasted (its last message may be old).
#[must_use]
pub fn new_messages(before: &HashMap<String, i64>, now: &[Channel], on_screen: Option<&str>, me: Uuid) -> Vec<Channel> {
    let me = undashed(me);
    now.iter()
        .filter(|c| Some(c.channel.as_str()) != on_screen)
        .filter(|c| {
            c.last.as_ref().is_some_and(|l| {
                l.sender != me && before.get(&c.channel).is_some_and(|seen| l.id > *seen)
            })
        })
        .cloned()
        .collect()
}

#[must_use]
pub fn new_requests(before: &[RequestEntry], now: &[RequestEntry]) -> Vec<RequestEntry> {
    now.iter().filter(|r| !before.iter().any(|b| b.uuid == r.uuid)).cloned().collect()
}

// ---- runtime ----

type Station = RadioStation<AppState, AppChannel>;

#[derive(Default)]
struct Runtime {
    clock: PollClock,
    owner: Option<Uuid>,
    page_was_open: bool,
    last_focus: Option<Instant>,
    seeded: bool,
    seen: HashMap<String, i64>,
    incoming: Vec<RequestEntry>,
    unread_total: Option<u32>,
    in_flight: HashSet<PollKind>,
    /// Solar: each friend's last "where" ("offline" when not online), to notice who starts playing
    presence: Option<HashMap<String, String>>,
}

static RUNTIME: Mutex<Option<Runtime>> = Mutex::new(None);

fn with_runtime<R>(f: impl FnOnce(&mut Runtime) -> R) -> R {
    let mut guard = RUNTIME.lock().unwrap_or_else(std::sync::PoisonError::into_inner);
    f(guard.get_or_insert_with(Runtime::default))
}

/// Makes the club state refresh on the next tick (Club tab opened, a club action ran).
pub fn refresh_club_soon() {
    with_runtime(|rt| rt.clock.reset(PollKind::Club));
}

struct Flight(PollKind);

impl Drop for Flight {
    fn drop(&mut self) {
        with_runtime(|rt| rt.in_flight.remove(&self.0));
    }
}

/// Called by the event pump once a second.
pub fn tick(station: Station, actions: &Actions) {
    let client = client();
    let (page_mounted, active, launcher_games) = {
        let state = station.peek();
        (state.friends_page_open, state.chat.active, state.game.running_clusters().next().is_some())
    };
    let focused = crate::view::chat::main_window_focused();
    let now = Instant::now();

    let plan = with_runtime(|rt| {
        let owner = client.as_ref().map(|c| c.me());
        if rt.owner != owner {
            *rt = Runtime { owner, ..Runtime::default() };
        }
        if focused {
            rt.last_focus = Some(now);
        }
        let page_open = watching(page_mounted, focused, rt.last_focus, now);
        if page_open && !rt.page_was_open {
            rt.clock.reset(PollKind::Lists);
            rt.clock.reset(PollKind::Club);
        }
        rt.page_was_open = page_open;
        // the sysinfo scan only runs when presence is due
        let mut plan = poll_plan(now, &rt.clock, page_open, active.is_some(), owner.is_some(), false);
        plan.retain(|k| !rt.in_flight.contains(k));
        for k in &plan {
            rt.clock.mark(*k, now);
        }
        plan
    });
    let Some(client) = client else { return };
    watch_presence(actions);

    for kind in plan {
        with_runtime(|rt| rt.in_flight.insert(kind));
        let flight = Flight(kind);
        let actions = actions.clone();
        let client = client.clone();
        match kind {
            PollKind::History => {
                if let Some(group) = active {
                    spawn_in_window(async move {
                        let _flight = flight;
                        crate::hooks::refresh_conversation(station, group).await;
                    });
                }
            }
            PollKind::Lists => {
                spawn_in_window(async move {
                    let _flight = flight;
                    refresh_lists(station, actions).await;
                });
            }
            PollKind::Unread => {
                spawn_in_window(async move {
                    let _flight = flight;
                    check_unread(station, actions).await;
                });
            }
            PollKind::Club => {
                spawn_in_window(async move {
                    let _flight = flight;
                    match super::club_state().await {
                        Ok(state) => store_club(station, state),
                        Err(err) => tracing::warn!("club state: {err}"),
                    }
                });
            }
            PollKind::Presence => {
                tokio::spawn(async move {
                    let _flight = flight;
                    if crate::launcher::off_ui_blocking(move || game_running(launcher_games)).await {
                        return;
                    }
                    match super::friends_sync_menu().await {
                        Ok(state) => client.keep_state(state),
                        Err(err) => tracing::debug!("menu presence: {err}"),
                    }
                });
            }
        }
    }
}

/// Playing somewhere (a server, singleplayer, Realms…), not just in the menu.
fn is_playing(online: bool, r#where: &str) -> bool {
    online && matches!(r#where, "multiplayer" | "singleplayer" | "realms" | "private" | "hidden")
}

/// Each friend's "where" now ("offline" when not online).
#[must_use]
pub fn presence_map(friends: &[super::FriendEntry]) -> HashMap<String, String> {
    friends
        .iter()
        .map(|f| (f.uuid.clone(), if f.online { f.r#where.clone() } else { "offline".into() }))
        .collect()
}

/// Friends who were offline or in the menu before and are playing now.
#[must_use]
pub fn started_playing(before: &HashMap<String, String>, now: &[super::FriendEntry]) -> Vec<super::FriendEntry> {
    now.iter()
        .filter(|f| is_playing(f.online, &f.r#where))
        .filter(|f| before.get(&f.uuid).is_some_and(|w| !is_playing(w != "offline", w)))
        .cloned()
        .collect()
}

/// "Steve is playing on mc.hypixel.net" with Join when the server is public.
fn notify_started(actions: &Actions, f: &super::FriendEntry) {
    let place = crate::view::app::friends::friends_tab::where_text(f);
    let title = match f.r#where.as_str() {
        "multiplayer" => format!("{} is playing on {place}", f.name),
        _ => format!("{} started playing ({place})", f.name),
    };
    let mut notice = actions.notify(title).body("Your friend just started a game.").icon(crate::components::IconType::Users01);
    if let Some(target) = super::join::joinable(f) {
        notice = notice.action(crate::notifications::NotificationAction {
            label: "Join".into(),
            kind: crate::notifications::NotificationActionKind::JoinFriend(target),
        });
    }
    notice.toast_only().send();
    // the taskbar button flashes when the launcher isn't in front
    if !crate::view::chat::main_window_focused() {
        use freya::prelude::WinitPlatformExt;
        freya::prelude::Platform::get().with_window(freya::prelude::Platform::window_id(), |win| {
            win.request_user_attention(Some(freya::winit::window::UserAttentionType::Informational));
        });
    }
}

/// Notices friends who start playing in the friends state the polls brought back.
fn watch_presence(actions: &Actions) {
    let Some(snapshot) = client().and_then(|c| c.friends_snapshot()) else { return };
    let now = presence_map(&snapshot.friends);
    let fresh = with_runtime(|rt| {
        let fresh = rt.presence.as_ref().map(|before| started_playing(before, &snapshot.friends)).unwrap_or_default();
        rt.presence = Some(now);
        fresh
    });
    for f in fresh.iter().take(3) {
        notify_started(actions, f);
    }
}

/// Keeps a club state and re-renders the page.
pub fn store_club(station: Station, state: super::ClubState) {
    if let Some(client) = client() {
        client.keep_club(&state);
    }
    if let Ok(mut club) = super::CLUB.write() {
        *club = Some(state);
    }
    station.clone().write_channel(AppChannel::Chat);
}

fn on_screen_channel(station: Station) -> Option<String> {
    let state = station.peek();
    let visible = crate::view::chat::chat_on_screen(state.social_open) && state.friends_page_open;
    let active = state.chat.active.filter(|_| visible)?;
    client()?.channel_for_group(active)
}

/// Conversations and roster (page open): the same refresh the chat logic does, then toasts for what is new.
async fn refresh_lists(station: Station, actions: Actions) {
    crate::hooks::resync_chat(station).await;
    crate::hooks::load_roster(station).await;
    raise_toasts(station, &actions);
}

/// Page closed: one cheap chat_unread; the conversation list is only reloaded when the count moved.
async fn check_unread(station: Station, actions: Actions) {
    let Some(client) = client() else { return };
    let summary = match super::chat_unread().await {
        Ok(s) => s,
        Err(err) => {
            tracing::debug!("chat unread: {err}");
            return;
        }
    };
    let (seeded, moved) = with_runtime(|rt| {
        let moved = rt.unread_total != Some(summary.unread);
        rt.unread_total = Some(summary.unread);
        // DMs that were empty when seeded count from zero
        if rt.seeded {
            for line in &summary.recent {
                rt.seen.entry(line.channel.clone()).or_insert(0);
            }
        }
        (rt.seeded, moved)
    });
    if !seeded || moved {
        crate::hooks::resync_chat(station).await;
        crate::hooks::load_roster(station).await;
    }
    // recent unread DMs as channels, so the same rule decides what toasts
    let recent: Vec<Channel> = summary
        .recent
        .iter()
        .map(|l| Channel {
            channel: l.channel.clone(),
            kind: "dm".into(),
            title: l.name.clone(),
            with: Some(l.sender.clone()),
            unread: 1,
            last: Some(ChatLine { id: l.id, sender: l.sender.clone(), name: l.name.clone(), body: l.body.clone(), at: l.at.clone() }),
        })
        .collect();
    let _ = client;
    raise_toasts_from(station, &actions, &recent);
    raise_toasts(station, &actions);
}

fn raise_toasts(station: Station, actions: &Actions) {
    let Some(client) = client() else { return };
    let channels = client.last_channels();
    raise_toasts_from(station, actions, &channels);
    let incoming = client.friends_snapshot().map(|s| s.incoming).unwrap_or_default();
    let fresh = with_runtime(|rt| {
        let fresh = if rt.seeded { new_requests(&rt.incoming, &incoming) } else { Vec::new() };
        rt.incoming = incoming;
        rt.seeded = true;
        fresh
    });
    for r in fresh {
        if let Some(sender) = parse_uuid(&r.uuid) {
            let actions = actions.clone();
            spawn_in_window(async move {
                crate::hooks::notify_chat(actions, ChatToast::FriendRequest { sender }).await;
            });
        }
    }
}

fn raise_toasts_from(station: Station, actions: &Actions, channels: &[Channel]) {
    let Some(client) = client() else { return };
    let on_screen = on_screen_channel(station);
    let fresh = with_runtime(|rt| {
        let fresh = if rt.seeded { new_messages(&rt.seen, channels, on_screen.as_deref(), client.me()) } else { Vec::new() };
        for c in channels {
            if let Some(l) = &c.last {
                let seen = rt.seen.entry(c.channel.clone()).or_insert(0);
                *seen = (*seen).max(l.id);
            }
        }
        fresh
    });
    for c in fresh {
        let Some(line) = c.last else { continue };
        let Some(sender) = parse_uuid(&line.sender) else { continue };
        let toast = ChatToast::Message {
            group_id: client.group_for_channel(&c.channel),
            sender,
            group_name: (c.kind != "dm").then(|| c.title.clone()),
            content: line.body,
        };
        let actions = actions.clone();
        spawn_in_window(async move { crate::hooks::notify_chat(actions, toast).await });
    }
}


#[cfg(test)]
mod tests {
    use super::*;
    use crate::solar_social::{Channel, ChatLine, RequestEntry, undashed};
    use std::collections::HashMap;
    use std::time::{Duration, Instant};

    fn u(n: u8) -> Uuid {
        Uuid::from_bytes([n; 16])
    }

    fn ran(clock: &mut PollClock, plan: &[PollKind], at: Instant) {
        for k in plan {
            clock.mark(*k, at);
        }
    }

    fn fe(uuid: &str, online: bool, r#where: &str) -> crate::solar_social::FriendEntry {
        crate::solar_social::FriendEntry {
            uuid: uuid.into(),
            name: uuid.into(),
            online,
            r#where: r#where.into(),
            server: Some("mc.hypixel.net".into()),
            version: None,
            last_seen: None,
        }
    }

    #[test]
    fn only_friends_who_start_a_game_are_noticed() {
        let before = presence_map(&[fe("a", false, ""), fe("b", true, "menu"), fe("c", true, "multiplayer")]);
        let now = [fe("a", true, "multiplayer"), fe("b", true, "singleplayer"), fe("c", true, "multiplayer"), fe("new", true, "multiplayer")];
        let names: Vec<_> = started_playing(&before, &now).into_iter().map(|f| f.uuid).collect();
        assert_eq!(names, ["a", "b"]);
        let after_menu = [fe("a", true, "menu")];
        assert!(started_playing(&before, &after_menu).is_empty());
    }

    #[test]
    fn no_calls_when_signed_out() {
        let clock = PollClock::default();
        assert!(poll_plan(Instant::now(), &clock, true, true, false, false).is_empty());
    }

    #[test]
    fn page_closed_only_unread_and_presence() {
        let clock = PollClock::default();
        let mut plan = poll_plan(Instant::now(), &clock, false, false, true, false);
        plan.sort();
        assert_eq!(plan, vec![PollKind::Unread, PollKind::Presence]);
    }

    #[test]
    fn page_open_with_conversation_polls_history_every_4s() {
        let t0 = Instant::now();
        let mut clock = PollClock::default();
        let plan = poll_plan(t0, &clock, true, true, true, false);
        assert!(plan.contains(&PollKind::History));
        assert!(plan.contains(&PollKind::Lists));
        assert!(plan.contains(&PollKind::Club));
        assert!(!plan.contains(&PollKind::Unread));
        ran(&mut clock, &plan, t0);
        assert!(!poll_plan(t0 + Duration::from_secs(2), &clock, true, true, true, false).contains(&PollKind::History));
        let at4 = poll_plan(t0 + Duration::from_secs(4), &clock, true, true, true, false);
        assert!(at4.contains(&PollKind::History));
        assert!(!at4.contains(&PollKind::Lists));
        assert!(poll_plan(t0 + Duration::from_secs(15), &clock, true, true, true, false).contains(&PollKind::Lists));
    }

    #[test]
    fn presence_paused_while_game_runs() {
        let clock = PollClock::default();
        assert!(!poll_plan(Instant::now(), &clock, false, false, true, true).contains(&PollKind::Presence));
        let t0 = Instant::now();
        let mut clock = PollClock::default();
        ran(&mut clock, &[PollKind::Presence], t0);
        assert!(!poll_plan(t0 + Duration::from_secs(59), &clock, false, false, true, false).contains(&PollKind::Presence));
        assert!(poll_plan(t0 + Duration::from_secs(60), &clock, false, false, true, false).contains(&PollKind::Presence));
    }

    #[test]
    fn detects_minecraft_started_elsewhere() {
        let args = |a: &[&str]| a.iter().map(|s| (*s).to_string()).collect::<Vec<_>>();
        assert!(looks_like_minecraft(&args(&["javaw", "-cp", "x", "net.minecraft.client.main.Main"])));
        assert!(looks_like_minecraft(&args(&["java", "net.fabricmc.loader.impl.launch.knot.KnotClient"])));
        assert!(!looks_like_minecraft(&args(&["javaw", "-jar", "idea.jar"])));
    }

    #[test]
    fn detects_prism_and_multimc_games() {
        let args = |a: &[&str]| a.iter().map(|s| (*s).to_string()).collect::<Vec<_>>();
        assert!(looks_like_minecraft(&args(&["javaw", "-cp", "NewLaunch.jar", "org.prismlauncher.EntryPoint"])));
        assert!(looks_like_minecraft(&args(&["javaw", "-cp", "NewLaunch.jar", "org.multimc.EntryPoint"])));
        assert!(looks_like_minecraft(&args(&["java", "org.quiltmc.loader.impl.launch.knot.KnotClient"])));
        assert!(looks_like_minecraft(&args(&["java", "net.minecraft.launchwrapper.Launch"])));
        assert!(looks_like_minecraft(&args(&["javaw", "-Djava.library.path=C:/Games/.minecraft/natives", "x.Main"])));
        assert!(!looks_like_minecraft(&args(&["javaw", "-jar", "gradle-wrapper.jar"])));
    }

    #[test]
    fn page_polls_only_while_watched() {
        let t0 = Instant::now();
        assert!(watching(true, true, None, t0));
        assert!(!watching(false, true, Some(t0), t0));
        // hidden, minimised, tray or another app in front: a short grace (second monitor), then background polling
        assert!(watching(true, false, Some(t0), t0 + Duration::from_secs(119)));
        assert!(!watching(true, false, Some(t0), t0 + Duration::from_secs(121)));
        assert!(!watching(true, false, None, t0));
    }

    #[test]
    fn toast_only_for_new_foreign_messages() {
        let (me, friend) = (u(1), u(2));
        let ch = |name: &str, id: i64, sender: Uuid| Channel {
            channel: name.into(),
            kind: "dm".into(),
            title: "Pepa".into(),
            with: Some(undashed(friend)),
            unread: 1,
            last: Some(ChatLine { id, sender: undashed(sender), name: "Pepa".into(), body: "hi".into(), at: None }),
        };
        let before: HashMap<String, i64> = [("a".to_string(), 5), ("b".to_string(), 5), ("c".to_string(), 5)].into();
        let now = vec![ch("a", 5, friend), ch("b", 6, me), ch("c", 7, friend)];
        let out = new_messages(&before, &now, None, me);
        assert_eq!(out.iter().map(|c| c.channel.as_str()).collect::<Vec<_>>(), vec!["c"]);
        assert!(new_messages(&before, &now, Some("c"), me).is_empty());
        // a channel seen for the first time doesn't toast its old last message
        let fresh = vec![ch("d", 9, friend)];
        assert!(new_messages(&before, &fresh, None, me).is_empty());

        let r = |n: u8| RequestEntry { uuid: undashed(u(n)), name: format!("p{n}"), at: None };
        let added = new_requests(&[r(3)], &[r(3), r(4)]);
        assert_eq!(added, vec![r(4)]);
    }
}
