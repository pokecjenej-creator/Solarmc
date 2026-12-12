//! Solar: after the launcher updates, Home shows a small "What's new" card with the first lines of
//! this version's changelog. "Got it" or opening the full changelog hides it until the next update.

use freya::prelude::*;
use freya::router::RouterContext;

use crate::components::{Button, Icon, IconType};
use crate::hooks::{changelog_entries, use_changelog, use_dispatch, use_settings_snapshot};
use crate::routes::Route;
use crate::theme::{colors, rounded, text_size};

const SHOWN_LINES: usize = 4;
const CARD_WIDTH: f32 = 340.;

/// The changelog's bullet lines without their markdown, at most `max`, and how many more there are.
pub(crate) fn whats_new_lines(body: &str, max: usize) -> (Vec<String>, usize) {
    let bullets: Vec<String> = body
        .lines()
        .filter_map(|l| l.trim().strip_prefix("- ").or_else(|| l.trim().strip_prefix("* ")))
        .map(|l| l.replace("**", "").replace('`', "").trim().to_string())
        .filter(|l| !l.is_empty())
        .collect();
    let more = bullets.len().saturating_sub(max);
    (bullets.into_iter().take(max).collect(), more)
}

/// Whether the card shows: this version has notes and they were not read or dismissed yet.
pub(crate) fn shows_whats_new(installed: &str, seen: Option<&str>, has_notes: bool) -> bool {
    has_notes && seen != Some(installed)
}

#[derive(PartialEq)]
pub struct WhatsNewCard;

impl Component for WhatsNewCard {
    fn render(&self) -> impl IntoElement {
        let query = use_changelog();
        let dispatch = use_dispatch();
        let seen = use_settings_snapshot().settings.seen_changelog_version.clone();
        let mut hidden = use_state(|| false);
        let installed = env!("CARGO_PKG_VERSION");

        let entry = changelog_entries(&query)
            .unwrap_or_default()
            .into_iter()
            .find(|e| e.version == installed);
        let Some(entry) = entry else {
            return rect().into_element();
        };
        let (lines, more) = whats_new_lines(&entry.body, SHOWN_LINES);
        if *hidden.read() || !shows_whats_new(installed, seen.as_deref(), !lines.is_empty()) {
            return rect().into_element();
        }

        let got_it = {
            let dispatch = dispatch.clone();
            move |_| {
                hidden.set(true);
                dispatch.set_seen_changelog_version(installed);
            }
        };
        let open_all = move |_| {
            hidden.set(true);
            dispatch.set_seen_changelog_version(installed);
            let _ = RouterContext::get().push(Route::SettingsChangelog {});
        };

        rect()
            .position(Position::new_absolute().right(24.).bottom(24.))
            .child(whats_new_panel(installed, &lines, more, got_it, open_all))
            .into_element()
    }
}

fn whats_new_panel(
    version: &str,
    lines: &[String],
    more: usize,
    got_it: impl FnMut(Event<PressEventData>) + 'static,
    open_all: impl FnMut(Event<PressEventData>) + 'static,
) -> Rect {
    let mut list = rect().vertical().width(Size::fill()).spacing(6.);
    for line in lines {
        list = list.child(
            rect()
                .horizontal()
                .width(Size::fill())
                .spacing(8.)
                .child(rect().margin(Gaps::new(6., 0., 0., 0.)).width(Size::px(5.)).height(Size::px(5.)).corner_radius(rounded(3.)).background(colors::brand()))
                .child(
                    label()
                        .width(Size::flex(1.))
                        .text(line.clone())
                        .max_lines(2)
                        .font_size(text_size(12.))
                        .color(colors::fg_primary()),
                ),
        );
    }
    if more > 0 {
        list = list.child(
            label()
                .text(format!("+ {more} more"))
                .font_size(text_size(11.))
                .color(colors::fg_secondary()),
        );
    }

    rect()
        .vertical()
        .width(Size::px(CARD_WIDTH))
        .spacing(12.)
        .padding(Gaps::new_all(16.))
        .child(release_art(version))
        .corner_radius(rounded(16.))
        .background(colors::page_elevated().with_a(235))
        .backdrop_blur(14.)
        .border(Border::new().fill(colors::brand().with_a(90)).width(1.).alignment(BorderAlignment::Inner))
        .shadow(Shadow::from((0., 14., 40., 0., Color::BLACK.with_a(110))))
        .child(
            rect()
                .horizontal()
                .cross_align(Alignment::Center)
                .spacing(10.)
                .child(Icon::new(IconType::Announcement01).size(20.).color(colors::brand()))
                .child(
                    rect()
                        .vertical()
                        .child(
                            label()
                                .text("What's new")
                                .font_size(text_size(16.))
                                .font_weight(FontWeight::BOLD)
                                .color(colors::fg_primary()),
                        )
                        .child(
                            label()
                                .text(format!("Solar Client {version}"))
                                .font_size(text_size(11.))
                                .color(colors::fg_secondary()),
                        ),
                ),
        )
        .child(list)
        .child(
            rect()
                .horizontal()
                .spacing(8.)
                .child(Button::new().primary().small().text("Got it").on_press(got_it))
                .child(Button::new().secondary().small().text("All changes").on_press(open_all)),
        )
}

const ART_HEIGHT: f32 = 118.;
const SEA_HEIGHT: f32 = 30.;

/// The picture on top of the card: a Solar sunrise over the sea with the new version in big letters.
/// Drawn from shapes (no image download), so it is there offline and on the first start after an update.
fn release_art(version: &str) -> Rect {
    let sun = (255, 196, 0);
    let width = CARD_WIDTH - 32.;
    // light on the water under the sun: lines that get shorter towards the bottom
    let mut sea = rect().vertical().spacing(4.).cross_align(Alignment::Center).position(Position::new_absolute().right(26.).bottom(5.));
    for (i, w) in [120., 100., 78., 56., 34.].into_iter().enumerate() {
        sea = sea.child(
            rect()
                .width(Size::px(w))
                .height(Size::px(3.))
                .corner_radius(rounded(2.))
                .background(Color::from_af32rgb(0.95 - i as f32 * 0.13, 255, 150 + i as u8 * 10, 30)),
        );
    }
    let mut art = rect()
        .width(Size::px(width))
        .height(Size::px(ART_HEIGHT))
        .corner_radius(rounded(12.))
        .overflow(Overflow::Clip)
        .background(
            LinearGradient::new()
                .angle(0.)
                .stop((Color::from_rgb(22, 10, 30), 0.))
                .stop((Color::from_rgb(70, 22, 52), 55.))
                .stop((Color::from_rgb(190, 72, 30), 82.))
                .stop((Color::from_rgb(255, 128, 26), 100.)),
        );
    // a few stars still out
    for (x, y, s) in [(18., 14., 2.), (64., 26., 2.), (112., 10., 3.), (150., 34., 2.), (206., 16., 2.), (250., 30., 2.)] {
        art = art.child(
            rect()
                .position(Position::new_absolute().left(x).top(y))
                .width(Size::px(s))
                .height(Size::px(s))
                .background(Color::from_af32rgb(0.7, 255, 243, 196)),
        );
    }
    art
        // the sun's glow and the sun, half under the horizon (the sky clips it at the waterline)
        .child(
            rect()
                .position(Position::new_absolute().left(0.).top(0.))
                .width(Size::px(width))
                .height(Size::px(ART_HEIGHT - SEA_HEIGHT))
                .overflow(Overflow::Clip)
                .child(
                    rect()
                        .position(Position::new_absolute().right(-4.).top(ART_HEIGHT - SEA_HEIGHT - 90.))
                        .width(Size::px(180.))
                        .height(Size::px(180.))
                        .corner_radius(rounded(90.))
                        .background(Color::from_af32rgb(0.16, 255, 170, 40)),
                )
                .child(
                    rect()
                        .position(Position::new_absolute().right(26.).top(ART_HEIGHT - SEA_HEIGHT - 60.))
                        .width(Size::px(120.))
                        .height(Size::px(120.))
                        .corner_radius(rounded(60.))
                        .background(Color::from_rgb(sun.0, sun.1, sun.2))
                        .shadow(Shadow::from((0., 0., 40., 6., Color::from_af32rgb(0.6, 255, 140, 20))))
                        .center()
                        .child(
                            rect()
                                .width(Size::px(74.))
                                .height(Size::px(74.))
                                .corner_radius(rounded(37.))
                                .background(Color::from_rgb(255, 226, 120)),
                        ),
                ),
        )
        // the horizon: dark sea under the sun
        .child(
            rect()
                .position(Position::new_absolute().left(0.).bottom(0.))
                .width(Size::px(width))
                .height(Size::px(SEA_HEIGHT))
                .background(Color::from_af32rgb(0.92, 26, 15, 28)),
        )
        .child(sea)
        .child(
            rect()
                .position(Position::new_absolute().left(16.).bottom(12.))
                .vertical()
                .child(
                    label()
                        .text("UPDATED TO")
                        .font_size(text_size(10.))
                        .font_weight(FontWeight::BOLD)
                        .color(Color::from_af32rgb(0.8, 255, 243, 196)),
                )
                .child(
                    label()
                        .text(version.to_string())
                        .font_size(text_size(34.))
                        .font_weight(FontWeight::BOLD)
                        .color(Color::from_rgb(sun.0, sun.1, sun.2))
                        .text_shadow(TextShadow::new(Color::from_af32rgb(0.7, 20, 8, 20), (0., 2.), 10.)),
                ),
        )
}

#[cfg(test)]
mod tests {
    use super::*;

    const BODY: &str = "*2026-12-08*\n\n### New\n- Smooth chat.\n- **Gliding** hotbar.\n- Menu transitions.\n\n### Fixed\n- Sun opens Solar.\n- Old names gone.\n";

    #[test]
    fn bullets_lose_their_markdown_and_count_the_rest() {
        let (lines, more) = whats_new_lines(BODY, 4);
        assert_eq!(lines, ["Smooth chat.", "Gliding hotbar.", "Menu transitions.", "Sun opens Solar."]);
        assert_eq!(more, 1);
    }

    #[test]
    fn shows_once_per_version() {
        assert!(shows_whats_new("1.0.44", Some("1.0.43"), true));
        assert!(shows_whats_new("1.0.44", None, true));
        assert!(!shows_whats_new("1.0.44", Some("1.0.44"), true));
        assert!(!shows_whats_new("1.0.44", Some("1.0.43"), false));
    }

    fn picture_app() -> impl IntoElement {
        crate::hooks::use_provide_station(crate::state::AppState::default);
        let (lines, more) = whats_new_lines(BODY, 4);
        rect()
            .width(Size::fill())
            .height(Size::fill())
            .center()
            .background(colors::page())
            .child(whats_new_panel("1.0.44", &lines, more, |_| {}, |_| {}))
    }

    /// Writes the card to $SOLAR_NEW_PNG:
    /// `SOLAR_NEW_PNG=out.png cargo test -p oneclient_app --lib whats_new_picture -- --ignored`
    #[test]
    #[ignore]
    fn whats_new_picture() {
        let path = std::env::var("SOLAR_NEW_PNG").expect("SOLAR_NEW_PNG");
        let mut test = freya_testing::prelude::launch_test(picture_app);
        test.poll(std::time::Duration::from_millis(16), std::time::Duration::from_millis(300));
        test.render_to_file(path);
    }
}
