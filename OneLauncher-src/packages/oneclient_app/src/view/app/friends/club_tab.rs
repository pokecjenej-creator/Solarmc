//! Club tab: my club (members, roles, settings) or pending invites, create club and open clubs to join.

use freya::prelude::*;
use uuid::Uuid;

use crate::components::{Avatar, Button, TextInput};
use crate::hooks::{Actions, use_chat_inbox, use_dispatch};
use crate::solar_social::{self as social, Club, ClubState, ClubTop, parse_uuid};
use crate::theme::{colors, rounded, text_size};

use super::{error_line, note, section};

const RESERVED: [&str; 10] = ["SOLAR", "ADMIN", "STAFF", "MOD", "MODS", "OWNER", "DEV", "HELP", "MOJANG", "RCL"];
const MAX_DESCRIPTION: usize = 120;

fn rank(role: &str) -> i32 {
    match role {
        "member" => 0,
        "officer" => 1,
        "owner" => 2,
        _ => -1,
    }
}

/// clubs.ts `canKick`: owners kick anyone else, officers kick members.
#[must_use]
pub fn can_kick(actor: &str, target: &str) -> bool {
    let target = if rank(target) < 0 { 9 } else { rank(target) };
    rank(actor) >= 1 && rank(actor) > target
}

/// Roles and settings are owner-only on the server.
#[must_use]
pub fn can_manage(role: &str) -> bool {
    role == "owner"
}

/// clubs.ts `cleanName`, so the form says what's wrong before sending.
pub fn check_name(raw: &str) -> Result<String, String> {
    let name = raw.split_whitespace().collect::<Vec<_>>().join(" ");
    let n = name.chars().count();
    if !(3..=24).contains(&n) {
        return Err("Club names are 3 to 24 characters.".into());
    }
    if !name.chars().all(|c| c.is_ascii_alphanumeric() || " _'-".contains(c)) {
        return Err("Club names can use letters, numbers, spaces, _ - and '.".into());
    }
    let squashed: String = name.to_uppercase().chars().filter(char::is_ascii_alphanumeric).collect();
    if RESERVED.contains(&squashed.as_str()) {
        return Err("That name is reserved.".into());
    }
    Ok(name)
}

/// clubs.ts `cleanTag`.
pub fn check_tag(raw: &str) -> Result<String, String> {
    let tag = raw.trim().to_uppercase();
    let n = tag.chars().count();
    if !(2..=5).contains(&n) || !tag.chars().all(|c| c.is_ascii_alphanumeric()) {
        return Err("Tags are 2 to 5 letters or numbers.".into());
    }
    if RESERVED.contains(&tag.as_str()) {
        return Err("That tag is reserved.".into());
    }
    Ok(tag)
}

fn hex_color(hex: &str) -> Color {
    let h = hex.trim_start_matches('#');
    let byte = |i: usize| h.get(i..i + 2).and_then(|b| u8::from_str_radix(b, 16).ok()).unwrap_or(0xC4);
    if h.len() == 6 { Color::from_rgb(byte(0), byte(2), byte(4)) } else { Color::from_rgb(0xFF, 0xC4, 0x00) }
}

/// Runs a club action; the state it returns is kept for the page and the poll.
fn club_action(
    dispatch: &Actions,
    mut error: State<Option<String>>,
    call: impl std::future::Future<Output = Result<ClubState, String>> + 'static,
) {
    let dispatch = dispatch.clone();
    spawn(async move {
        match call.await {
            Ok(state) => {
                social::poll::store_club(dispatch.station(), state);
                error.set(None);
            }
            Err(e) => error.set(Some(e)),
        }
        // the club chat appears / disappears in the conversation list
        dispatch.refresh_chat();
    });
}

#[derive(PartialEq)]
pub(super) struct ClubTab;

impl Component for ClubTab {
    fn render(&self) -> impl IntoElement {
        let dispatch = use_dispatch();
        let _inbox = use_chat_inbox(); // re-render when the club store is written
        let mut top = use_state(|| None::<Result<ClubTop, String>>);
        let error = use_state(|| None::<String>);
        let name_input = use_state(String::new);
        let tag_input = use_state(String::new);
        let invite_input = use_state(String::new);
        let mut description_input = use_state(String::new);
        let mut color_input = use_state(String::new);
        let mut settings_for = use_state(|| None::<i64>);
        let confirm_leave = use_state(|| false);

        let loading = dispatch.clone();
        use_hook(move || {
            spawn(async move {
                let r = social::club_top().await;
                if let Ok(t) = &r {
                    social::poll::store_club(loading.station(), t.state.clone());
                }
                top.set(Some(r));
            });
        });

        let state = social::CLUB.read().ok().and_then(|c| c.clone());
        let mut list = rect().vertical().width(Size::fill()).spacing(6.);
        list = list.maybe_child(error.read().clone().map(error_line));

        let Some(state) = state else {
            return match top.read().clone() {
                Some(Err(e)) => list.child(error_line(e)).into_element(),
                _ => list.child(note("Loading your club...")).into_element(),
            };
        };

        // settings fields start from the club's current values (once per club)
        if let Some(club) = &state.club
            && *settings_for.peek() != Some(club.id)
        {
            settings_for.set(Some(club.id));
            description_input.set(club.description.clone().unwrap_or_default());
            color_input.set(club.color.clone());
        }

        match &state.club {
            Some(club) => in_club(list, club, &dispatch, error, invite_input, description_input, color_input, confirm_leave),
            None => {
                let open = top.read().as_ref().and_then(|t| t.as_ref().ok()).map(|t| t.open_clubs.clone()).unwrap_or_default();
                no_club(list, &state, &open, &dispatch, error, name_input, tag_input)
            }
        }
        .into_element()
    }
}

fn line(text: String, size: f32, color: Color, bold: bool) -> Element {
    label()
        .text(text)
        .font_size(text_size(size))
        .font_weight(if bold { FontWeight::SEMI_BOLD } else { FontWeight::NORMAL })
        .color(color)
        .max_lines(2)
        .text_overflow(TextOverflow::Ellipsis)
        .into_element()
}

fn card_row() -> Rect {
    rect()
        .horizontal()
        .width(Size::fill())
        .padding(Gaps::new_symmetric(6., 8.))
        .spacing(8.)
        .content(Content::Flex)
        .cross_align(Alignment::Center)
        .corner_radius(rounded(8.))
        .background(colors::component_bg())
}

fn no_club(
    mut list: Rect,
    state: &ClubState,
    open: &[social::OpenClub],
    dispatch: &Actions,
    error: State<Option<String>>,
    name_input: State<String>,
    tag_input: State<String>,
) -> Rect {
    if !state.invites.is_empty() {
        list = list.child(section("CLUB INVITES"));
    }
    for inv in &state.invites {
        let (yes, no) = (dispatch.clone(), dispatch.clone());
        let id = inv.club;
        list = list.child(
            card_row()
                .child(
                    rect()
                        .vertical()
                        .width(Size::flex(1.0))
                        .child(line(format!("[{}] {}", inv.tag, inv.name), 14., hex_color(&inv.color), true))
                        .child(line(format!("Invited by {}", inv.from_name), 11., colors::fg_secondary(), false)),
                )
                .child(Button::new().primary().small().text("Accept").on_press(move |_| club_action(&yes, error, social::club_accept(id))))
                .child(Button::new().secondary().small().text("Decline").on_press(move |_| club_action(&no, error, social::club_decline(id)))),
        );
    }

    list = list.child(section("CREATE A CLUB"));
    let create = dispatch.clone();
    let create_now = move || {
        let mut error = error;
        let name = check_name(&name_input.peek());
        let tag = check_tag(&tag_input.peek());
        match (name, tag) {
            (Ok(name), Ok(tag)) => club_action(&create, error, social::club_create(name, tag)),
            (Err(e), _) | (_, Err(e)) => error.set(Some(e)),
        }
    };
    list = list
        .child(TextInput::new(name_input).placeholder("Club name (3-24)"))
        .child(
            rect()
                .horizontal()
                .width(Size::fill())
                .spacing(8.)
                .content(Content::Flex)
                .cross_align(Alignment::Center)
                .child(rect().width(Size::flex(1.0)).child(TextInput::new(tag_input).placeholder("Tag (2-5)")))
                .child(Button::new().primary().small().text("Create").on_press(move |_| create_now())),
        );

    list = list.child(section("OPEN CLUBS"));
    if open.is_empty() {
        list = list.child(note("No open clubs right now."));
    }
    for c in open {
        let join = dispatch.clone();
        let id = c.id;
        let sub = format!("{} members{}", c.members, c.description.as_deref().filter(|d| !d.is_empty()).map(|d| format!(" · {d}")).unwrap_or_default());
        list = list.child(
            card_row()
                .child(
                    rect()
                        .vertical()
                        .width(Size::flex(1.0))
                        .child(line(format!("[{}] {}", c.tag, c.name), 14., hex_color(&c.color), true))
                        .child(line(sub, 11., colors::fg_secondary(), false)),
                )
                .child(Button::new().primary().small().text("Join").on_press(move |_| club_action(&join, error, social::club_join(id)))),
        );
    }
    list
}

#[allow(clippy::too_many_arguments)]
fn in_club(
    mut list: Rect,
    club: &Club,
    dispatch: &Actions,
    error: State<Option<String>>,
    invite_input: State<String>,
    desc_text: State<String>,
    color_text: State<String>,
    mut confirm_leave: State<bool>,
) -> Rect {
    let role = club.role.clone();
    let chat = dispatch.clone();
    let channel = format!("club:{}", club.id);
    list = list.child(
        rect()
            .vertical()
            .width(Size::fill())
            .padding(Gaps::new_all(12.))
            .spacing(4.)
            .corner_radius(rounded(10.))
            .background(colors::component_bg())
            .child(line(format!("[{}] {}", club.tag, club.name), 18., hex_color(&club.color), true))
            .maybe_child(club.description.clone().filter(|d| !d.is_empty()).map(|d| line(d, 12., colors::fg_secondary(), false)))
            .child(line(
                format!("{} · {} members · you are {}", if club.open { "Open" } else { "Closed" }, club.members.len(), role),
                11.,
                colors::fg_secondary(),
                false,
            ))
            .child(
                rect().horizontal().spacing(8.).padding(Gaps::new(6., 0., 0., 0.)).child(
                    Button::new().primary().small().text("Open club chat").on_press(move |_| {
                        if let Some(client) = social::client() {
                            chat.open_conversation(client.group_for_channel(&channel));
                        }
                    }),
                ),
            ),
    );

    // officers and the owner invite by name
    if rank(&role) >= 1 {
        let invite = dispatch.clone();
        let invite_now = move || {
            let mut input = invite_input;
            let name = input.peek().trim().to_string();
            if !name.is_empty() {
                club_action(&invite, error, social::club_invite(name));
                input.set(String::new());
            }
        };
        list = list.child(section("INVITE")).child(
            rect()
                .horizontal()
                .width(Size::fill())
                .spacing(8.)
                .content(Content::Flex)
                .cross_align(Alignment::Center)
                .child(rect().width(Size::flex(1.0)).child(TextInput::new(invite_input).placeholder("Minecraft name")))
                .child(Button::new().primary().small().text("Invite").on_press(move |_| invite_now())),
        );
        for i in &club.invited {
            list = list.child(card_row().child(line(format!("{} · invited", i.name), 12., colors::fg_secondary(), false)));
        }
    }

    list = list.child(section(&format!("MEMBERS ({})", club.members.len())));
    for m in &club.members {
        let player = parse_uuid(&m.uuid).unwrap_or(Uuid::nil());
        let sub = format!("{}{} · {:.1} h", m.role, if m.online { " · online" } else { "" }, m.hours);
        let mut r = card_row()
            .child(Avatar::new(player.to_string()).size(28.).radius(6.))
            .child(
                rect()
                    .vertical()
                    .width(Size::flex(1.0))
                    .child(line(m.name.clone(), 14., colors::fg_primary(), true))
                    .child(line(sub, 11., if m.online { colors::success() } else { colors::fg_secondary() }, false)),
            );
        if m.uuid != club.owner && can_manage(&role) {
            let change = dispatch.clone();
            let who = m.uuid.clone();
            r = if m.role == "officer" {
                r.child(Button::new().ghost().small().text("Demote").on_press(move |_| club_action(&change, error, social::club_demote(who.clone()))))
            } else {
                r.child(Button::new().ghost().small().text("Promote").on_press(move |_| club_action(&change, error, social::club_promote(who.clone()))))
            };
        }
        if can_kick(&role, &m.role) {
            let kick = dispatch.clone();
            let who = m.uuid.clone();
            r = r.child(Button::new().ghost().small().text("Kick").on_press(move |_| club_action(&kick, error, social::club_kick(who.clone()))));
        }
        list = list.child(r);
    }

    if can_manage(&role) {
        let save = dispatch.clone();
        let toggle = dispatch.clone();
        let open_now = club.open;
        list = list
            .child(section("SETTINGS"))
            .child(TextInput::new(desc_text).placeholder("Description (up to 120)"))
            .child(
                rect()
                    .horizontal()
                    .width(Size::fill())
                    .spacing(8.)
                    .content(Content::Flex)
                    .cross_align(Alignment::Center)
                    .child(rect().width(Size::flex(1.0)).child(TextInput::new(color_text).placeholder("#FFC400")))
                    .child(Button::new().primary().small().text("Save").on_press(move |_| {
                        let mut error = error;
                        let description = desc_text.peek().trim().to_string();
                        if description.chars().count() > MAX_DESCRIPTION {
                            error.set(Some(format!("Descriptions are at most {MAX_DESCRIPTION} characters.")));
                            return;
                        }
                        let color = color_text.peek().trim().to_uppercase();
                        let color = (!color.is_empty()).then_some(color);
                        club_action(&save, error, social::club_settings(social::ClubSettings { description: Some(description), open: None, color }));
                    })),
            )
            .child(
                Button::new()
                    .secondary()
                    .small()
                    .text(if open_now { "Make club closed (invite only)" } else { "Make club open (anyone can join)" })
                    .on_press(move |_| {
                        club_action(&toggle, error, social::club_settings(social::ClubSettings { description: None, open: Some(!open_now), color: None }));
                    }),
            );
    }

    let leave = dispatch.clone();
    let confirming = *confirm_leave.read();
    list.child(
        rect().padding(Gaps::new(10., 0., 0., 0.)).child(
            Button::new()
                .danger()
                .small()
                .text(if confirming { "Really leave the club?" } else { "Leave club" })
                .on_press(move |_| {
                    if *confirm_leave.peek() {
                        confirm_leave.set(false);
                        club_action(&leave, error, social::club_leave());
                    } else {
                        confirm_leave.set(true);
                    }
                }),
        ),
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn officer_kicks_members_only() {
        assert!(can_kick("officer", "member"));
        assert!(!can_kick("officer", "officer"));
        assert!(!can_kick("officer", "owner"));
        assert!(can_kick("owner", "officer"));
        assert!(can_kick("owner", "member"));
        assert!(!can_kick("member", "member"));
    }

    #[test]
    fn only_owner_manages() {
        assert!(can_manage("owner"));
        assert!(!can_manage("officer"));
        assert!(!can_manage("member"));
    }

    #[test]
    fn create_form_mirrors_server_rules() {
        assert_eq!(check_name(" Sun  Club "), Ok("Sun Club".to_string()));
        assert!(check_name("ab").is_err());
        assert!(check_name("Bad§Name").is_err());
        assert_eq!(check_tag("sun"), Ok("SUN".to_string()));
        assert!(check_tag("S").is_err());
        assert!(check_tag("TOOLONG").is_err());
    }
}
