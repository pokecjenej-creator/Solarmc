//! The PLAY button's light and the bar under it while the game is prepared and started: the real download (how much
//! is done, how much is left, speed and time left) when there is one, a smooth fill and a light running along it.

use freya::animation::{AnimNum, Ease, Function, OnCreation, OnFinish, use_animation, use_animation_transition};
use freya::prelude::*;
use oneclient_events::LaunchStage;

use crate::i18n::tf;
use crate::motion::use_animations_enabled;
use crate::notifications::InboxEntry;
use crate::theme::{colors, rounded, text_size};
use crate::utils::{format_durations, format_size};

pub(super) const BAR_W: f32 = 280.;

/// What the bar shows.
#[derive(Clone, Debug, PartialEq)]
pub(super) struct LaunchView {
    /// Of the whole launch, 0..1.
    pub fraction: f32,
    pub title: String,
    pub detail: Option<String>,
}

/// The download of the launch in progress: the newest loading notification with numbers.
fn download(inbox: &[InboxEntry]) -> Option<&InboxEntry> {
    inbox
        .iter()
        .filter(|e| e.is_loading && (e.progress.is_some_and(|(_, t)| t > 0) || e.tasks.iter().any(|t| t.total > 0)))
        .max_by_key(|e| e.created_at)
}

/// Done and total of a download: its overall progress, else its task rows added up.
fn amounts(entry: &InboxEntry) -> Option<(u64, u64)> {
    if let Some((done, total)) = entry.progress.filter(|(_, t)| *t > 0) {
        return Some((done.min(total), total));
    }
    let (done, total) = entry
        .tasks
        .iter()
        .filter(|t| t.total > 0)
        .fold((0, 0), |(d, t), task| (d + task.current.min(task.total), t + task.total));
    (total > 0).then_some((done, total))
}

/// "120 MB / 340 MB · 220 MB to go · 4.1 MB/s · 54 s left" for a byte download; "12 / 40" for counted steps.
/// No percent: the heading above already shows the whole launch's, and a second, different one would confuse.
fn detail(entry: &InboxEntry, done: u64, total: u64) -> String {
    match entry.transfer {
        Some(stats) => {
            let mut parts = vec![
                format!("{} / {}", format_size(done), format_size(total)),
                format!("{} to go", format_size(total - done)),
            ];
            if stats.speed_bps > 0. {
                parts.push(format!("{}/s", format_size(stats.speed_bps as u64)));
            }
            if let Some(secs) = stats.eta_secs {
                parts.push(tf("oneclient.components.notifications.time_left", &[&format_durations(secs as i64)]));
            }
            parts.join(" · ")
        }
        None => format!("{done} / {total}"),
    }
}

/// The bar for a launch: `None` when nothing is being started.
pub(super) fn launch_view(stage: Option<LaunchStage>, pending: bool, inbox: &[InboxEntry]) -> Option<LaunchView> {
    let numbers = download(inbox).and_then(|e| amounts(e).map(|(d, t)| (e, d, t)));
    let share = |from: f32, to: f32, fallback: f32| match numbers {
        Some((_, done, total)) => from + (to - from) * (done as f32 / total as f32),
        None => fallback,
    };
    let (fraction, title) = match stage {
        Some(LaunchStage::Checking) => (share(0.06, 0.22, 0.14), "Checking files"),
        Some(LaunchStage::Waiting) => (0.24, "Waiting for another game"),
        Some(LaunchStage::Downloading) => (share(0.24, 0.86, 0.5), "Downloading game files"),
        Some(LaunchStage::Launching) => (0.92, "Starting Minecraft"),
        _ if pending => (0.04, "Preparing"),
        _ => return None,
    };
    let detail = match stage {
        Some(LaunchStage::Checking | LaunchStage::Downloading) => numbers.map(|(e, d, t)| detail(e, d, t)),
        Some(LaunchStage::Launching) => Some("Almost there, the game window opens in a moment".to_string()),
        _ => None,
    };
    Some(LaunchView {
        fraction: fraction.clamp(0., 1.),
        title: title.to_string(),
        detail,
    })
}

#[derive(PartialEq)]
pub(super) struct LaunchBar {
    pub view: LaunchView,
}

impl Component for LaunchBar {
    fn render(&self) -> impl IntoElement {
        let animated = use_animations_enabled();
        // per mille, so small download steps still move the bar but equal values don't restart it
        let target = (self.view.fraction * 1000.).round() as u32;
        let fill = use_animation_transition(target, |from: u32, to: u32| {
            AnimNum::new(from as f32 / 1000., to as f32 / 1000.)
                .time(650)
                .ease(Ease::Out)
                .function(Function::Cubic)
        });
        let run = use_animation(|conf| {
            conf.on_creation(OnCreation::Run);
            conf.on_finish(OnFinish::restart());
            AnimNum::new(0., 1.).time(1500).ease(Ease::InOut).function(Function::Sine)
        });
        let appear = use_animation(|conf| {
            conf.on_creation(OnCreation::Run);
            AnimNum::new(0., 1.).time(320).ease(Ease::Out).function(Function::Cubic)
        });

        let filled = fill.get().value().clamp(0., 1.);
        let fill_px = (BAR_W * filled).max(10.);
        let band = 46.;
        let band_x = if animated { run.get().value() * (fill_px + band) - band } else { -band * 2. };
        let shown = appear.get().value();

        let bar = rect()
            .width(Size::px(BAR_W))
            .height(Size::px(10.))
            .corner_radius(rounded(5.))
            .background(colors::with_alpha(colors::fg_primary(), 34))
            .child(
                rect()
                    .width(Size::px(fill_px))
                    .height(Size::fill())
                    .corner_radius(rounded(5.))
                    .overflow(Overflow::Clip)
                    .background(colors::brand())
                    .child(
                        rect()
                            .position(Position::new_absolute().left(band_x).top(0.))
                            .width(Size::px(band))
                            .height(Size::fill())
                            .corner_radius(rounded(5.))
                            .background(Color::WHITE.with_a(90))
                            .interactive(false),
                    ),
            );

        let heading = rect()
            .horizontal()
            .width(Size::fill())
            .content(Content::Flex)
            .main_align(Alignment::SpaceBetween)
            .child(
                label()
                    .text(format!("{}...", self.view.title))
                    .font_size(text_size(13.))
                    .font_weight(FontWeight::BOLD)
                    .color(colors::on_art()),
            )
            .child(
                label()
                    .text(format!("{} %", (filled * 100.).round() as u32))
                    .font_size(text_size(13.))
                    .font_weight(FontWeight::BOLD)
                    .color(colors::brand()),
            );

        rect()
            .vertical()
            .width(Size::px(BAR_W))
            .spacing(6.)
            .opacity(shown)
            .margin(Gaps::new((1. - shown) * 6., 0., 0., 0.))
            .child(heading)
            .child(bar)
            .maybe_child(self.view.detail.clone().map(|detail| {
                label()
                    .text(detail)
                    .width(Size::fill())
                    .text_align(TextAlign::Center)
                    .max_lines(2)
                    .font_size(text_size(12.))
                    .color(colors::on_art_secondary())
                    .into_element()
            }))
            .into_element()
    }
}

/// Wraps PLAY: a light sweeps across it now and then, and while the game starts it glows and pulses.
#[derive(PartialEq)]
pub(super) struct PlayHalo {
    pub busy: bool,
    pub shine: bool,
    pub width: f32,
    pub height: f32,
    pub child: Element,
}

impl Component for PlayHalo {
    fn render(&self) -> impl IntoElement {
        let animated = use_animations_enabled();
        let sweep = use_animation(|conf| {
            conf.on_creation(OnCreation::Run);
            conf.on_finish(OnFinish::restart());
            AnimNum::new(0., 1.).time(3600).function(Function::Linear)
        });
        let pulse = use_animation(|conf| {
            conf.on_creation(OnCreation::Run);
            conf.on_finish(OnFinish::reverse());
            AnimNum::new(0., 1.).time(900).ease(Ease::InOut).function(Function::Sine)
        });
        let busy_in = use_animation_transition(self.busy, |_, busy: bool| {
            if busy { AnimNum::new(0., 1.) } else { AnimNum::new(1., 0.) }
                .time(380)
                .ease(Ease::Out)
                .function(Function::Cubic)
        });

        let (w, h) = (self.width, self.height);
        let glow = busy_in.get().value().clamp(0., 1.);
        let breath = if animated { pulse.get().value() } else { 0.5 };
        let spread = 4. + 6. * breath * glow;

        // the sweep crosses in the first third of its loop and rests the rest (faster and constant while busy)
        let t = sweep.get().value();
        let p = if self.busy { (t * 3.) % 1. } else { t * 3. };
        let band = 70.;
        let show_shine = animated && (self.shine || self.busy) && p < 1.;
        let shine_x = -band + (w + 2. * band) * p;

        let mut stack = rect().width(Size::px(w)).height(Size::px(h));
        if glow > 0.01 {
            stack = stack.child(
                rect()
                    .position(Position::new_absolute().left(-spread).top(-spread))
                    .width(Size::px(w + 2. * spread))
                    .height(Size::px(h + 2. * spread))
                    .corner_radius(rounded(10. + spread))
                    .background(colors::brand().with_a((glow * (50. + 60. * breath)).round() as u8))
                    .interactive(false),
            );
        }
        stack = stack.child(self.child.clone());
        if show_shine {
            stack = stack.child(
                rect()
                    .position(Position::new_absolute().left(0.).top(0.))
                    .width(Size::px(w))
                    .height(Size::px(h))
                    .corner_radius(rounded(10.))
                    .overflow(Overflow::Clip)
                    .interactive(false)
                    .child(
                        rect()
                            .position(Position::new_absolute().left(shine_x).top(0.))
                            .width(Size::px(band))
                            .height(Size::fill())
                            .background(Color::WHITE.with_a(if self.busy { 46 } else { 34 }))
                            .interactive(false),
                    ),
            );
        }
        stack.into_element()
    }
}

#[cfg(test)]
mod tests {
    use std::time::{Duration, Instant};

    use super::*;
    use oneclient_events::Level;

    use crate::notifications::TaskView;
    use crate::transfer::TransferStats;

    fn entry(progress: Option<(u64, u64)>, transfer: Option<TransferStats>, age: u64) -> InboxEntry {
        InboxEntry {
            level: Level::Info,
            id: age,
            title: "Downloading".into(),
            body: String::new(),
            icon: None,
            progress,
            is_loading: true,
            read: false,
            created_at: Instant::now() - Duration::from_secs(100 - age),
            actions: Vec::new(),
            tasks: Vec::new(),
            transfer,
            toast_only: false,
        }
    }

    const MB: u64 = 1024 * 1024;

    fn picture_app() -> impl IntoElement {
        crate::hooks::use_provide_station(crate::state::AppState::default);
        let play = crate::components::Button::new()
            .primary()
            .large()
            .width(Size::px(280.))
            .height(Size::px(64.))
            .font_size(text_size(26.))
            .font_weight(FontWeight::BOLD)
            .text("STARTING...")
            .into_element();
        rect()
            .width(Size::fill())
            .height(Size::fill())
            .center()
            .spacing(18.)
            .background(colors::page())
            .child(PlayHalo { busy: true, shine: true, width: 280., height: 64., child: play })
            .child(LaunchBar {
                view: LaunchView {
                    fraction: 0.46,
                    title: "Downloading game files".into(),
                    detail: Some("120 MB / 340 MB · 220 MB to go · 4 MB/s · 54 s left".into()),
                },
            })
    }

    /// Writes PLAY while the game starts, with the bar under it, to $SOLAR_PLAY_PNG:
    /// `SOLAR_PLAY_PNG=out.png cargo test -p oneclient_app --lib launch_bar_picture -- --ignored`
    #[test]
    #[ignore]
    fn launch_bar_picture() {
        let path = std::env::var("SOLAR_PLAY_PNG").expect("SOLAR_PLAY_PNG");
        let mut test = freya_testing::prelude::launch_test(picture_app);
        test.poll(Duration::from_millis(16), Duration::from_millis(1250));
        test.render_to_file(path);
    }

    #[test]
    fn nothing_is_shown_when_no_game_is_starting() {
        assert_eq!(launch_view(None, false, &[]), None);
        assert_eq!(launch_view(Some(LaunchStage::Running), false, &[]), None);
    }

    #[test]
    fn a_download_shows_how_much_is_done_and_left() {
        let stats = TransferStats { speed_bps: 4. * MB as f64, eta_secs: Some(30) };
        let inbox = [entry(Some((120 * MB, 340 * MB)), Some(stats), 5)];
        let view = launch_view(Some(LaunchStage::Downloading), false, &inbox).unwrap();
        let expected = 0.24 + 0.62 * (120. / 340.);
        assert!((view.fraction - expected).abs() < 1e-4, "{}", view.fraction);
        let detail = view.detail.unwrap();
        assert!(!detail.contains('%'), "the heading already shows the percent: {detail}");
        assert!(detail.starts_with(&format_size(120 * MB)), "{detail}");
        assert!(detail.contains(&format_size(220 * MB)), "{detail}");
        assert!(detail.contains("/s"), "{detail}");
    }

    #[test]
    fn the_newest_download_wins_and_tasks_add_up_without_an_overall_count() {
        let old = entry(Some((1, 2)), None, 1);
        let mut new = entry(None, None, 9);
        new.tasks = vec![
            TaskView { label: "Libraries".into(), phase: "", current: 3, total: 10, done_count: 0, total_count: 0 },
            TaskView { label: "Assets".into(), phase: "", current: 1, total: 10, done_count: 0, total_count: 0 },
        ];
        let view = launch_view(Some(LaunchStage::Downloading), false, &[old, new]).unwrap();
        assert_eq!(view.detail.as_deref(), Some("4 / 20"));
    }

    #[test]
    fn stages_without_numbers_still_move_forwards() {
        let order = [
            launch_view(None, true, &[]),
            launch_view(Some(LaunchStage::Checking), false, &[]),
            launch_view(Some(LaunchStage::Waiting), false, &[]),
            launch_view(Some(LaunchStage::Downloading), false, &[]),
            launch_view(Some(LaunchStage::Launching), false, &[]),
        ];
        let fractions: Vec<f32> = order.iter().map(|v| v.as_ref().unwrap().fraction).collect();
        assert!(fractions.windows(2).all(|w| w[0] < w[1]), "{fractions:?}");
    }
}
