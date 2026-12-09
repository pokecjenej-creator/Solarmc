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
