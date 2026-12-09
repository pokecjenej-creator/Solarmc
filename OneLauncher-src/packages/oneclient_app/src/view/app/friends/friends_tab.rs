//! Friends tab: add by name, requests, Solar party, party / club chats, friends online and offline.

use freya::prelude::*;
use oneclient_polyplus::GroupKind;
use uuid::Uuid;

use crate::chat::FriendRequestStatus;
use crate::components::{Avatar, Button, TextInput};
use crate::hooks::{
    Actions, JoinOutcome, use_active_cluster_id, use_chat_friend_request, use_chat_inbox, use_chat_roster,
    use_dispatch,
};
use crate::i18n::{t, tf};
use crate::solar_social::join::{self, JoinTarget, PartyFollow};
use crate::solar_social::{self as social, FriendEntry, FriendsState, parse_uuid};
use crate::theme::{colors, rounded, text_size};

use super::{bump, error_line, note, section};

/// "In menu", "Hypixel"… from the server's presence fields.
#[must_use]
pub fn where_text(f: &FriendEntry) -> String {
    match f.r#where.as_str() {
        "menu" => "In menu".into(),
        "singleplayer" => "Singleplayer".into(),
        "multiplayer" => f.server.clone().unwrap_or_else(|| "Multiplayer".into()),
        "realms" => "Realms".into(),
        "private" => "Private server".into(),
        "hidden" => "Playing".into(),
        _ => "Offline".into(),
    }
}

#[derive(PartialEq)]
pub(super) struct FriendsList {
    pub me: Uuid,
}

impl Component for FriendsList {
    fn render(&self) -> impl IntoElement {
        let dispatch = use_dispatch();
        let roster = use_chat_roster();
        let inbox = use_chat_inbox();
        let request = use_chat_friend_request();
        let name_input = use_state(String::new);
        let expanded = use_state(|| None::<String>);
        let confirm_remove = use_state(|| None::<String>);
        let action_error = use_state(|| None::<String>);
        let join_notice = use_state(|| None::<JoinNotice>);
        let joiner = Joiner { notice: join_notice, preferred: *use_active_cluster_id().read() };

        let Some(client) = social::client() else { return note("Signed out.") };
        let snapshot = client.friends_snapshot();

        let mut list = rect().vertical().width(Size::fill()).spacing(6.);

        // ---- add by name ----
        let add = dispatch.clone();
        let add_now = move |_| {
            let mut input = name_input;
            let name = input.peek().trim().to_string();
            if !name.is_empty() {
                add.add_friend(name);
                input.set(String::new());
            }
        };
        let submit = add_now.clone();
        list = list.child(
            rect()
                .horizontal()
                .width(Size::fill())
                .spacing(8.)
                .content(Content::Flex)
                .cross_align(Alignment::Center)
                .child(
                    rect().width(Size::flex(1.0)).child(
                        TextInput::new(name_input)
                            .placeholder("Add a friend by Minecraft name")
                            .on_submit(move |_| submit(())),
                    ),
                )
                .child(Button::new().primary().small().text("Add").on_press(move |_| add_now(()))),
        );
        list = list.maybe_child(match request {
            FriendRequestStatus::Sending(name) => Some(note(&format!("Sending a request to {name}..."))),
            FriendRequestStatus::Sent(name) => Some(note(&format!("Request sent to {name}."))),
            FriendRequestStatus::Failed(e) => Some(error_line(e)),
            FriendRequestStatus::Idle => None,
        });
        list = list.maybe_child(action_error.read().clone().map(error_line));
        list = list.maybe_child(join_notice.read().clone().map(|n| join_notice_row(n, &dispatch, joiner)));

        let Some(s) = snapshot else {
            return list.child(note("Loading your friends...")).into_element();
        };
        let name_of = |player: Uuid| {
            let key = social::undashed(player);
            s.incoming.iter().chain(&s.outgoing).find(|r| r.uuid == key).map(|r| r.name.clone()).unwrap_or(key)
        };

        // ---- requests ----
        let incoming = &roster.requests.incoming;
        let outgoing = &roster.requests.outgoing;
        if !incoming.is_empty() || !outgoing.is_empty() {
            list = list.child(section(&format!("REQUESTS ({})", incoming.len())));
        }
        for r in incoming {
            let (yes, no) = (dispatch.clone(), dispatch.clone());
            let id = r.id;
            list = list.child(
                row(r.player, name_of(r.player), "Wants to be friends".into(), false)
                    .child(Button::new().primary().small().text("Accept").on_press(move |_| yes.accept_friend_request(id)))
                    .child(Button::new().secondary().small().text("Decline").on_press(move |_| no.decline_friend_request(id))),
            );
        }
        for r in outgoing {
            let cancel = dispatch.clone();
            let id = r.id;
            list = list.child(
                row(r.player, name_of(r.player), "Request sent".into(), false)
                    .child(Button::new().ghost().small().text("Cancel").on_press(move |_| cancel.cancel_friend_request(id))),
            );
        }

        // ---- party ----
        list = party_block(list, &s, self.me, &dispatch, action_error, joiner);

        // ---- chats (party, club) ----
        let groups: Vec<_> = inbox.conversations.iter().filter(|c| c.kind != GroupKind::Dm).cloned().collect();
        if !groups.is_empty() {
            list = list.child(section("CHATS"));
        }
        for g in groups {
            let open = dispatch.clone();
            let unread = client.unread_count(g.id);
            let active = inbox.active == Some(g.id);
            let title = match g.kind {
                GroupKind::Party => "# Party".to_string(),
                _ => format!("# {}", g.name.clone().unwrap_or_else(|| "Club".into())),
            };
            list = list.child(
                chat_row(title, unread, active).on_press(move |_| open.open_conversation(g.id)),
            );
        }

        // ---- friends ----
        let my_club_role = social::CLUB
            .read()
            .ok()
            .and_then(|c| c.as_ref().and_then(|s| s.club.as_ref()).map(|club| club.role.clone()));
        let can_club_invite = matches!(my_club_role.as_deref(), Some("owner" | "officer"));
        let can_party_invite = s.party.as_ref().is_none_or(|p| p.leader == social::undashed(self.me));

        let (online, offline): (Vec<&FriendEntry>, Vec<&FriendEntry>) = s.friends.iter().partition(|f| f.online);
        for (title, group) in [("ONLINE", online), ("OFFLINE", offline)] {
            if group.is_empty() {
                continue;
            }
            list = list.child(section(&format!("{title} ({})", group.len())));
            for f in group {
                let Some(player) = parse_uuid(&f.uuid) else { continue };
                let unread = inbox
                    .conversations
                    .iter()
                    .find(|c| c.counterpart(self.me) == Some(player))
                    .map(|c| client.unread_count(c.id))
                    .unwrap_or(0);
                list = list.child(friend_row(
                    f,
                    player,
                    unread,
                    &dispatch,
                    expanded,
                    confirm_remove,
                    action_error,
                    can_party_invite,
                    can_club_invite,
                    joiner,
                ));
            }
        }
        if s.friends.is_empty() && incoming.is_empty() {
            list = list.child(note("No friends yet. Add one by their Minecraft name above."));
        }
        list.into_element()
    }
}

fn row(player: Uuid, name: String, sub: String, online: bool) -> Rect {
    rect()
        .horizontal()
        .width(Size::fill())
        .padding(Gaps::new_symmetric(6., 8.))
        .spacing(8.)
        .content(Content::Flex)
        .cross_align(Alignment::Center)
        .corner_radius(rounded(8.))
        .background(colors::component_bg())
        .child(
            rect()
                .child(Avatar::new(player.to_string()).size(28.).radius(6.))
                .maybe_child(online.then(|| {
                    rect()
                        .position(Position::new_absolute().bottom(-2.).right(-2.))
                        .width(Size::px(10.))
                        .height(Size::px(10.))
                        .corner_radius(rounded(5.))
                        .background(colors::success())
                        .into_element()
                })),
        )
        .child(
            rect()
                .vertical()
                .width(Size::flex(1.0))
                .child(
                    label()
                        .text(name)
                        .font_size(text_size(14.))
                        .font_weight(FontWeight::MEDIUM)
                        .color(colors::fg_primary())
                        .max_lines(1)
                        .text_overflow(TextOverflow::Ellipsis),
                )
                .child(
                    label()
                        .text(sub)
                        .font_size(text_size(11.))
                        .color(colors::fg_secondary())
                        .max_lines(1)
                        .text_overflow(TextOverflow::Ellipsis),
                ),
        )
}

fn badge(n: u32) -> Element {
    rect()
        .padding(Gaps::new_symmetric(1., 6.))
        .corner_radius(rounded(8.))
        .background(colors::brand())
        .child(
            label()
                .text(if n > 99 { "99+".into() } else { n.to_string() })
                .font_size(text_size(11.))
                .font_weight(FontWeight::SEMI_BOLD)
                .color(colors::on_brand()),
        )
        .into_element()
}

fn chat_row(title: String, unread: u32, active: bool) -> Rect {
    rect()
        .horizontal()
        .width(Size::fill())
        .padding(Gaps::new_symmetric(8., 10.))
        .content(Content::Flex)
        .cross_align(Alignment::Center)
        .corner_radius(rounded(8.))
        .background(if active { colors::with_alpha(colors::brand(), 50) } else { colors::component_bg() })
        .cursor(CursorIcon::Pointer)
        .child(
            label()
                .text(title)
                .width(Size::flex(1.0))
                .font_size(text_size(14.))
                .color(colors::fg_primary())
                .max_lines(1)
                .text_overflow(TextOverflow::Ellipsis),
        )
        .maybe_child((unread > 0).then(|| badge(unread)))
}

/// Runs a party action and keeps the state it returns (every friends action returns the full state).
fn party_action(
    dispatch: &Actions,
    mut error: State<Option<String>>,
    call: impl std::future::Future<Output = Result<FriendsState, String>> + 'static,
) {
    let dispatch = dispatch.clone();
    spawn(async move {
        match call.await {
            Ok(state) => {
                if let Some(client) = social::client() {
                    client.keep_state(state);
                }
                error.set(None);
            }
            Err(e) => error.set(Some(e)),
        }
        bump(&dispatch);
        dispatch.refresh_chat();
    });
}

/// Accepts a party invite, then starts the game on the leader's server when they are on one.
fn accept_party(dispatch: &Actions, mut error: State<Option<String>>, id: i64, joiner: Joiner) {
    let dispatch = dispatch.clone();
    spawn(async move {
        match social::party_accept(id).await {
            Ok(state) => {
                let follow = join::party_follow(&state);
                if let Some(client) = social::client() {
                    client.keep_state(state);
                }
                error.set(None);
                bump(&dispatch);
                dispatch.refresh_chat();
                match follow {
                    PartyFollow::Join(target) => joiner.run(&dispatch, target, false).await,
                    PartyFollow::NotOnServer(name) => joiner.show(JoinNotice::PartyIdle(name)),
                    PartyFollow::Nothing => {}
                }
            }
            Err(e) => {
                error.set(Some(e));
                bump(&dispatch);
            }
        }
    });
}

fn party_block(
    mut list: Rect,
    s: &FriendsState,
    me: Uuid,
    dispatch: &Actions,
    error: State<Option<String>>,
    joiner: Joiner,
) -> Rect {
    for inv in &s.invites {
        let (yes, no) = (dispatch.clone(), dispatch.clone());
        let id = inv.party;
        list = list.child(section("PARTY INVITE")).child(
            row(parse_uuid(&inv.from).unwrap_or_default(), inv.from_name.clone(), "Invited you to their party".into(), true)
                .child(
                    Button::new()
                        .primary()
                        .small()
                        .enabled(!joiner.busy())
                        .text("Join")
                        .on_press(move |_| accept_party(&yes, error, id, joiner)),
                )
                .child(Button::new().secondary().small().text("Decline").on_press(move |_| party_action(&no, error, social::party_decline(id)))),
        );
    }
    let Some(p) = &s.party else { return list };
    let mine = social::undashed(me);
    let leading = p.leader == mine;
    let leave = dispatch.clone();
    list = list.child(
        rect()
            .horizontal()
            .width(Size::fill())
            .content(Content::Flex)
            .cross_align(Alignment::Center)
            .child(rect().width(Size::flex(1.0)).child(section(&format!("PARTY ({})", p.members.len()))))
            .child(Button::new().ghost().small().text("Leave").on_press(move |_| party_action(&leave, error, social::party_leave()))),
    );
    for m in &p.members {
        let star = if m.uuid == p.leader { "Leader" } else { "Member" };
        let sub = if m.online { format!("{star} · online") } else { star.to_string() };
        let mut r = row(parse_uuid(&m.uuid).unwrap_or_default(), m.name.clone(), sub, m.online);
        if leading && m.uuid != mine {
            let kick = dispatch.clone();
            let who = m.uuid.clone();
            r = r.child(Button::new().ghost().small().text("Kick").on_press(move |_| party_action(&kick, error, social::party_kick(who.clone()))));
        }
        list = list.child(r);
    }
    for i in &p.invited {
        list = list.child(row(parse_uuid(&i.uuid).unwrap_or_default(), i.name.clone(), "Invited".into(), false));
    }
    list
}

#[allow(clippy::too_many_arguments)]
fn friend_row(
    f: &FriendEntry,
    player: Uuid,
    unread: u32,
    dispatch: &Actions,
    mut expanded: State<Option<String>>,
    mut confirm_remove: State<Option<String>>,
    error: State<Option<String>>,
    can_party_invite: bool,
    can_club_invite: bool,
    joiner: Joiner,
) -> Element {
    let is_open = expanded.read().as_deref() == Some(f.uuid.as_str());
    let message = dispatch.clone();
    let key = f.uuid.clone();
    let join_button = join::joinable(f).map(|target| {
        let dispatch = dispatch.clone();
        Button::new()
            .primary()
            .small()
            .enabled(!joiner.busy())
            .text(t("oneclient.solar.join.button"))
            .on_press(move |_| joiner.start(&dispatch, target.clone(), false))
            .into_element()
    });
    let mut top = row(player, f.name.clone(), where_text(f), f.online)
        .maybe_child((unread > 0).then(|| badge(unread)))
        .maybe_child(join_button)
        .child(Button::new().secondary().small().text("Message").on_press(move |_| message.start_direct_message(player)))
        .child(Button::new().ghost().small().text("...").on_press(move |_| {
            let next = if expanded.peek().as_deref() == Some(key.as_str()) { None } else { Some(key.clone()) };
            expanded.set(next);
            confirm_remove.set(None);
        }));
    if !is_open {
        return top.into_element();
    }
    top = top.corner_radius(rounded(8.));

    let mut menu = rect().horizontal().width(Size::fill()).spacing(6.).padding(Gaps::new(4., 8., 4., 44.));
    if can_party_invite {
        let invite = dispatch.clone();
        let uuid = f.uuid.clone();
        menu = menu.child(
            Button::new().secondary().small().text("Invite to party").on_press(move |_| party_action(&invite, error, social::party_invite(uuid.clone()))),
        );
    }
    {
        let (station, uuid, name) = (dispatch.station(), f.uuid.clone(), f.name.clone());
        let mut error = error;
        menu = menu.child(Button::new().secondary().small().text("Invite to my server").on_press(move |_| {
            let (uuid, name) = (uuid.clone(), name.clone());
            spawn(async move {
                match crate::solar_extras::invite_to_my_server(station, &uuid).await {
                    Ok(server) => error.set(Some(format!("Invited {name} to {server}."))),
                    Err(e) => error.set(Some(e)),
                }
            });
        }));
    }
    if can_club_invite {
        let invite = dispatch.clone();
        let name = f.name.clone();
        menu = menu.child(Button::new().secondary().small().text("Invite to club").on_press(move |_| {
            let (dispatch, name) = (invite.clone(), name.clone());
            let mut error = error;
            spawn(async move {
                match social::club_invite(name).await {
                    Ok(state) => {
                        crate::solar_social::poll::store_club(dispatch.station(), state);
                        error.set(None);
                    }
                    Err(e) => error.set(Some(e)),
                }
            });
        }));
    }
    let confirming = confirm_remove.read().as_deref() == Some(f.uuid.as_str());
    let remove = dispatch.clone();
    let uuid = f.uuid.clone();
    menu = menu.child(
        Button::new()
            .danger()
            .small()
            .text(if confirming { "Really remove?" } else { "Remove friend" })
            .on_press(move |_| {
                if confirm_remove.peek().as_deref() == Some(uuid.as_str()) {
                    remove.remove_friend(player);
                    confirm_remove.set(None);
                    expanded.set(None);
                } else {
                    confirm_remove.set(Some(uuid.clone()));
                }
            }),
    );
    rect().vertical().width(Size::fill()).spacing(4.).child(top).child(menu).into_element()
}

// ---- Join friend ----

/// The Join status line on the Friends page.
#[derive(Clone, Debug, PartialEq)]
enum JoinNotice {
    Starting(String),
    Installing(String),
    Outcome(JoinOutcome),
    /// Installing ran, and there is still no instance for the version.
    InstallFailed(String),
    /// Joined a party whose leader isn't on a server.
    PartyIdle(String),
}

/// Starts joins and keeps their status for the page; `preferred` is the instance picked on Home.
#[derive(Clone, Copy, PartialEq)]
struct Joiner {
    notice: State<Option<JoinNotice>>,
    preferred: Option<i64>,
}

impl Joiner {
    fn busy(self) -> bool {
        matches!(*self.notice.read(), Some(JoinNotice::Starting(_) | JoinNotice::Installing(_)))
    }

    fn show(self, notice: JoinNotice) {
        let mut state = self.notice;
        state.set(Some(notice));
    }

    fn dismiss(self) {
        let mut state = self.notice;
        state.set(None);
    }

    fn start(self, dispatch: &Actions, target: JoinTarget, install: bool) {
        let dispatch = dispatch.clone();
        spawn(async move { self.run(&dispatch, target, install).await });
    }

    async fn run(self, dispatch: &Actions, target: JoinTarget, install: bool) {
        if self.busy() {
            return;
        }
        let wanted = target.version.clone().unwrap_or_default();
        self.show(if install { JoinNotice::Installing(wanted.clone()) } else { JoinNotice::Starting(target.name.clone()) });
        let outcome = dispatch.join_friend(target, self.preferred, install).await;
        self.show(match outcome {
            JoinOutcome::Missing { .. } if install => JoinNotice::InstallFailed(wanted),
            outcome => JoinNotice::Outcome(outcome),
        });
    }
}

/// The text of a Join status (shared with the tests).
fn join_notice_text(notice: &JoinNotice) -> String {
    match notice {
        JoinNotice::Starting(name) => tf("oneclient.solar.join.starting", &[name]),
        JoinNotice::Installing(version) => tf("oneclient.solar.join.installing", &[version]),
        JoinNotice::InstallFailed(version) => tf("oneclient.solar.join.install_failed", &[version]),
        JoinNotice::PartyIdle(name) => tf("oneclient.solar.join.party_idle", &[name]),
        JoinNotice::Outcome(outcome) => match outcome {
            JoinOutcome::Launched(t) => tf("oneclient.solar.join.launched", &[&t.name, &t.server]),
            JoinOutcome::Running(t) => tf("oneclient.solar.join.running", &[&t.server]),
            JoinOutcome::Missing { target, version, installable: true } => {
                tf("oneclient.solar.join.missing", &[&target.name, version])
            }
            JoinOutcome::Missing { target, version, installable: false } => {
                tf("oneclient.solar.join.unsupported", &[&target.name, version])
            }
            JoinOutcome::NoInstance => t("oneclient.solar.join.no_instance").to_string(),
            JoinOutcome::Failed(e) => tf("oneclient.solar.join.failed", &[e]),
        },
    }
}

fn join_notice_row(notice: JoinNotice, dispatch: &Actions, joiner: Joiner) -> Element {
    let error = matches!(
        notice,
        JoinNotice::InstallFailed(_)
            | JoinNotice::Outcome(JoinOutcome::Failed(_) | JoinOutcome::NoInstance | JoinOutcome::Missing { installable: false, .. })
    );
    let busy = matches!(notice, JoinNotice::Starting(_) | JoinNotice::Installing(_));
    let install = match &notice {
        JoinNotice::Outcome(JoinOutcome::Missing { target, installable: true, .. }) => {
            let (dispatch, target) = (dispatch.clone(), target.clone());
            Some(
                Button::new()
                    .primary()
                    .small()
                    .text(t("oneclient.solar.join.install"))
                    .on_press(move |_| joiner.start(&dispatch, target.clone(), true))
                    .into_element(),
            )
        }
        _ => None,
    };
    rect()
        .vertical()
        .width(Size::fill())
        .padding(Gaps::new_symmetric(8., 10.))
        .spacing(6.)
        .corner_radius(rounded(8.))
        .background(colors::component_bg())
        .child(
            label()
                .text(join_notice_text(&notice))
                .width(Size::fill())
                .font_size(text_size(12.))
                .color(if error { colors::danger() } else { colors::fg_primary() })
                .max_lines(4),
        )
        .maybe_child((!busy).then(|| {
            rect()
                .horizontal()
                .spacing(6.)
                .maybe_child(install)
                .child(
                    Button::new()
                        .ghost()
                        .small()
                        .text(t("oneclient.common.dismiss"))
                        .on_press(move |_| joiner.dismiss()),
                )
                .into_element()
        }))
        .into_element()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn target() -> JoinTarget {
        JoinTarget { name: "Pepa".into(), server: "mc.hypixel.net".into(), version: Some("1.8.9".into()) }
    }

    #[test]
    fn join_notices_name_the_friend_server_and_version() {
        let launched = join_notice_text(&JoinNotice::Outcome(JoinOutcome::Launched(target())));
        assert!(launched.contains("Pepa") && launched.contains("mc.hypixel.net"), "{launched}");
        let running = join_notice_text(&JoinNotice::Outcome(JoinOutcome::Running(target())));
        assert!(running.contains("mc.hypixel.net"), "{running}");
        let missing = join_notice_text(&JoinNotice::Outcome(JoinOutcome::Missing {
            target: target(),
            version: "1.8.9".into(),
            installable: true,
        }));
        assert!(missing.contains("Pepa") && missing.contains("1.8.9"), "{missing}");
        assert!(join_notice_text(&JoinNotice::PartyIdle("Boss".into())).contains("Boss"));
        for n in [
            JoinNotice::Starting("Pepa".into()),
            JoinNotice::Installing("1.8.9".into()),
            JoinNotice::InstallFailed("1.8.9".into()),
            JoinNotice::Outcome(JoinOutcome::NoInstance),
            JoinNotice::Outcome(JoinOutcome::Failed("boom".into())),
            JoinNotice::Outcome(JoinOutcome::Missing { target: target(), version: "1.19.4".into(), installable: false }),
        ] {
            let text = join_notice_text(&n);
            assert!(!text.is_empty() && !text.contains("%s"), "{n:?}: {text}");
        }
    }
}
