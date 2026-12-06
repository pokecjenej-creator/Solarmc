//! Solar Christmas (1 December - 6 January): the advent calendar and the Winter Holidays community event.
//! Advent: 24 doors, one per day of December 1-24; coins behind most, a winter cosmetic behind 6, 12, 18 and 24.
//! Missed doors stay openable until 6 January. The server decides what opens (Rclient/server/rclient/advent.ts).
//! Winter Holidays (20 Dec - 6 Jan): every hour played with Solar Client counts, shown with the same cards as the
//! Corrupted Universe page (`corrupted::event_body`).

use freya::prelude::*;

use super::corrupted::{EventLook, event_body, note};
use crate::components::{AssetImage, ScrollArea};
use crate::rclient_net::{self, AdventDoor, AdventState, CommunityEvent};
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;

#[derive(PartialEq)]
pub struct Christmas;

const DOOR_H: f32 = 104.;

fn red() -> Color {
    Color::from_rgb(214, 40, 52)
}
fn gold() -> Color {
    Color::from_rgb(255, 214, 106)
}
fn snow() -> Color {
    Color::from_rgb(236, 244, 255)
}
fn pine() -> Color {
    Color::from_rgb(64, 186, 112)
}
fn panel() -> Color {
    Color::from_argb(220, 10, 22, 40)
}

/// True from 1 December to 6 January (local date): the sidebar shows the Christmas page.
pub fn in_season() -> bool {
    use chrono::Datelike;
    let today = chrono::Local::now().date_naive();
    today.month() == 12 || (today.month() == 1 && today.day() <= 6)
}

fn winter_look() -> EventLook {
    EventLook {
        accent: red(),
        light: snow(),
        panel: panel(),
        track: Color::from_rgb(14, 30, 52),
        deep: Color::from_rgb(120, 14, 24),
        live: "The Winter Holidays are on: every minute you play with Solar Client counts, on any server or in singleplayer.",
        soon: "The Winter Holidays start on 20 December. From then on every minute you play with Solar Client counts, until 6 January.",
        coin_title: "YOUR SOLAR COINS (your own hours during the event, paid automatically)",
        top_title: "MOST HOURS THESE HOLIDAYS",
        top_empty: "Nobody has played yet. The event counts from 20 December.",
        top_note: "Only time played with Solar Client counts (the launcher reports it every couple of minutes while you play).",
    }
}

impl Component for Christmas {
    fn render(&self) -> impl IntoElement {
        let mut advent = use_state(|| None::<Result<AdventState, String>>);
        let mut event = use_state(|| None::<Result<CommunityEvent, String>>);
        let busy = use_state(|| None::<u32>);
        let message = use_state(|| None::<Result<String, String>>);

        use_hook(move || {
            spawn(async move { advent.set(Some(rclient_net::advent().await)) });
            spawn(async move { event.set(Some(rclient_net::community_event_by_id("holiday").await)) });
        });

        let look = winter_look();
        let header = rect()
            .vertical()
            .spacing(8.)
            .child(
                label()
                    .text("SOLAR CHRISTMAS")
                    .font_size(text_size(34.))
                    .font_weight(FontWeight::BOLD)
                    .color(Color::WHITE),
            )
            .child(
                label()
                    .text("Open a door of the advent calendar every day of December and play together in the Winter Holidays event for free coins and winter cosmetics.")
                    .width(Size::px(640.))
                    .font_size(text_size(15.))
                    .color(colors::with_alpha(snow(), 210)),
            );

        let calendar: Element = match advent.read().clone() {
            None => note("Loading the advent calendar...", &look),
            Some(Err(e)) => note(&e, &look),
            Some(Ok(state)) => advent_card(&state, *busy.read(), message.read().clone(), advent, busy, message),
        };
        let holidays: Element = match event.read().clone() {
            None => note("Loading the Winter Holidays event...", &look),
            Some(Err(e)) => note(&e, &look),
            Some(Ok(ev)) => rect()
                .vertical()
                .width(Size::fill())
                .spacing(16.)
                .child(section("WINTER HOLIDAYS · 20 DECEMBER - 6 JANUARY"))
                .child(event_body(&ev, &look))
                .into_element(),
        };

        rect()
            .width(Size::fill())
            .height(Size::fill())
            .overflow(Overflow::Clip)
            .background(
                LinearGradient::new()
                    .angle(165.)
                    .stop((Color::from_rgb(10, 22, 52), 0.))
                    .stop((Color::from_rgb(6, 14, 30), 55.))
                    .stop((Color::from_rgb(4, 24, 18), 100.)),
            )
            .children(snowflakes())
            .child(
                ScrollArea::new().width(Size::fill()).height(Size::fill()).child(
                    rect()
                        .vertical()
                        .width(Size::fill())
                        .padding(Gaps::new(24., 40., 40., 40.))
                        .spacing(32.)
                        .child(header)
                        .child(calendar)
                        .child(holidays),
                ),
            )
    }
}

/// Soft snow dots behind the content (fixed, deterministic positions).
fn snowflakes() -> Vec<Element> {
    (0..46u32)
        .map(|i| {
            let h = i.wrapping_mul(2654435761);
            let left = (h % 1400) as f32;
            let top = ((h >> 11) % 900) as f32;
            let size = 2. + ((h >> 21) % 4) as f32;
            rect()
                .position(Position::new_absolute().left(left).top(top))
                .width(Size::px(size))
                .height(Size::px(size))
                .corner_radius(rounded(size))
                .background(colors::with_alpha(snow(), 40 + ((h >> 5) % 80) as u8))
                .into_element()
        })
        .collect()
}

fn section(text: &str) -> Element {
    label()
        .text(text.to_string())
        .font_size(text_size(14.))
        .font_weight(FontWeight::BOLD)
        .color(gold())
        .into_element()
}

/// What the status line under the doors says.
fn status_text(state: &AdventState) -> (String, Color) {
    let ready = state.ready();
    if !state.active {
        let t = if state.open == 0 { "The calendar opens on 1 December." } else { "The advent calendar is over. See you next winter!" };
        (t.to_string(), colors::with_alpha(snow(), 190))
    } else if state.need_minutes > 0 {
        let s = if state.need_minutes == 1 { "" } else { "s" };
        (format!("Play {} more minute{s} with Solar Client today to open doors.", state.need_minutes), Color::from_rgb(255, 196, 0))
    } else if ready > 0 {
        let t = if ready == 1 { "1 door is ready. Click it!".to_string() } else { format!("{ready} doors are ready. Click them!") };
        (t, gold())
    } else if state.open < 24 {
        ("Come back tomorrow for the next door.".to_string(), colors::with_alpha(snow(), 190))
    } else {
        ("You opened every door. Merry Christmas!".to_string(), pine())
    }
}

fn advent_card(
    state: &AdventState,
    busy: Option<u32>,
    message: Option<Result<String, String>>,
    advent: State<Option<Result<AdventState, String>>>,
    busy_state: State<Option<u32>>,
    message_state: State<Option<Result<String, String>>>,
) -> Element {
    let (status, status_color) = match &message {
        Some(Ok(m)) => (m.clone(), pine()),
        Some(Err(e)) => (e.clone(), Color::from_rgb(255, 120, 120)),
        None => status_text(state),
    };
    let mut grid = rect().vertical().width(Size::fill()).spacing(10.);
    for row in state.doors.chunks(6) {
        let mut line = rect().horizontal().width(Size::fill()).spacing(10.);
        for d in row {
            line = line.child(door_tile(d, busy, advent, busy_state, message_state));
        }
        grid = grid.child(line.content(Content::Flex));
    }
    rect()
        .vertical()
        .width(Size::fill())
        .padding(Gaps::new_all(18.))
        .spacing(14.)
        .background(panel())
        .corner_radius(rounded(12.))
        .border(border_all_color(1., colors::with_alpha(gold(), 120)))
        .child(
            rect()
                .horizontal()
                .width(Size::fill())
                .content(Content::Flex)
                .child(rect().width(Size::flex(1.)).child(section("ADVENT CALENDAR")))
                .child(
                    label()
                        .text(format!("{} Solar coins", state.coins))
                        .font_size(text_size(14.))
                        .font_weight(FontWeight::BOLD)
                        .color(gold()),
                ),
        )
        .child(grid)
        .child(label().text(status).font_size(text_size(14.)).font_weight(FontWeight::BOLD).color(status_color))
        .child(note("Missed a day? Earlier doors stay open until 6 January. Cosmetics go straight to your Wardrobe.", &winter_look()))
        .into_element()
}

fn door_tile(
    d: &AdventDoor,
    busy: Option<u32>,
    mut advent: State<Option<Result<AdventState, String>>>,
    mut busy_state: State<Option<u32>>,
    mut message: State<Option<Result<String, String>>>,
) -> Element {
    let day = d.day;
    let base = rect()
        .vertical()
        .width(Size::flex(1.))
        .height(Size::px(DOOR_H))
        .padding(Gaps::new_all(8.))
        .spacing(4.)
        .cross_align(Alignment::Center)
        .corner_radius(rounded(10.))
        .overflow(Overflow::Clip);
    let day_label = |color: Color| {
        label().text(day.to_string()).font_size(text_size(20.)).font_weight(FontWeight::BOLD).color(color)
    };

    if d.claimed {
        let reward: Element = match &d.item {
            Some(item) => {
                let image = if item.slot == "cape" { format!("rclient_capes/{}.png", item.id) } else { format!("rclient_cosmetics/{}.png", item.id) };
                let pic: Element = if AssetImage::exists(&image) {
                    AssetImage::new(image, 44.).into_element()
                } else {
                    label().text("GIFT").font_size(text_size(14.)).font_weight(FontWeight::BOLD).color(gold()).into_element()
                };
                rect()
                    .vertical()
                    .cross_align(Alignment::Center)
                    .child(pic)
                    .child(label().text(item.name.clone()).font_size(text_size(11.)).color(snow()))
                    .into_element()
            }
            None => label()
                .text(format!("+{} coins", d.coins))
                .font_size(text_size(15.))
                .font_weight(FontWeight::BOLD)
                .color(gold())
                .into_element(),
        };
        return base
            .background(Color::from_argb(200, 12, 44, 30))
            .border(border_all_color(1., colors::with_alpha(pine(), 160)))
            .child(day_label(colors::with_alpha(pine(), 220)))
            .child(reward)
            .into_element();
    }

    let ready = d.openable;
    let opening = busy == Some(day);
    // the gold ribbon: a vertical and a horizontal band across the door
    let ribbon = colors::with_alpha(gold(), if ready { 230 } else { 70 });
    let mut tile = base
        .background(if ready { red() } else { Color::from_argb(210, 22, 28, 44) })
        .border(border_all_color(if ready { 2. } else { 1. }, if ready { gold() } else { colors::with_alpha(snow(), 40) }))
        .child(
            rect()
                .position(Position::new_absolute().left(0.).top(DOOR_H / 2. - 2.))
                .width(Size::fill())
                .height(Size::px(4.))
                .background(ribbon),
        )
        .child(
            rect()
                .position(Position::new_absolute().top(0.))
                .width(Size::px(4.))
                .height(Size::fill())
                .background(ribbon),
        )
        .child(day_label(if ready { Color::WHITE } else { colors::with_alpha(snow(), 120) }));
    let hint = if opening {
        "OPENING...".to_string()
    } else if ready {
        if d.item.is_some() { "OPEN · GIFT".to_string() } else { "OPEN".to_string() }
    } else if d.item.is_some() {
        format!("GIFT · {day} DEC")
    } else {
        format!("{day} DEC")
    };
    tile = tile.child(rect().height(Size::flex(1.))).child(
        label()
            .text(hint)
            .font_size(text_size(11.))
            .font_weight(FontWeight::BOLD)
            .color(if ready { gold() } else { colors::with_alpha(snow(), 110) }),
    );
    if ready {
        tile = tile.cursor(CursorIcon::Pointer).on_press(move |_| {
            if busy_state.read().is_some() {
                return;
            }
            busy_state.set(Some(day));
            spawn(async move {
                match rclient_net::advent_claim(day).await {
                    Ok(state) => {
                        let text = match &state.claimed {
                            Some(o) => match &o.item {
                                Some(item) => format!("Door {}: {}! Wear it from the Wardrobe.", o.day, item.name),
                                None => format!("Door {}: +{} Solar coins!", o.day, o.coins),
                            },
                            None => format!("Door {day} is open."),
                        };
                        message.set(Some(Ok(text)));
                        advent.set(Some(Ok(state)));
                    }
                    Err(e) => message.set(Some(Err(e))),
                }
                busy_state.set(None);
            });
        });
    }
    tile.into_element()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn door(day: u32, claimed: bool, openable: bool) -> AdventDoor {
        AdventDoor { day, coins: 25, item: None, claimed, openable }
    }

    fn state(active: bool, open: u32, need: i64, doors: Vec<AdventDoor>) -> AdventState {
        AdventState {
            year: 2026,
            today: "2026-12-06".into(),
            open,
            active,
            last_day: "2027-01-06".into(),
            reset_at: String::new(),
            need_minutes: need,
            coins: 0,
            doors,
            claimed: None,
        }
    }

    #[test]
    fn status_counts_ready_doors() {
        let s = state(true, 6, 0, vec![door(1, true, false), door(2, false, true), door(3, false, true)]);
        assert_eq!(s.ready(), 2);
        assert_eq!(status_text(&s).0, "2 doors are ready. Click them!");
    }

    #[test]
    fn status_asks_for_playtime_first() {
        let s = state(true, 6, 3, vec![door(1, false, false)]);
        assert!(status_text(&s).0.starts_with("Play 3 more minutes"));
    }

    #[test]
    fn status_before_and_after_the_season() {
        assert_eq!(status_text(&state(false, 0, 0, vec![])).0, "The calendar opens on 1 December.");
        assert!(status_text(&state(false, 24, 0, vec![])).0.contains("over"));
        assert!(status_text(&state(true, 24, 0, vec![door(24, true, false)])).0.contains("Merry Christmas"));
    }

    #[test]
    fn parses_the_server_reply() {
        let v = serde_json::json!({
            "year": 2026, "today": "2026-12-06", "open": 6, "active": true, "lastDay": "2027-01-06",
            "resetAt": "2026-12-07T00:00:00.000Z", "needMinutes": 0, "coins": 410,
            "doors": [
                {"day": 1, "coins": 25, "item": null, "claimed": true, "openable": false},
                {"day": 6, "coins": 0, "item": {"id": "xmas_scarf", "slot": "face", "name": "Frost Scarf", "description": "d"},
                 "claimed": false, "openable": true}
            ],
            "claimed": {"day": 1, "coins": 25, "item": null}
        });
        let s: AdventState = rclient_net::parse(v).unwrap();
        assert_eq!(s.doors.len(), 2);
        assert_eq!(s.doors[1].item.as_ref().unwrap().name, "Frost Scarf");
        assert_eq!(s.claimed.as_ref().unwrap().coins, 25);
        assert_eq!(s.ready(), 1);
    }

    #[test]
    fn playtime_events_parse_without_a_server() {
        let v = serde_json::json!({
            "id": "holiday", "name": "Winter Holidays", "server": "", "goalHours": 500, "hours": 12.5,
            "players": 4, "online": 1, "myHours": 2.0, "active": true,
            "coinRewards": [{"hours": 1, "coins": 25, "claimed": true}],
            "rewards": [{"hours": 500, "id": "xmas_snowman", "slot": "pet", "name": "Frosty Friend", "description": "d", "unlocked": false}],
            "top": [], "startsAt": "2026-12-20T00:00:00.000Z", "endsAt": "2027-01-07T00:00:00.000Z"
        });
        let ev: CommunityEvent = rclient_net::parse(v).unwrap();
        assert_eq!(ev.id, "holiday");
        assert!(ev.server.is_empty());
        assert_eq!(ev.ends_at.as_deref(), Some("2027-01-07T00:00:00.000Z"));
    }
}
