//! Friends tab: add by name, requests, Solar party, party / club chats, friends online and offline.

use freya::prelude::*;
use oneclient_polyplus::GroupKind;
use uuid::Uuid;

use crate::chat::FriendRequestStatus;
use crate::components::{Avatar, Button, TextInput};
use crate::hooks::{Actions, use_chat_friend_request, use_chat_inbox, use_chat_roster, use_dispatch};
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
        list = party_block(list, &s, self.me, &dispatch, action_error);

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

fn party_block(mut list: Rect, s: &FriendsState, me: Uuid, dispatch: &Actions, error: State<Option<String>>) -> Rect {
    for inv in &s.invites {
        let (yes, no) = (dispatch.clone(), dispatch.clone());
        let id = inv.party;
        list = list.child(section("PARTY INVITE")).child(
            row(parse_uuid(&inv.from).unwrap_or_default(), inv.from_name.clone(), "Invited you to their party".into(), true)
                .child(Button::new().primary().small().text("Join").on_press(move |_| party_action(&yes, error, social::party_accept(id))))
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
) -> Element {
    let is_open = expanded.read().as_deref() == Some(f.uuid.as_str());
    let message = dispatch.clone();
    let key = f.uuid.clone();
    let mut top = row(player, f.name.clone(), where_text(f), f.online)
        .maybe_child((unread > 0).then(|| badge(unread)))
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
