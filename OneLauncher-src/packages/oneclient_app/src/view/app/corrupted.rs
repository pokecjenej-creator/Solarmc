//! Corrupted Universe: community event with the partner server corruptedmc.lol. The whole community plays
//! 1000 hours there; every 200 hours unlock a free purple-and-black cosmetic for everyone. Playtime is
//! counted by the mod while you are on corruptedmc.lol (see EventPing in the mod).
//! The event cards are shared with the Winter Holidays event on the Christmas page (`event_body` with another
//! `EventLook`).

use freya::prelude::*;

use crate::components::{AssetImage, ScrollArea};
use crate::hooks::{settled_or_loading, use_active_cluster_id, use_clusters, use_dispatch};
use crate::rclient_net::{self, CommunityEvent, EventCoinReward, EventReward};
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;
use crate::utils::sort_clusters_for_home;

#[derive(PartialEq)]
pub struct CorruptedUniverse;

const SERVER: &str = "corruptedmc.lol";
/// Height of the progress column (the "sloupec") in px.
const COLUMN_H: f32 = 460.;

fn purple() -> Color {
    Color::from_rgb(160, 48, 255)
}

/// Colours and words of one community event page (Corrupted Universe here, Winter Holidays on the Christmas page).
pub(crate) struct EventLook {
    pub accent: Color,
    pub light: Color,
    pub panel: Color,
    /// empty part of the progress column, and the dark end of its fill
    pub track: Color,
    pub deep: Color,
    pub live: &'static str,
    pub soon: &'static str,
    pub coin_title: &'static str,
    pub top_title: &'static str,
    pub top_empty: &'static str,
    pub top_note: &'static str,
}

fn cu_look() -> EventLook {
    EventLook {
        accent: purple(),
        light: violet(),
        panel: panel(),
        track: Color::from_rgb(26, 10, 40),
        deep: Color::from_rgb(70, 10, 130),
        live: "The event is running: every minute you play on corruptedmc.lol with Solar Client counts.",
        soon: "The event hasn't started yet. You can look around already; hours start counting when it launches (you'll see it in News).",
        coin_title: "YOUR SOLAR COINS (your own hours on corruptedmc.lol, paid automatically)",
        top_title: "TOP PLAYERS ON CORRUPTEDMC.LOL",
        top_empty: "Nobody has played yet. Be the first: join corruptedmc.lol with Solar Client.",
        top_note: "Only time played with Solar Client counts. The game tells Solar Client the server address only while you're on corruptedmc.lol.",
    }
}

/// Banner, progress column and the cards (stats, free rewards, your coins, top players) of a community event.
pub(crate) fn event_body(ev: &CommunityEvent, look: &EventLook) -> Element {
    rect()
        .vertical()
        .width(Size::fill())
        .spacing(24.)
        .child(status_banner(ev, look))
        .child(
            rect()
                .horizontal()
                .width(Size::fill())
                .spacing(36.)
                .child(progress_column(ev, look))
                .child(
                    rect()
                        .vertical()
                        .width(Size::flex(1.))
                        .spacing(18.)
                        .child(stats_card(ev, look))
                        .child(rewards(&ev.rewards, look))
                        .child(coin_rewards(&ev.coin_rewards, ev.my_hours, look))
                        .child(top_card(ev, look)),
                )
                .content(Content::Flex),
        )
        .into_element()
}
fn violet() -> Color {
    Color::from_rgb(231, 182, 255)
}
fn void_bg() -> Color {
    Color::from_rgb(10, 4, 16)
}
fn panel() -> Color {
    Color::from_argb(215, 20, 8, 32)
}

impl Component for CorruptedUniverse {
    fn render(&self) -> impl IntoElement {
        let mut data = use_state(|| None::<Result<CommunityEvent, String>>);
        let mut hovered = use_state(|| false);
        let dispatch = use_dispatch();
        let clusters_query = use_clusters();
        let active_id = use_active_cluster_id();

        use_hook(move || {
            spawn(async move { data.set(Some(rclient_net::community_event().await)) });
        });

        // play on the Home's selected version (or the first one) and join corruptedmc.lol right away
        let sorted = sort_clusters_for_home(settled_or_loading(&clusters_query).unwrap_or_default());
        let cluster = active_id
            .read()
            .and_then(|id| sorted.iter().find(|c| c.id == id).map(|c| c.id))
            .or_else(|| sorted.first().map(|c| c.id));

        let play = {
            let dispatch = dispatch.clone();
            rect()
                .padding(Gaps::new(14., 28., 14., 28.))
                .corner_radius(rounded(10.))
                .background(if *hovered.read() { Color::from_rgb(182, 84, 255) } else { purple() })
                .border(border_all_color(2., violet()))
                .cursor(if cluster.is_some() { CursorIcon::Pointer } else { CursorIcon::Default })
                .on_pointer_enter(move |_| hovered.set(true))
                .on_pointer_leave(move |_| hovered.set(false))
                .on_press(move |_| {
                    if let Some(id) = cluster {
                        dispatch.launch_cluster_to_server(id, SERVER);
                    }
                })
                .child(
                    label()
                        .text(format!("PLAY ON {}", SERVER.to_uppercase()))
                        .font_size(text_size(17.))
                        .font_weight(FontWeight::BOLD)
                        .color(Color::WHITE),
                )
        };

        let header = rect()
            .horizontal()
            .width(Size::fill())
            .spacing(28.)
            .cross_align(Alignment::Center)
            .child(big_cu())
            .child(
                rect()
                    .vertical()
                    .spacing(8.)
                    .child(
                        label()
                            .text("CORRUPTED UNIVERSE")
                            .font_size(text_size(34.))
                            .font_weight(FontWeight::BOLD)
                            .color(Color::WHITE),
                    )
                    .child(
                        label()
                            .text("Community event. Play together on corruptedmc.lol: every 200 hours the community plays unlock a free cosmetic for every Solar Client player.")
                            .width(Size::px(560.))
                            .font_size(text_size(15.))
                            .color(violet()),
                    )
                    .child(rect().padding(Gaps::new(8., 0., 0., 0.)).child(play)),
            );

        let look = cu_look();
        let body: Element = match data.read().clone() {
            None => note("Loading the event...", &look),
            Some(Err(e)) => note(&e, &look),
            Some(Ok(ev)) => event_body(&ev, &look),
        };

        rect()
            .width(Size::fill())
            .height(Size::fill())
            .overflow(Overflow::Clip)
            .background(
                LinearGradient::new()
                    .angle(160.)
                    .stop((Color::from_rgb(34, 8, 58), 0.))
                    .stop((void_bg(), 55.))
                    .stop((Color::from_rgb(4, 1, 8), 100.)),
            )
            .children(background_shards())
            .child(
                ScrollArea::new().width(Size::fill()).height(Size::fill()).child(
                    rect()
                        .vertical()
                        .width(Size::fill())
                        .padding(Gaps::new(24., 40., 40., 40.))
                        .spacing(32.)
                        .child(header)
                        .child(body),
                ),
            )
    }
}

/// Purple glitch blocks floating in the background (drawn behind the content).
fn background_shards() -> Vec<Element> {
    // (left, top, width, height, alpha)
    let blocks: [(f32, f32, f32, f32, u8); 11] = [
        (-60., 60., 260., 260., 34),
        (120., 330., 90., 90., 50),
        (40., 520., 160., 40., 40),
        (610., -40., 220., 120., 30),
        (900., 140., 70., 70., 60),
        (980., 40., 300., 300., 26),
        (1120., 420., 140., 30., 50),
        (760., 520., 260., 260., 22),
        (430., 620., 60., 60., 55),
        (1240., 700., 200., 200., 30),
        (320., 120., 24., 24., 90),
    ];
    blocks
        .iter()
        .map(|&(l, t, w, h, a)| {
            rect()
                .position(Position::new_absolute().left(l).top(t))
                .width(Size::px(w))
                .height(Size::px(h))
                .corner_radius(rounded(4.))
                .background(colors::with_alpha(purple(), a))
                .border(border_all_color(1., colors::with_alpha(violet(), a / 2)))
                .into_element()
        })
        .collect()
}

/// The big "CU": purple letters with a pale glitch copy offset behind them.
fn big_cu() -> Element {
    let letters = |color: Color| {
        label()
            .text("CU")
            .font_size(text_size(150.))
            .font_weight(FontWeight::BLACK)
            .color(color)
    };
    rect()
        .width(Size::px(250.))
        .height(Size::px(180.))
        .child(
            rect()
                .position(Position::new_absolute().left(7.).top(5.))
                .child(letters(colors::with_alpha(violet(), 90))),
        )
        .child(
            rect()
                .position(Position::new_absolute().left(-4.).top(-2.))
                .child(letters(colors::with_alpha(Color::from_rgb(60, 0, 120), 200))),
        )
        .child(rect().position(Position::new_absolute()).child(letters(purple())))
        .into_element()
}

/// The column: community hours filling up from the bottom, with the reward marks.
pub(crate) fn progress_column(ev: &CommunityEvent, look: &EventLook) -> Element {
    let goal = ev.goal_hours.max(1) as f32;
    let pct = (ev.hours as f32 / goal).clamp(0., 1.);
    let track = rect()
        .width(Size::px(34.))
        .height(Size::px(COLUMN_H))
        .corner_radius(rounded(17.))
        .background(look.track)
        .border(border_all_color(2., colors::with_alpha(look.accent, 160)))
        .overflow(Overflow::Clip)
        .main_align(Alignment::End)
        .child(
            rect()
                .width(Size::fill())
                .height(Size::px(COLUMN_H * pct))
                .background(
                    LinearGradient::new()
                        .angle(0.)
                        .stop((look.light, 0.))
                        .stop((look.accent, 35.))
                        .stop((look.deep, 100.)),
                ),
        );

    let mut marks = rect().width(Size::px(150.)).height(Size::px(COLUMN_H));
    for r in &ev.rewards {
        let y = COLUMN_H * (1. - r.hours as f32 / goal);
        marks = marks.child(
            rect()
                .position(Position::new_absolute().left(0.).top((y - 11.).max(0.)))
                .horizontal()
                .spacing(8.)
                .cross_align(Alignment::Center)
                .child(
                    rect()
                        .width(Size::px(14.))
                        .height(Size::px(3.))
                        .background(if r.unlocked { look.light } else { colors::with_alpha(look.light, 90) }),
                )
                .child(
                    label()
                        .text(format!("{} h", r.hours))
                        .font_size(text_size(15.))
                        .font_weight(FontWeight::BOLD)
                        .color(if r.unlocked { look.light } else { colors::with_alpha(look.light, 140) }),
                ),
        );
    }

    rect()
        .vertical()
        .spacing(12.)
        .cross_align(Alignment::Center)
        .child(
            label()
                .text(format!("{:.0} %", pct * 100.))
                .font_size(text_size(22.))
                .font_weight(FontWeight::BOLD)
                .color(Color::WHITE),
        )
        .child(rect().horizontal().spacing(10.).child(track).child(marks))
        .child(
            label()
                .text("COMMUNITY")
                .font_size(text_size(12.))
                .font_weight(FontWeight::BOLD)
                .color(colors::with_alpha(look.light, 170)),
        )
        .into_element()
}

/** LIVE, or "hasn't started yet" (server events: until an admin launches them; playtime events: until their date). */
pub(crate) fn status_banner(ev: &CommunityEvent, look: &EventLook) -> Element {
    let (headline, text, color) = if ev.active {
        ("LIVE NOW", look.live, look.light)
    } else {
        ("COMING SOON", look.soon, Color::from_rgb(255, 196, 0))
    };
    rect()
        .horizontal()
        .width(Size::fill())
        .padding(Gaps::new(12., 18., 12., 18.))
        .spacing(16.)
        .cross_align(Alignment::Center)
        .background(look.panel)
        .corner_radius(rounded(10.))
        .border(border_all_color(2., color))
        .child(
            label()
                .text(headline)
                .font_size(text_size(16.))
                .font_weight(FontWeight::BOLD)
                .color(color),
        )
        .child(label().text(text).width(Size::flex(1.)).font_size(text_size(14.)).color(Color::WHITE))
        .content(Content::Flex)
        .into_element()
}

/** Your own hours earn coins, paid automatically once per milestone. */
pub(crate) fn coin_rewards(list: &[EventCoinReward], my_hours: f64, look: &EventLook) -> Element {
    let mut row = rect().horizontal().width(Size::fill()).spacing(12.);
    for m in list {
        let done = m.claimed;
        let accent = if done { Color::from_rgb(255, 196, 0) } else { colors::with_alpha(look.accent, 150) };
        row = row.child(
            rect()
                .vertical()
                .width(Size::flex(1.))
                .padding(Gaps::new_all(12.))
                .spacing(4.)
                .cross_align(Alignment::Center)
                .background(look.panel)
                .corner_radius(rounded(10.))
                .border(border_all_color(if done { 2. } else { 1. }, accent))
                .child(
                    label()
                        .text(format!("{} HOURS", m.hours))
                        .font_size(text_size(12.))
                        .font_weight(FontWeight::BOLD)
                        .color(look.light),
                )
                .child(
                    label()
                        .text(format!("+{} coins", m.coins))
                        .font_size(text_size(18.))
                        .font_weight(FontWeight::BOLD)
                        .color(if done { Color::from_rgb(255, 196, 0) } else { Color::WHITE }),
                )
                .child(
                    label()
                        .text(if done {
                            "PAID".to_string()
                        } else {
                            format!("{:.1} / {} h", my_hours.min(m.hours as f64), m.hours)
                        })
                        .font_size(text_size(12.))
                        .color(colors::with_alpha(look.light, 200)),
                ),
        );
    }
    rect()
        .vertical()
        .width(Size::fill())
        .spacing(12.)
        .child(section_title(look.coin_title, look))
        .child(row.content(Content::Flex))
        .into_element()
}

pub(crate) fn stats_card(ev: &CommunityEvent, look: &EventLook) -> Element {
    let stat = |value: String, what: &str| {
        rect()
            .vertical()
            .spacing(2.)
            .child(label().text(value).font_size(text_size(24.)).font_weight(FontWeight::BOLD).color(Color::WHITE))
            .child(label().text(what.to_string()).font_size(text_size(13.)).color(look.light))
            .into_element()
    };
    let next = ev.rewards.iter().find(|r| !r.unlocked);
    let next_text = match next {
        Some(r) => format!(
            "{:.1} more hours until {} unlocks for everyone.",
            (r.hours as f64 - ev.hours).max(0.),
            r.name
        ),
        None => "The community unlocked every reward. Thank you for playing!".to_string(),
    };
    card(look)
        .child(
            rect()
                .horizontal()
                .spacing(44.)
                .child(stat(format!("{:.1} / {} h", ev.hours, ev.goal_hours), "played by the community"))
                .child(stat(ev.players.to_string(), "players took part"))
                .child(stat(ev.online.to_string(), "playing right now"))
                .child(stat(format!("{:.1} h", ev.my_hours), "your hours")),
        )
        .child(label().text(next_text).font_size(text_size(14.)).color(look.light))
        .into_element()
}

pub(crate) fn rewards(list: &[EventReward], look: &EventLook) -> Element {
    let mut row = rect().horizontal().width(Size::fill()).spacing(14.);
    for r in list {
        let accent = if r.unlocked { look.light } else { colors::with_alpha(look.accent, 120) };
        row = row.child(
            rect()
                .vertical()
                .width(Size::flex(1.))
                .padding(Gaps::new_all(14.))
                .spacing(8.)
                .cross_align(Alignment::Center)
                .background(look.panel)
                .corner_radius(rounded(12.))
                .border(border_all_color(if r.unlocked { 2. } else { 1. }, accent))
                .child(
                    label()
                        .text(format!("{} HOURS", r.hours))
                        .font_size(text_size(12.))
                        .font_weight(FontWeight::BOLD)
                        .color(accent),
                )
                .child(reward_preview(r, look))
                .child(
                    label()
                        .text(r.name.clone())
                        .font_size(text_size(15.))
                        .font_weight(FontWeight::BOLD)
                        .color(Color::WHITE),
                )
                .child(
                    label()
                        .text(r.description.clone())
                        .width(Size::fill())
                        .text_align(TextAlign::Center)
                        .font_size(text_size(12.))
                        .color(colors::with_alpha(look.light, 200)),
                )
                .child(
                    label()
                        .text(if r.unlocked { "UNLOCKED - equip it in Wardrobe" } else { "Locked" })
                        .font_size(text_size(12.))
                        .font_weight(FontWeight::BOLD)
                        .color(if r.unlocked { look.light } else { colors::with_alpha(look.light, 120) }),
                ),
        );
    }
    rect()
        .vertical()
        .width(Size::fill())
        .spacing(12.)
        .child(section_title("FREE REWARDS FOR EVERYONE", look))
        .child(row.content(Content::Flex))
        .into_element()
}

fn reward_preview(r: &EventReward, look: &EventLook) -> Element {
    // cape previews (assets/rclient_capes) and 3D icons (assets/rclient_cosmetics) when the launcher has them
    let image = if r.slot == "cape" { format!("rclient_capes/{}.png", r.id) } else { format!("rclient_cosmetics/{}.png", r.id) };
    if AssetImage::exists(&image) {
        let el = AssetImage::new(image, 84.);
        return if r.unlocked { el.into_element() } else { rect().opacity(0.45).child(el).into_element() };
    }
    let glyph = match r.slot.as_str() {
        "hat" => "CROWN",
        "aura" => "AURA",
        "pet" => "PET",
        "cape" => "CAPE",
        _ => "BOOTS",
    };
    rect()
        .width(Size::px(84.))
        .height(Size::px(84.))
        .corner_radius(rounded(42.))
        .main_align(Alignment::Center)
        .cross_align(Alignment::Center)
        .background(colors::with_alpha(look.accent, if r.unlocked { 90 } else { 40 }))
        .border(border_all_color(3., if r.unlocked { look.light } else { colors::with_alpha(look.accent, 140) }))
        .child(
            label()
                .text(glyph)
                .font_size(text_size(14.))
                .font_weight(FontWeight::BOLD)
                .color(look.light),
        )
        .into_element()
}

pub(crate) fn top_card(ev: &CommunityEvent, look: &EventLook) -> Element {
    let mut c = card(look).child(section_title(look.top_title, look));
    if ev.top.is_empty() {
        c = c.child(note(look.top_empty, look));
    }
    for (i, p) in ev.top.iter().enumerate() {
        c = c.child(
            rect()
                .horizontal()
                .width(Size::fill())
                .content(Content::Flex)
                .child(
                    label()
                        .text(format!("{}.  {}", i + 1, p.name))
                        .width(Size::flex(1.))
                        .font_size(text_size(14.))
                        .color(Color::WHITE),
                )
                .child(label().text(format!("{:.1} h", p.hours)).font_size(text_size(14.)).color(look.light)),
        );
    }
    c.child(note(look.top_note, look)).into_element()
}

fn card(look: &EventLook) -> Rect {
    rect()
        .vertical()
        .width(Size::fill())
        .padding(Gaps::new_all(18.))
        .spacing(10.)
        .background(look.panel)
        .corner_radius(rounded(12.))
        .border(border_all_color(1., colors::with_alpha(look.accent, 150)))
}

fn section_title(text: &str, look: &EventLook) -> Element {
    label()
        .text(text.to_string())
        .font_size(text_size(14.))
        .font_weight(FontWeight::BOLD)
        .color(look.light)
        .into_element()
}

pub(crate) fn note(text: &str, look: &EventLook) -> Element {
    label()
        .text(text.to_string())
        .font_size(text_size(13.))
        .color(colors::with_alpha(look.light, 190))
        .into_element()
}
