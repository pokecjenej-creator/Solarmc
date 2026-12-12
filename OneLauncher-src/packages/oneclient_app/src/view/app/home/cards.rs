//! Solar: two small cards on Home: the running event with a countdown (Winter Holidays in season,
//! else Corrupted Universe) and this week's playtime with the server you played on most.

use std::time::Duration;

use chrono::{DateTime, NaiveDate, Utc};
use freya::prelude::*;
use freya::router::RouterContext;

use crate::components::{Button, Icon, IconType};
use crate::hooks::{try_global_analytics, use_global_analytics};
use crate::rclient_net::{self, CommunityEvent};
use crate::routes::Route;
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;

/// "3 d 4 h", "5 h 12 min", "8 min" until `target`; None once it passed.
#[must_use]
pub fn countdown(now: DateTime<Utc>, target: DateTime<Utc>) -> Option<String> {
    let secs = (target - now).num_seconds();
    if secs <= 0 {
        return None;
    }
    let (d, h, m) = (secs / 86_400, secs % 86_400 / 3600, secs % 3600 / 60);
    Some(if d > 0 {
        format!("{d} d {h} h")
    } else if h > 0 {
        format!("{h} h {m} min")
    } else {
        format!("{} min", m.max(1))
    })
}

/// "2 h 05 min", "45 min".
#[must_use]
pub fn hours_text(secs: i64) -> String {
    let (h, m) = (secs / 3600, secs % 3600 / 60);
    if h > 0 { format!("{h} h {m:02} min") } else { format!("{m} min") }
}

/// Seconds played in the 7 days up to `today` (dates are "YYYY-MM-DD").
#[must_use]
pub fn week_secs(daily: &[oneclient_core::game::DayPlaytime], today: NaiveDate) -> i64 {
    let from = today - chrono::Days::new(6);
    daily
        .iter()
        .filter_map(|d| NaiveDate::parse_from_str(&d.date, "%Y-%m-%d").ok().map(|day| (day, d.secs)))
        .filter(|(day, _)| *day >= from && *day <= today)
        .map(|(_, secs)| secs)
        .sum()
}

/// What the event card says now: (headline, countdown line), or None when it isn't on.
#[must_use]
pub fn event_lines(ev: &CommunityEvent, now: DateTime<Utc>) -> Option<(String, String)> {
    let parse = |s: &Option<String>| s.as_deref().and_then(|s| DateTime::parse_from_rfc3339(s).ok()).map(|d| d.with_timezone(&Utc));
    let (starts, ends) = (parse(&ev.starts_at), parse(&ev.ends_at));
    if let Some(start) = starts
        && let Some(left) = countdown(now, start)
    {
        return Some((ev.name.clone(), format!("Starts in {left}")));
    }
    if !ev.active {
        return None;
    }
    match ends {
        Some(end) => countdown(now, end).map(|left| (ev.name.clone(), format!("{left} left · {} playing now", ev.online))),
        None => Some((ev.name.clone(), format!("On now · {} playing", ev.online))),
    }
}

/// Seconds played on each of the 7 days up to `today`, oldest first (today last).
#[must_use]
pub fn week_days(daily: &[oneclient_core::game::DayPlaytime], today: NaiveDate) -> [i64; 7] {
    let mut out = [0; 7];
    for d in daily {
        if let Ok(day) = NaiveDate::parse_from_str(&d.date, "%Y-%m-%d") {
            let back = (today - day).num_days();
            if (0..7).contains(&back) {
                out[6 - back as usize] += d.secs;
            }
        }
    }
    out
}

/// "M", "T", "W"... for the 7 days up to `today`, oldest first.
#[must_use]
pub fn day_letters(today: NaiveDate) -> [&'static str; 7] {
    const L: [&str; 7] = ["M", "T", "W", "T", "F", "S", "S"];
    std::array::from_fn(|i| {
        let day = today - chrono::Days::new(6 - i as u64);
        L[chrono::Datelike::weekday(&day).num_days_from_monday() as usize]
    })
}

fn card() -> Rect {
    rect()
        .vertical()
        .width(Size::flex(1.))
        .padding(Gaps::new_all(18.))
        .spacing(6.)
        .corner_radius(rounded(16.))
        .background(
            LinearGradient::new()
                .angle(180.)
                .stop((colors::with_alpha(colors::card(), 240), 0.))
                .stop((colors::with_alpha(colors::page(), 240), 100.)),
        )
        .border(border_all_color(1., colors::component_border()))
}

/// The small "ICON  TITLE" line on top of a card; the icon sits in a tinted chip.
fn kicker(icon: IconType, text: &str, color: Color) -> Rect {
    rect()
        .horizontal()
        .cross_align(Alignment::Center)
        .spacing(8.)
        .child(
            rect()
                .center()
                .width(Size::px(24.))
                .height(Size::px(24.))
                .corner_radius(rounded(7.))
                .background(colors::with_alpha(color, 40))
                .child(Icon::new(icon).size(14.).color(color)),
        )
        .child(label().text(text.to_string()).font_size(text_size(11.)).font_weight(FontWeight::BOLD).color(color))
}

/// A pill with a short note ("+26 % vs last week"), tinted by what it means.
fn chip(text: String, color: Color) -> Rect {
    rect()
        .padding(Gaps::new(3., 9., 3., 9.))
        .corner_radius(rounded(999.))
        .background(colors::with_alpha(color, 36))
        .border(border_all_color(1., colors::with_alpha(color, 110)))
        .child(label().text(text).font_size(text_size(11.5)).font_weight(FontWeight::BOLD).color(color))
}

pub(crate) fn event_card(headline: String, line: String, my_hours: f64, page: Route) -> Element {
    // the same sunrise as the store's coin banner
    let cream = Color::from_rgb(255, 243, 196);
    rect()
        .vertical()
        .width(Size::flex(1.))
        .padding(Gaps::new_all(18.))
        .spacing(6.)
        .corner_radius(rounded(16.))
        .background(
            LinearGradient::new()
                .angle(120.)
                .stop((Color::from_rgb(58, 20, 46), 0.))
                .stop((Color::from_rgb(120, 40, 40), 55.))
                .stop((Color::from_rgb(255, 122, 26), 100.)),
        )
        .border(border_all_color(1., colors::with_alpha(colors::brand(), 150)))
        .shadow(Shadow::from((0., 8., 24., -8., Color::from_af32rgb(0.5, 255, 122, 26))))
        .child(kicker(IconType::Calendar, "EVENT", cream))
        .child(label().text(headline).font_size(text_size(18.)).font_weight(FontWeight::BOLD).color(Color::WHITE))
        .child(label().text(line).font_size(text_size(13.)).font_weight(FontWeight::BOLD).color(cream))
        .maybe_child((my_hours > 0.).then(|| {
            label()
                .text(format!("You played {my_hours:.1} h of it"))
                .font_size(text_size(12.))
                .color(Color::from_af32rgb(0.8, 255, 243, 196))
                .into_element()
        }))
        .child(
            rect().padding(Gaps::new(6., 0., 0., 0.)).child(
                Button::new().primary().small().text("Rewards").on_press(move |_| {
                    let _ = RouterContext::get().push(page.clone());
                }),
            ),
        )
        .into_element()
}

/// Seven bars, one a day, today's in the brand colour.
fn week_chart(days: [i64; 7], today: NaiveDate) -> Rect {
    const TALL: f32 = 44.;
    let max = days.iter().copied().max().unwrap_or(0).max(1) as f32;
    let letters = day_letters(today);
    let mut row = rect().horizontal().width(Size::fill()).content(Content::Flex).spacing(5.).padding(Gaps::new(4., 0., 2., 0.));
    for (i, secs) in days.iter().enumerate() {
        let today_bar = i == 6;
        let h = if *secs > 0 { (*secs as f32 / max * TALL).max(4.) } else { 3. };
        row = row.child(
            rect()
                .vertical()
                .width(Size::flex(1.))
                .cross_align(Alignment::Center)
                .spacing(4.)
                .child(
                    rect().width(Size::fill()).height(Size::px(TALL)).main_align(Alignment::End).child(
                        rect()
                            .width(Size::fill())
                            .height(Size::px(h))
                            .corner_radius(rounded(4.))
                            .background(if today_bar {
                                colors::brand()
                            } else if *secs > 0 {
                                colors::with_alpha(colors::brand(), 95)
                            } else {
                                colors::with_alpha(colors::fg_secondary(), 40)
                            }),
                    ),
                )
                .child(
                    label()
                        .text(letters[i])
                        .font_size(text_size(10.))
                        .font_weight(if today_bar { FontWeight::BOLD } else { FontWeight::NORMAL })
                        .color(if today_bar { colors::brand() } else { colors::fg_secondary() }),
                ),
        );
    }
    row
}

pub(crate) fn week_card(days: [i64; 7], today: NaiveDate, total: i64, top_server: Option<String>) -> Element {
    let week: i64 = days.iter().sum();
    card()
        .child(kicker(IconType::LineChartUp01, "THIS WEEK", colors::brand()))
        .child(label().text(hours_text(week)).font_size(text_size(22.)).font_weight(FontWeight::BOLD).color(colors::fg_primary()))
        .child(week_chart(days, today))
        .child(
            label()
                .text(match top_server {
                    Some(s) => format!("Most played on {s}"),
                    None => "Play on a server to see your favourite here".into(),
                })
                .font_size(text_size(12.))
                .color(colors::fg_secondary()),
        )
        .child(label().text(format!("{} in total", hours_text(total))).font_size(text_size(12.)).color(colors::fg_secondary()))
        .child(
            rect().padding(Gaps::new(6., 0., 0., 0.)).child(
                Button::new().secondary().small().text("Playtime").on_press(|_| {
                    let _ = RouterContext::get().push(Route::Stats {});
                }),
            ),
        )
        .into_element()
}

pub(crate) fn fps_card(report: &oneclient_core::FpsReport) -> Element {
    let (change, tone, note) = match report.change_percent() {
        Some(c) if c > 0 => (format!("+{c} %"), colors::success(), "than last week"),
        Some(c) if c < 0 => (format!("{c} %"), colors::danger(), "than last week"),
        Some(_) => ("same".into(), colors::fg_secondary(), "as last week"),
        None => ("new".into(), colors::fg_secondary(), "first game measured"),
    };
    let place = match report.last.server.as_str() {
        "" | "singleplayer" => "in singleplayer".to_string(),
        s => format!("on {s}"),
    };
    // how steady the game ran: the 1% low as a share of the average
    let steady = if report.last.avg > 0 { (report.last.low1 as f32 / report.last.avg as f32).clamp(0., 1.) } else { 0. };
    card()
        .child(kicker(IconType::Rocket02, "LAST GAME", colors::brand()))
        .child(
            rect()
                .horizontal()
                .cross_align(Alignment::Center)
                .spacing(10.)
                .child(label().text(format!("{} FPS", report.last.avg)).font_size(text_size(22.)).font_weight(FontWeight::BOLD).color(colors::fg_primary()))
                .child(chip(change, tone))
                .child(label().text(note).font_size(text_size(11.)).color(colors::fg_secondary())),
        )
        .child(
            rect()
                .vertical()
                .spacing(5.)
                .padding(Gaps::new(4., 0., 2., 0.))
                .child(
                    rect()
                        .horizontal()
                        .width(Size::fill())
                        .main_align(Alignment::SpaceBetween)
                        .child(label().text("Steadiness").font_size(text_size(11.)).color(colors::fg_secondary()))
                        .child(label().text(format!("1% low {}", report.last.low1)).font_size(text_size(11.)).font_weight(FontWeight::BOLD).color(colors::fg_primary())),
                )
                .child(
                    rect()
                        .width(Size::fill())
                        .height(Size::px(6.))
                        .corner_radius(rounded(999.))
                        .background(colors::with_alpha(colors::fg_secondary(), 40))
                        .child(
                            rect()
                                .width(Size::percent(steady * 100.))
                                .height(Size::fill())
                                .corner_radius(rounded(999.))
                                .background(LinearGradient::new().angle(90.).stop((colors::with_alpha(colors::brand(), 160), 0.)).stop((colors::brand(), 100.))),
                        ),
                ),
        )
        .child(label().text(format!("Played {place}")).font_size(text_size(12.)).color(colors::fg_secondary()))
        .into_element()
}

/// The event card, the week card and the last game's FPS side by side (any can be missing).
#[derive(PartialEq)]
pub struct HomeCards {
    pub game_dir: Option<std::path::PathBuf>,
    /// re-reads the FPS summary when a game ends
    pub running: bool,
}

impl Component for HomeCards {
    fn render(&self) -> impl IntoElement {
        let mut event = use_state(|| None::<CommunityEvent>);
        let mut tick = use_state(|| 0u32);
        let analytics = use_global_analytics();
        let mut fps = use_state(|| None::<oneclient_core::FpsReport>);
        let fps_key = (self.game_dir.clone(), self.running);
        use_side_effect_with_deps(&fps_key, move |(dir, _)| {
            let dir = dir.clone();
            spawn(async move {
                let report = match dir {
                    Some(d) => tokio::task::spawn_blocking(move || oneclient_core::fps_report(&oneclient_core::fps_visits(&d)))
                        .await
                        .ok()
                        .flatten(),
                    None => None,
                };
                fps.set(report);
            });
        });
        use_hook(move || {
            spawn(async move {
                let id = if crate::view::app::christmas_season() { "holiday" } else { "cu" };
                if let Ok(ev) = rclient_net::community_event_by_id(id).await {
                    event.set(Some(ev));
                }
            });
            // the countdown moves on every minute
            spawn(async move {
                loop {
                    tokio::time::sleep(Duration::from_secs(60)).await;
                    *tick.write() += 1;
                }
            });
        });
        let _ = *tick.read();

        let mut row = rect().horizontal().width(Size::fill()).content(Content::Flex).spacing(14.);
        let mut any = false;
        if let Some(ev) = event.read().as_ref()
            && let Some((headline, line)) = event_lines(ev, Utc::now())
        {
            let page = if ev.id == "holiday" { Route::Christmas {} } else { Route::CorruptedUniverse {} };
            row = row.child(event_card(headline, line, ev.my_hours, page));
            any = true;
        }
        if let Some(a) = try_global_analytics(&analytics)
            && a.playtime.total_secs > 0
        {
            let today = chrono::Local::now().date_naive();
            let top = a.servers.iter().filter(|s| !s.is_ip).max_by_key(|s| s.total_secs).map(|s| s.address.clone());
            row = row.child(week_card(week_days(&a.playtime.daily, today), today, a.playtime.total_secs, top));
            any = true;
        }
        if let Some(report) = fps.read().as_ref() {
            row = row.child(fps_card(report));
            any = true;
        }
        if any { row.into_element() } else { rect().into_element() }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn at(s: &str) -> DateTime<Utc> {
        DateTime::parse_from_rfc3339(s).unwrap().with_timezone(&Utc)
    }

    fn picture_app() -> impl IntoElement {
        crate::hooks::use_provide_station(crate::state::AppState::default);
        use super::super::pc_check::{PcIssue, issue_row};
        rect()
            .width(Size::fill())
            .height(Size::fill())
            .vertical()
            .spacing(14.)
            .padding(Gaps::new_all(16.))
            .background(colors::page())
            .child(issue_row(&PcIssue::RamTooLow(1024, 4096), |_| {}))
            .child(issue_row(&PcIssue::LowDisk(900), |_| {}))
            .child(
                rect()
                    .horizontal()
                    .width(Size::fill())
                    .content(Content::Flex)
                    .spacing(14.)
                    .child(event_card("Winter Holidays".into(), "Starts in 10 d 12 h".into(), 0., Route::Christmas {}))
                    .child(week_card([3600, 0, 5400, 1800, 7200, 0, 4800], NaiveDate::from_ymd_opt(2026, 12, 9).unwrap(), 300_000, Some("mc.hypixel.net".into()))),
            )
            .child(rect().horizontal().width(Size::fill()).content(Content::Flex).spacing(14.).child(fps_card(&oneclient_core::FpsReport {
                last: oneclient_core::FpsVisit { start: 0, end: 0, avg: 132, low1: 60, min: 41, samples: 900, server: "mc.hypixel.net".into() },
                week_avg: Some(105),
                week_low1: Some(42),
            })).child(rect().width(Size::flex(1.))))
    }

    /// `SOLAR_CARDS_PNG=out.png cargo test -p oneclient_app --lib home_cards_picture -- --ignored`
    #[test]
    #[ignore]
    fn home_cards_picture() {
        let path = std::env::var("SOLAR_CARDS_PNG").expect("SOLAR_CARDS_PNG");
        use freya_testing::prelude::*;
        let mut test = TestingRunner::new(picture_app as fn() -> _, Size2D::new(720., 600.), |_| {}, 1.0).0;
        test.poll(std::time::Duration::from_millis(16), std::time::Duration::from_millis(300));
        test.render_to_file(path);
    }

    #[test]
    fn countdowns_read_naturally() {
        let now = at("2026-12-09T12:00:00Z");
        assert_eq!(countdown(now, at("2026-12-12T16:30:00Z")).as_deref(), Some("3 d 4 h"));
        assert_eq!(countdown(now, at("2026-12-09T17:12:00Z")).as_deref(), Some("5 h 12 min"));
        assert_eq!(countdown(now, at("2026-12-09T12:00:20Z")).as_deref(), Some("1 min"));
        assert_eq!(countdown(now, at("2026-12-09T11:00:00Z")), None);
    }

    #[test]
    fn the_week_is_the_last_seven_days() {
        let d = |date: &str, secs| oneclient_core::game::DayPlaytime { date: date.into(), secs };
        let daily = [d("2026-12-02", 100), d("2026-12-03", 10), d("2026-12-09", 5), d("2026-12-10", 1000)];
        assert_eq!(week_secs(&daily, NaiveDate::from_ymd_opt(2026, 12, 9).unwrap()), 15);
        assert_eq!(hours_text(22_800), "6 h 20 min");
        assert_eq!(hours_text(300), "5 min");
    }

    #[test]
    fn the_week_chart_runs_oldest_day_first_to_today() {
        let d = |date: &str, secs| oneclient_core::game::DayPlaytime { date: date.into(), secs };
        let daily = [d("2026-12-01", 999), d("2026-12-03", 60), d("2026-12-06", 30), d("2026-12-09", 120), d("2026-12-10", 5)];
        assert_eq!(week_days(&daily, NaiveDate::from_ymd_opt(2026, 12, 9).unwrap()), [60, 0, 0, 30, 0, 0, 120]);
        assert_eq!(week_days(&[], NaiveDate::from_ymd_opt(2026, 12, 9).unwrap()), [0; 7]);
        // 9 Dec 2026 is a Wednesday
        assert_eq!(day_letters(NaiveDate::from_ymd_opt(2026, 12, 9).unwrap()), ["T", "F", "S", "S", "M", "T", "W"]);
    }

    fn ev(active: bool, starts: Option<&str>, ends: Option<&str>) -> CommunityEvent {
        serde_json::from_value(serde_json::json!({
            "id": "holiday", "name": "Winter Holidays", "goalHours": 1000, "hours": 10.0, "players": 5, "online": 3,
            "active": active, "rewards": [], "top": [], "startsAt": starts, "endsAt": ends
        }))
        .unwrap()
    }

    #[test]
    fn the_event_card_counts_to_the_start_then_to_the_end() {
        let now = at("2026-12-09T12:00:00Z");
        let soon = ev(false, Some("2026-12-20T00:00:00Z"), Some("2027-01-07T00:00:00Z"));
        assert_eq!(event_lines(&soon, now).unwrap().1, "Starts in 10 d 12 h");
        let on = ev(true, Some("2026-12-01T00:00:00Z"), Some("2026-12-10T00:00:00Z"));
        assert_eq!(event_lines(&on, now).unwrap().1, "12 h 0 min left · 3 playing now");
        let over = ev(true, Some("2026-12-01T00:00:00Z"), Some("2026-12-02T00:00:00Z"));
        assert_eq!(event_lines(&over, now), None);
        assert_eq!(event_lines(&ev(false, None, None), now), None);
    }
}
