//! Solar: achievements from your playtime (hours, long sessions, day streaks, servers) and the
//! Winter Holidays event, shown as badges on the Playtime page. Worked out on the PC from the
//! launcher's own play history; nothing is sent anywhere.

use freya::prelude::*;
use oneclient_core::game::{PlaytimeStats, ServerStat};

use crate::components::{Icon, IconType};
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;

#[derive(Clone, Debug, PartialEq)]
pub struct Achievement {
    pub title: &'static str,
    pub description: String,
    pub icon: IconType,
    pub progress: i64,
    pub goal: i64,
}

impl Achievement {
    #[must_use]
    pub fn earned(&self) -> bool {
        self.progress >= self.goal
    }
}

const HOUR: i64 = 3600;

/// Every achievement with how far along you are. `event_hours`: your hours in the Winter Holidays event.
#[must_use]
pub fn achievements(p: &PlaytimeStats, servers: &[ServerStat], event_hours: f64) -> Vec<Achievement> {
    let hours = p.total_secs / HOUR;
    let named_servers = servers.iter().filter(|s| !s.is_ip).count() as i64;
    let night = p.per_hour[0..5].iter().sum::<i64>() / HOUR;
    let a = |title, description: String, icon, progress: i64, goal| Achievement { title, description, icon, progress: progress.min(goal), goal };
    vec![
        a("First steps", "Play for 1 hour.".into(), IconType::Play, hours, 1),
        a("Regular", "Play for 10 hours.".into(), IconType::Calendar, hours, 10),
        a("Dedicated", "Play for 50 hours.".into(), IconType::LineChartUp01, hours, 50),
        a("Veteran", "Play for 100 hours.".into(), IconType::Rocket02, hours, 100),
        a("Marathon", "Play 3 hours in one go.".into(), IconType::ClockRewind, p.longest_session_secs / HOUR, 3),
        a("On a roll", "Play 3 days in a row.".into(), IconType::CheckCircle, p.longest_streak as i64, 3),
        a("Unstoppable", "Play 7 days in a row.".into(), IconType::CheckCircle, p.longest_streak as i64, 7),
        a("Explorer", "Play on 5 different servers.".into(), IconType::Globe01, named_servers, 5),
        a("Night owl", "Play 1 hour between midnight and 5 am.".into(), IconType::Moon01, night, 1),
        a("Holiday spirit", "Play 5 hours in the Winter Holidays event.".into(), IconType::Users01, event_hours.floor() as i64, 5),
    ]
}

fn badge(a: &Achievement) -> Element {
    let earned = a.earned();
    rect()
        .vertical()
        .width(Size::px(168.))
        .padding(Gaps::new_all(12.))
        .spacing(6.)
        .corner_radius(rounded(12.))
        .background(colors::with_alpha(colors::card(), 235))
        .border(border_all_color(1., if earned { colors::brand() } else { colors::component_border() }))
        .opacity(if earned { 1. } else { 0.6 })
        .child(Icon::new(a.icon).size(22.).color(if earned { colors::brand() } else { colors::fg_secondary() }))
        .child(label().text(a.title).font_size(text_size(14.)).font_weight(FontWeight::BOLD).color(colors::fg_primary()))
        .child(label().text(a.description.clone()).font_size(text_size(11.)).color(colors::fg_secondary()))
        .child(
            label()
                .text(if earned { "Earned".to_string() } else { format!("{} / {}", a.progress, a.goal) })
                .font_size(text_size(11.))
                .font_weight(FontWeight::BOLD)
                .color(if earned { colors::brand() } else { colors::fg_secondary() }),
        )
        .into_element()
}

/// "ACHIEVEMENTS 4 / 10" and the badges, earned first.
pub fn achievements_section(list: &[Achievement]) -> Element {
    let earned = list.iter().filter(|a| a.earned()).count();
    let mut sorted: Vec<&Achievement> = list.iter().collect();
    sorted.sort_by_key(|a| !a.earned());
    let mut rows = rect().vertical().width(Size::fill()).spacing(10.);
    for chunk in sorted.chunks(5) {
        let mut row = rect().horizontal().spacing(10.);
        for a in chunk {
            row = row.child(badge(a));
        }
        rows = rows.child(row);
    }
    rect()
        .vertical()
        .width(Size::fill())
        .spacing(10.)
        .child(
            label()
                .text(format!("ACHIEVEMENTS  {earned} / {}", list.len()))
                .font_size(text_size(13.))
                .font_weight(FontWeight::BOLD)
                .color(colors::fg_secondary()),
        )
        .child(rows)
        .into_element()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn stats(total_h: i64, longest_h: i64, streak: usize) -> PlaytimeStats {
        let mut p = PlaytimeStats::from_spans(&[]);
        p.total_secs = total_h * HOUR;
        p.longest_session_secs = longest_h * HOUR;
        p.longest_streak = streak;
        p
    }

    fn earned(list: &[Achievement]) -> Vec<&'static str> {
        list.iter().filter(|a| a.earned()).map(|a| a.title).collect()
    }

    #[test]
    fn hours_streaks_and_sessions_earn_badges() {
        let list = achievements(&stats(12, 4, 3), &[], 0.);
        assert_eq!(earned(&list), ["First steps", "Regular", "Marathon", "On a roll"]);
        let dedicated = list.iter().find(|a| a.title == "Dedicated").unwrap();
        assert_eq!((dedicated.progress, dedicated.goal), (12, 50));
    }

    #[test]
    fn servers_and_the_event_count_too() {
        let server = |a: &str, ip| ServerStat { address: a.into(), port: None, joins: 1, total_secs: 60, last_played: None, is_ip: ip };
        let servers = [server("a.net", false), server("b.net", false), server("c.net", false), server("d.net", false), server("e.net", false), server("1.2.3.4", true)];
        let list = achievements(&stats(0, 0, 0), &servers, 5.5);
        assert_eq!(earned(&list), ["Explorer", "Holiday spirit"]);
    }
}
