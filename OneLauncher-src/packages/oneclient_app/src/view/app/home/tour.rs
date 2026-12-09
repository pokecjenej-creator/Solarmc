//! Solar: a four-step tour over Home the first time the launcher opens (PLAY, versions, friends,
//! cosmetics). "Skip" or the last step's button hides it for good.

use freya::prelude::*;

use crate::components::{Button, Icon, IconType};
use crate::hooks::{use_dispatch, use_settings_snapshot};
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;

pub(crate) const STEPS: [(IconType, &str, &str); 4] = [
    (
        IconType::Play,
        "Welcome to Solar Client",
        "PLAY starts the game. When you played on a server before, Rejoin under it takes you straight back.",
    ),
    (
        IconType::LayersThree01,
        "Your versions",
        "Pick the Minecraft version under PLAY. PvP, Balanced and Building switch the game's settings in one click.",
    ),
    (
        IconType::Users01,
        "Friends",
        "Friends who are online show on Home with Join. On the Friends page you chat, invite them to your server and plan games together.",
    ),
    (
        IconType::FaceSmile,
        "Cosmetics and more",
        "Capes, hats and more are in the Store and the Wardrobe. Ctrl+K jumps to any page or setting.",
    ),
];

pub(crate) fn tour_card(step: usize, on_back: impl FnMut(Event<PressEventData>) + 'static, on_next: impl FnMut(Event<PressEventData>) + 'static, on_skip: impl FnMut(Event<PressEventData>) + 'static) -> Element {
    let (icon, title, text) = STEPS[step.min(STEPS.len() - 1)];
    let last = step + 1 >= STEPS.len();
    let mut dots = rect().horizontal().spacing(6.);
    for i in 0..STEPS.len() {
        dots = dots.child(
            rect()
                .width(Size::px(if i == step { 18. } else { 7. }))
                .height(Size::px(7.))
                .corner_radius(rounded(4.))
                .background(if i == step { colors::brand() } else { colors::component_border() }),
        );
    }
    rect()
        .vertical()
        .width(Size::px(420.))
        .padding(Gaps::new_all(22.))
        .spacing(12.)
        .corner_radius(rounded(16.))
        .background(colors::card())
        .border(border_all_color(1., colors::brand()))
        .child(Icon::new(icon).size(28.).color(colors::brand()))
        .child(label().text(title).font_size(text_size(20.)).font_weight(FontWeight::BOLD).color(colors::fg_primary()))
        .child(label().text(text).font_size(text_size(13.)).line_height(1.4).color(colors::fg_secondary()))
        .child(
            rect()
                .horizontal()
                .width(Size::fill())
                .content(Content::Flex)
                .cross_align(Alignment::Center)
                .spacing(8.)
                .child(rect().width(Size::flex(1.)).child(dots))
                .maybe_child((!last).then(|| Button::new().ghost().small().text("Skip").on_press(on_skip).into_element()))
                .maybe_child((step > 0).then(|| Button::new().secondary().small().text("Back").on_press(on_back).into_element()))
                .child(Button::new().primary().small().text(if last { "Let's play" } else { "Next" }).on_press(on_next)),
        )
        .into_element()
}

#[derive(PartialEq)]
pub struct Tour;

impl Component for Tour {
    fn render(&self) -> impl IntoElement {
        let dispatch = use_dispatch();
        let seen = use_settings_snapshot().settings.seen_tour;
        let mut step = use_state(|| 0usize);
        if seen {
            return rect().into_element();
        }
        let (done, skip) = (dispatch.clone(), dispatch);
        rect()
            .position(Position::new_absolute().top(0.).left(0.))
            .width(Size::fill())
            .height(Size::fill())
            .background(Color::from_argb(150, 0, 0, 0))
            .main_align(Alignment::Center)
            .cross_align(Alignment::Center)
            .child(tour_card(
                *step.read(),
                move |_| {
                    let s = *step.peek();
                    step.set(s.saturating_sub(1));
                },
                move |_| {
                    let s = *step.peek();
                    if s + 1 >= STEPS.len() {
                        done.set_seen_tour();
                    } else {
                        step.set(s + 1);
                    }
                },
                move |_| skip.set_seen_tour(),
            ))
            .into_element()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn picture_app() -> impl IntoElement {
        crate::hooks::use_provide_station(crate::state::AppState::default);
        rect()
            .width(Size::fill())
            .height(Size::fill())
            .vertical()
            .spacing(14.)
            .padding(Gaps::new_all(14.))
            .background(colors::page())
            .child(super::super::new_release::release_card("26.4", None, |_| {}, |_| {}))
            .child(
                rect()
                    .horizontal()
                    .spacing(6.)
                    .child(super::super::presets::preset_chip(oneclient_core::Preset::Pvp, true, true))
                    .child(super::super::presets::preset_chip(oneclient_core::Preset::Balanced, false, true))
                    .child(super::super::presets::preset_chip(oneclient_core::Preset::Building, false, true)),
            )
            .child(tour_card(1, |_| {}, |_| {}, |_| {}))
    }

    /// `SOLAR_TOUR_PNG=out.png cargo test -p oneclient_app --lib tour_picture -- --ignored`
    #[test]
    #[ignore]
    fn tour_picture() {
        let path = std::env::var("SOLAR_TOUR_PNG").expect("SOLAR_TOUR_PNG");
        let mut test = freya_testing::prelude::launch_test(picture_app);
        test.poll(std::time::Duration::from_millis(16), std::time::Duration::from_millis(300));
        test.render_to_file(path);
    }

    #[test]
    fn every_step_says_something() {
        assert_eq!(STEPS.len(), 4);
        assert!(STEPS.iter().all(|(_, title, text)| !title.is_empty() && text.len() > 40));
    }
}
