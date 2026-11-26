//! Rclient referral page: your invite code, the hours of your inviter / you / the players you
//! invited, a code box, and the "most hours together" + "most invites" leaderboards.

use freya::prelude::*;

use crate::components::{Button, ScrollArea, TextInput};
use crate::rclient_net::{self, BoardRow, Leaderboard, PlayerHours, Summary, format_hours};
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;

#[derive(PartialEq)]
pub struct Referral;

type Loaded<T> = Option<Result<T, String>>;

impl Component for Referral {
    fn render(&self) -> impl IntoElement {
        let mut summary = use_state(|| None::<Result<Summary, String>>);
        let mut board = use_state(|| None::<Result<Leaderboard, String>>);
        let code_input = use_state(String::new);
        let mut redeem_error = use_state(|| None::<String>);
        let mut busy = use_state(|| false);
        let mut copied = use_state(|| false);

        let reload = move || {
            spawn(async move {
                summary.set(Some(rclient_net::summary().await));
                board.set(Some(rclient_net::leaderboard().await));
            });
        };
        use_hook(move || reload());

        let redeem = move || {
            let (mut busy, mut redeem_error, mut summary, mut board) = (busy, redeem_error, summary, board);
            let code = code_input.peek().trim().to_string();
            if code.is_empty() || *busy.peek() {
                return;
            }
            busy.set(true);
            redeem_error.set(None);
            spawn(async move {
                match rclient_net::redeem(code).await {
                    Ok(s) => {
                        summary.set(Some(Ok(s)));
                        board.set(Some(rclient_net::leaderboard().await));
                    }
                    Err(e) => redeem_error.set(Some(e)),
                }
                busy.set(false);
            });
        };

        let body: Element = match summary.read().clone() {
            None => note("Loading your referral stats..."),
            Some(Err(e)) => rect()
                .vertical()
                .spacing(12.)
                .child(note(&e))
                .child(Button::new().secondary().text("Try again").on_press(move |_| reload()))
                .into_element(),
            Some(Ok(s)) => {
                let code = s.me.code.clone();
                rect()
                    .vertical()
                    .width(Size::fill())
                    .spacing(20.)
                    .child(
                        rect()
                            .horizontal()
                            .width(Size::fill())
                            .content(Content::Flex)
                            .spacing(20.)
                            .child(code_card(code, copied))
                            .child(team_card(&s)),
                    )
                    .child(redeem_card(&s, code_input, redeem_error.read().clone(), *busy.read(), redeem))
                    .child(tree_card(&s))
                    .into_element()
            }
        };

        rect()
            .vertical()
            .width(Size::fill())
            .height(Size::fill())
            .overflow(Overflow::Clip)
            .child(
                ScrollArea::new().width(Size::fill()).height(Size::fill()).child(
                    rect()
                        .vertical()
                        .width(Size::fill())
                        .padding(Gaps::new(0., 40., 40., 40.))
                        .spacing(24.)
                        .child(header())
                        .child(body)
                        .child(boards(board.read().clone())),
                ),
            )
    }
}

fn header() -> Element {
    rect()
        .vertical()
        .spacing(2.)
        .child(
            label()
                .text("Referral")
                .font_size(text_size(32.))
                .font_weight(FontWeight::BOLD)
                .color(colors::fg_primary()),
        )
        .child(
            label()
                .text("Invite friends with your code. You see your inviter, yourself and the players you invited.")
                .font_size(text_size(14.))
                .color(colors::fg_secondary()),
        )
        .into_element()
}

fn card() -> Rect {
    rect()
        .vertical()
        .padding(Gaps::new_all(20.))
        .spacing(10.)
        .background(colors::card())
        .corner_radius(rounded(12.))
        .border(border_all_color(1., colors::component_border()))
}

fn title(text: &str) -> Element {
    label()
        .text(text.to_string())
        .font_size(text_size(13.))
        .font_weight(FontWeight::SEMI_BOLD)
        .color(colors::fg_secondary())
        .into_element()
}

fn big(text: String, color: Color) -> Element {
    label()
        .text(text)
        .font_size(text_size(34.))
        .font_weight(FontWeight::BOLD)
        .color(color)
        .into_element()
}

fn note(text: &str) -> Element {
    label()
        .text(text.to_string())
        .font_size(text_size(15.))
        .color(colors::fg_secondary())
        .into_element()
}

fn code_card(code: String, mut copied: State<bool>) -> Element {
    let to_copy = code.clone();
    card()
        .width(Size::flex(1.0))
        .child(title("YOUR INVITE CODE"))
        .child(big(code, colors::brand()))
        .child(
            Button::new()
                .primary()
                .text(if *copied.read() { "Copied!" } else { "Copy code" })
                .on_press(move |_| {
                    if freya::text_edit::Clipboard::set(to_copy.clone()).is_ok() {
                        copied.set(true);
                    }
                }),
        )
        .into_element()
}

fn team_card(s: &Summary) -> Element {
    card()
        .width(Size::flex(1.0))
        .child(title("HOURS TOGETHER  (you + players you invited)"))
        .child(big(format_hours(s.team.hours), colors::fg_primary()))
        .child(note(&format!(
            "{} invites  ·  #{} in hours  ·  #{} in invites",
            s.team.invites, s.team.rank_hours, s.team.rank_invites
        )))
        .into_element()
}

fn person_row(role: &str, p: &PlayerHours, highlight: bool) -> Element {
    rect()
        .horizontal()
        .width(Size::fill())
        .padding(Gaps::new_symmetric(10., 14.))
        .corner_radius(rounded(8.))
        .background(if highlight { colors::with_alpha(colors::brand(), 40) } else { colors::component_bg() })
        .cross_align(Alignment::Center)
        .content(Content::Flex)
        .child(
            label()
                .text(role.to_string())
                .width(Size::px(110.))
                .font_size(text_size(12.))
                .color(colors::fg_secondary()),
        )
        .child(
            label()
                .text(p.name.clone())
                .width(Size::flex(1.0))
                .font_size(text_size(15.))
                .font_weight(FontWeight::SEMI_BOLD)
                .color(colors::fg_primary()),
        )
        .child(
            label()
                .text(format_hours(p.hours))
                .font_size(text_size(15.))
                .font_weight(FontWeight::BOLD)
                .color(if highlight { colors::brand() } else { colors::fg_primary() }),
        )
        .into_element()
}

fn tree_card(s: &Summary) -> Element {
    let me = PlayerHours { name: s.me.name.clone(), hours: s.me.hours };
    let mut c = card().width(Size::fill()).child(title("YOUR INVITE CIRCLE"));
    if let Some(inviter) = &s.inviter {
        c = c.child(person_row("Invited you", inviter, false));
    }
    c = c.child(person_row("You", &me, true));
    if s.invitees.is_empty() {
        c = c.child(note("Nobody joined with your code yet. Share it with your friends!"));
    }
    for p in &s.invitees {
        c = c.child(person_row("You invited", p, false));
    }
    c.into_element()
}

/// Where a player enters a friend's invite code (always shown, says why when it can't be used).
fn redeem_card(
    s: &Summary,
    input: State<String>,
    error: Option<String>,
    busy: bool,
    redeem: impl Fn() + Clone + 'static,
) -> Element {
    let c = card().width(Size::fill()).child(title("ENTER A FRIEND'S INVITE CODE"));
    if let Some(inviter) = &s.inviter {
        return c
            .child(note(&format!("You joined with {}'s code. Every hour you play also counts for their team.", inviter.name)))
            .into_element();
    }
    if !s.can_redeem {
        return c
            .child(note("Invite codes can only be used in your first 7 days on Solar Client, and yours are over."))
            .into_element();
    }
    let on_submit = redeem.clone();
    c
        .child(note("Did a friend invite you? Enter their code: you both get a team and they get closer to invite capes. Works in your first 7 days."))
        .child(
            rect()
                .horizontal()
                .spacing(10.)
                .cross_align(Alignment::Center)
                .child(
                    rect().width(Size::px(220.)).child(
                        TextInput::new(input)
                            .placeholder("ABC123")
                            .on_submit(move |_| on_submit()),
                    ),
                )
                .child(
                    Button::new()
                        .primary()
                        .enabled(!busy)
                        .text(if busy { "Checking..." } else { "Use code" })
                        .on_press(move |_| redeem()),
                ),
        )
        .maybe_child(error.map(|e| {
            label().text(e).font_size(text_size(13.)).color(colors::danger()).into_element()
        }))
        .into_element()
}

fn boards(board: Loaded<Leaderboard>) -> Element {
    match board {
        None => note("Loading leaderboards..."),
        Some(Err(e)) => note(&format!("Leaderboards unavailable: {e}")),
        Some(Ok(b)) => rect()
            .horizontal()
            .width(Size::fill())
            .content(Content::Flex)
            .spacing(20.)
            .child(board_card("MOST HOURS TOGETHER", &b.by_hours, true))
            .child(board_card("MOST INVITES", &b.by_invites, false))
            .into_element(),
    }
}

fn board_card(name: &str, rows: &[BoardRow], hours_first: bool) -> Element {
    let mut c = card().width(Size::flex(1.0)).child(title(name));
    if rows.is_empty() {
        c = c.child(note("No players yet."));
    }
    for (i, r) in rows.iter().enumerate() {
        let value = if hours_first {
            format_hours(r.hours)
        } else {
            format!("{} invites", r.invites)
        };
        let medal = match i {
            0 => colors::brand(),
            1 | 2 => colors::fg_primary(),
            _ => colors::fg_secondary(),
        };
        c = c.child(
            rect()
                .horizontal()
                .width(Size::fill())
                .content(Content::Flex)
                .padding(Gaps::new_symmetric(4., 0.))
                .child(
                    label()
                        .text(format!("#{}", i + 1))
                        .width(Size::px(40.))
                        .font_size(text_size(14.))
                        .font_weight(FontWeight::BOLD)
                        .color(medal),
                )
                .child(
                    label()
                        .text(r.name.clone())
                        .width(Size::flex(1.0))
                        .font_size(text_size(14.))
                        .color(colors::fg_primary()),
                )
                .child(
                    label()
                        .text(value)
                        .font_size(text_size(14.))
                        .font_weight(FontWeight::SEMI_BOLD)
                        .color(colors::fg_primary()),
                ),
        );
    }
    c.into_element()
}
