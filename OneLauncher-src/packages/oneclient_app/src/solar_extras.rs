//! Solar: invites and play plans sent as Solar chat messages (the launcher shows them as cards with
//! buttons; in game they read as plain text), the plans you joined with their reminders, the FPS summary
//! after a game, and the server you are playing on right now. `tick` runs once a second from the event pump.

use std::collections::HashSet;
use std::path::PathBuf;
use std::sync::Mutex;
use std::time::Duration;

use chrono::{DateTime, Local, Utc};
use freya::prelude::spawn_in_window;
use serde::{Deserialize, Serialize};

use crate::hooks::Actions;
use crate::solar_social::join::JoinTarget;
use crate::state::{AppChannel, AppState};

type Station = freya::radio::RadioStation<AppState, AppChannel>;

const INVITE_TAG: &str = "[Solar invite] Join me on ";
const PLAN_TAG: &str = "[Solar plan] ";

// ---------------- chat messages ----------------

#[must_use]
pub fn invite_text(server: &str) -> String {
    format!("{INVITE_TAG}{server}")
}

/// The server of an invite message.
#[must_use]
pub fn parse_invite(text: &str) -> Option<String> {
    let server = text.trim().strip_prefix(INVITE_TAG)?.trim();
    (!server.is_empty() && !server.contains(' ')).then(|| server.to_string())
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct Plan {
    /// what you play: a server address or a few words ("Bedwars on Hypixel")
    pub place: String,
    pub at: DateTime<Utc>,
    /// who it was planned with (names)
    #[serde(default)]
    pub with: Vec<String>,
    #[serde(default)]
    pub reminded_soon: bool,
    #[serde(default)]
    pub reminded_start: bool,
}

impl Plan {
    /// The server to join, when the place is an address.
    #[must_use]
    pub fn server(&self) -> Option<String> {
        let p = self.place.trim();
        (p.contains('.') && !p.contains(' ')).then(|| p.to_string())
    }
}

/// "today 19:00", "tomorrow 20:30", "Fri 12 Dec 18:00".
#[must_use]
pub fn when_text(at: DateTime<Local>, now: DateTime<Local>) -> String {
    let days = (at.date_naive() - now.date_naive()).num_days();
    let clock = at.format("%H:%M");
    match days {
        0 => format!("today {clock}"),
        1 => format!("tomorrow {clock}"),
        _ => format!("{} {clock}", at.format("%a %-d %b")),
    }
}

/// "[Solar plan] mc.hypixel.net · today 19:00 · 2026-12-09T18:00:00Z"
#[must_use]
pub fn plan_text(place: &str, at: DateTime<Utc>, now: DateTime<Local>) -> String {
    format!("{PLAN_TAG}{place} · {} · {}", when_text(at.with_timezone(&Local), now), at.to_rfc3339_opts(chrono::SecondsFormat::Secs, true))
}

#[must_use]
pub fn parse_plan(text: &str) -> Option<Plan> {
    let rest = text.trim().strip_prefix(PLAN_TAG)?;
    let mut parts = rest.rsplitn(3, " · ");
    let at = DateTime::parse_from_rfc3339(parts.next()?.trim()).ok()?.with_timezone(&Utc);
    let _when = parts.next()?;
    let place = parts.next()?.trim().to_string();
    (!place.is_empty()).then(|| Plan { place, at, with: Vec::new(), reminded_soon: false, reminded_start: false })
}

/// Today (or tomorrow, when the time already passed) at "HH:MM".
#[must_use]
pub fn next_time(hhmm: &str, now: DateTime<Local>) -> Option<DateTime<Utc>> {
    let time = chrono::NaiveTime::parse_from_str(hhmm.trim(), "%H:%M").ok()?;
    let today = now.date_naive().and_time(time).and_local_timezone(Local).single()?;
    let at = if today > now { today } else { today + chrono::Days::new(1) };
    Some(at.with_timezone(&Utc))
}

// ---------------- plans you joined ----------------

fn plans_file() -> Option<PathBuf> {
    oneclient_common::paths::data_dir().ok().map(|d| d.join("solar-plans.json"))
}

#[must_use]
pub fn load_plans() -> Vec<Plan> {
    plans_file().and_then(|f| std::fs::read_to_string(f).ok()).and_then(|t| serde_json::from_str(&t).ok()).unwrap_or_default()
}

fn save_plans(plans: &[Plan]) {
    if let Some(f) = plans_file()
        && let Ok(text) = serde_json::to_string_pretty(plans)
    {
        let _ = std::fs::write(f, text);
    }
}

/// Keeps a plan (the same place and time only once).
pub fn remember_plan(plan: Plan) {
    let mut plans = load_plans();
    if let Some(p) = plans.iter_mut().find(|p| p.place == plan.place && p.at == plan.at) {
        for w in plan.with {
            if !p.with.contains(&w) {
                p.with.push(w);
            }
        }
    } else {
        plans.push(plan);
    }
    save_plans(&plans);
}

/// Plans still ahead (or started within the last hour), soonest first.
#[must_use]
pub fn upcoming(plans: &[Plan], now: DateTime<Utc>) -> Vec<Plan> {
    let mut out: Vec<Plan> = plans.iter().filter(|p| p.at > now - chrono::Duration::hours(1)).cloned().collect();
    out.sort_by_key(|p| p.at);
    out
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Reminder {
    Soon,
    Start,
}

/// Reminders due now: 10 minutes before and at the start, each once. Marks them in `plans`.
pub fn due_reminders(plans: &mut [Plan], now: DateTime<Utc>) -> Vec<(Plan, Reminder)> {
    let mut out = Vec::new();
    for p in plans.iter_mut() {
        let left = p.at - now;
        if !p.reminded_start && left <= chrono::Duration::zero() && left > -chrono::Duration::minutes(30) {
            p.reminded_start = true;
            p.reminded_soon = true;
            out.push((p.clone(), Reminder::Start));
        } else if !p.reminded_soon && left > chrono::Duration::zero() && left <= chrono::Duration::minutes(10) {
            p.reminded_soon = true;
            out.push((p.clone(), Reminder::Soon));
        }
    }
    out
}

fn remind(actions: &Actions, plan: &Plan, kind: Reminder) {
    let with = if plan.with.is_empty() { String::new() } else { format!(" with {}", plan.with.join(", ")) };
    let title = match kind {
        Reminder::Soon => format!("{}{with} starts in 10 minutes", plan.place),
        Reminder::Start => format!("Time to play: {}{with}", plan.place),
    };
    let mut notice = actions.notify(title).body("Your play plan.").icon(crate::components::IconType::Calendar);
    if let Some(server) = plan.server() {
        notice = notice.action(crate::notifications::NotificationAction {
            label: "Join".into(),
            kind: crate::notifications::NotificationActionKind::JoinFriend(JoinTarget { name: plan.place.clone(), server, version: None }),
        });
    }
    notice.send();
}

// ---------------- FPS after a game ----------------

/// "132 FPS on average, 1% low 60. 26 % more than last week."
#[must_use]
pub fn fps_summary(report: &oneclient_core::FpsReport) -> String {
    let base = format!("{} FPS on average, 1% low {}.", report.last.avg, report.last.low1);
    match report.change_percent() {
        Some(c) if c > 0 => format!("{base} {c} % more than last week."),
        Some(c) if c < 0 => format!("{base} {} % less than last week.", -c),
        Some(_) => format!("{base} The same as last week."),
        None => base,
    }
}

async fn game_dir_of(cluster_id: i64) -> Option<PathBuf> {
    let state = crate::launcher::state().ok()?;
    state.clusters.get(cluster_id).await.ok()?.game_dir().ok()
}

async fn notify_fps(actions: Actions, cluster_id: i64) {
    // the mod writes the summary while the game closes
    tokio::time::sleep(Duration::from_secs(3)).await;
    let Some(dir) = game_dir_of(cluster_id).await else { return };
    let visits = tokio::task::spawn_blocking(move || oneclient_core::fps_visits(&dir)).await.unwrap_or_default();
    let Some(report) = oneclient_core::fps_report(&visits) else { return };
    if Utc::now().timestamp_millis() - report.last.end > 5 * 60 * 1000 {
        return;
    }
    actions
        .notify("How the game ran")
        .body(fps_summary(&report))
        .icon(crate::components::IconType::LineChartUp01)
        .toast_only()
        .send();
}

// ---------------- the server you play on ----------------

/// The server the running game is connected to (from its log), if any.
pub async fn my_server(station: Station) -> Option<String> {
    let running: Vec<i64> = station.peek().game.running_clusters().collect();
    for id in running {
        let Some(dir) = game_dir_of(id).await else { continue };
        let log = tokio::task::spawn_blocking(move || std::fs::read_to_string(dir.join("logs").join("latest.log")).ok())
            .await
            .ok()
            .flatten();
        if let Some(server) = log.as_deref().and_then(oneclient_core::game::last_server_in_log) {
            return Some(server);
        }
    }
    None
}

/// Sends `text` to a friend (dashed or undashed uuid) in a direct message.
pub async fn send_dm(friend: &str, text: &str) -> Result<(), String> {
    let client = crate::solar_social::client().ok_or("Sign in to Solar chat first.")?;
    let player = crate::solar_social::parse_uuid(friend).ok_or("Unknown friend.")?;
    let dm = client.open_direct_message(player).await.map_err(|e| e.to_string())?;
    client.send_message(dm.id, text, uuid::Uuid::new_v4()).await.map(|_| ()).map_err(|e| e.to_string())
}

/// Invites a friend to the server you are playing on.
pub async fn invite_to_my_server(station: Station, friend: &str) -> Result<String, String> {
    let server = my_server(station).await.ok_or("Start a game and join a server first, then invite.")?;
    send_dm(friend, &invite_text(&server)).await?;
    Ok(server)
}

// ---------------- once a second ----------------

#[derive(Default)]
struct Ticker {
    running: HashSet<i64>,
    seconds: u32,
}

static TICKER: Mutex<Option<Ticker>> = Mutex::new(None);

pub fn tick(station: Station, actions: &Actions) {
    let now_running: HashSet<i64> = station.peek().game.running_clusters().collect();
    let (stopped, check_plans) = {
        let mut guard = TICKER.lock().unwrap_or_else(std::sync::PoisonError::into_inner);
        let t = guard.get_or_insert_with(Ticker::default);
        let stopped: Vec<i64> = t.running.difference(&now_running).copied().collect();
        t.running = now_running;
        t.seconds = t.seconds.wrapping_add(1);
        (stopped, t.seconds % 20 == 1)
    };
    for id in stopped {
        let actions = actions.clone();
        spawn_in_window(async move { notify_fps(actions, id).await });
    }
    if check_plans {
        let actions = actions.clone();
        spawn_in_window(async move {
            let due = tokio::task::spawn_blocking(|| {
                let mut plans = load_plans();
                let now = Utc::now();
                let due = due_reminders(&mut plans, now);
                let keep: Vec<Plan> = plans.into_iter().filter(|p| p.at > now - chrono::Duration::hours(2)).collect();
                save_plans(&keep);
                due
            })
            .await
            .unwrap_or_default();
            for (plan, kind) in due {
                remind(&actions, &plan, kind);
            }
        });
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn local(s: &str) -> DateTime<Local> {
        chrono::NaiveDateTime::parse_from_str(s, "%Y-%m-%d %H:%M").unwrap().and_local_timezone(Local).single().unwrap()
    }

    #[test]
    fn invites_go_both_ways() {
        let text = invite_text("mc.hypixel.net");
        assert_eq!(parse_invite(&text).as_deref(), Some("mc.hypixel.net"));
        assert_eq!(parse_invite("Join me on mc.hypixel.net"), None);
    }

    #[test]
    fn plans_go_both_ways() {
        let now = local("2026-12-09 15:00");
        let at = local("2026-12-09 19:00").with_timezone(&Utc);
        let text = plan_text("Bedwars · mc.hypixel.net", at, now);
        assert!(text.starts_with("[Solar plan] Bedwars · mc.hypixel.net · today 19:00 · "), "{text}");
        let plan = parse_plan(&text).unwrap();
        assert_eq!(plan.place, "Bedwars · mc.hypixel.net");
        assert_eq!(plan.at, at);
        assert_eq!(Plan { place: "mc.hypixel.net".into(), ..plan.clone() }.server().as_deref(), Some("mc.hypixel.net"));
        assert_eq!(plan.server(), None);
    }

    #[test]
    fn a_time_that_passed_means_tomorrow() {
        let now = local("2026-12-09 20:00");
        assert_eq!(next_time("21:30", now), Some(local("2026-12-09 21:30").with_timezone(&Utc)));
        assert_eq!(next_time("19:00", now), Some(local("2026-12-10 19:00").with_timezone(&Utc)));
        assert_eq!(next_time("25:00", now), None);
        assert_eq!(when_text(local("2026-12-10 19:00"), now), "tomorrow 19:00");
    }

    #[test]
    fn each_reminder_comes_once() {
        let at = local("2026-12-09 19:00").with_timezone(&Utc);
        let mut plans = vec![Plan { place: "x".into(), at, with: vec![], reminded_soon: false, reminded_start: false }];
        assert!(due_reminders(&mut plans, at - chrono::Duration::minutes(30)).is_empty());
        assert_eq!(due_reminders(&mut plans, at - chrono::Duration::minutes(9))[0].1, Reminder::Soon);
        assert!(due_reminders(&mut plans, at - chrono::Duration::minutes(5)).is_empty());
        assert_eq!(due_reminders(&mut plans, at + chrono::Duration::minutes(1))[0].1, Reminder::Start);
        assert!(due_reminders(&mut plans, at + chrono::Duration::minutes(2)).is_empty());
    }

    #[test]
    fn the_fps_summary_compares_with_last_week() {
        let last = oneclient_core::FpsVisit { start: 0, end: 0, avg: 132, low1: 60, min: 40, samples: 60, server: String::new() };
        let r = oneclient_core::FpsReport { last: last.clone(), week_avg: Some(105), week_low1: Some(42) };
        assert_eq!(fps_summary(&r), "132 FPS on average, 1% low 60. 26 % more than last week.");
        let r = oneclient_core::FpsReport { last, week_avg: None, week_low1: None };
        assert_eq!(fps_summary(&r), "132 FPS on average, 1% low 60.");
    }
}
