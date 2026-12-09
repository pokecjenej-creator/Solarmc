mod accounts;
mod appearance;

mod apis;
mod changelog;
mod developer;
mod java;
mod language;
mod launcher;
mod minecraft;
mod storage;
mod theme_editor;

use freya::prelude::*;

pub use accounts::SettingsAccounts;
pub use apis::SettingsApis;
pub use appearance::SettingsAppearance;
pub(crate) use appearance::theme_cards;
pub use changelog::SettingsChangelog;
pub use developer::SettingsDeveloper;
pub use java::SettingsJava;
pub use language::SettingsLanguage;
pub use launcher::SettingsLauncher;
pub use minecraft::SettingsMinecraft;
pub use storage::SettingsStorage;
pub use theme_editor::SettingsThemeEditor;

use crate::{
    components::{Button, Icon, IconType},
    i18n::t,
    theme::{colors, rounded, text_size},
    ui::border_all_color,
};

pub fn settings_page() -> Rect {
    rect().vertical().width(Size::fill()).spacing(4.)
}

pub fn section_header(text: &'static str) -> impl IntoElement {
    // a short sunrise bar before the name, like the store's accents
    rect()
        .horizontal()
        .cross_align(Alignment::Center)
        .spacing(8.)
        .padding(Gaps::new(18., 0., 8., 2.))
        .child(
            rect()
                .width(Size::px(3.))
                .height(Size::px(14.))
                .corner_radius(rounded(2.))
                .background(LinearGradient::new().angle(180.).stop((colors::brand(), 0.)).stop((Color::from_rgb(255, 122, 26), 100.))),
        )
        .child(
            label()
                .text(text)
                .font_size(text_size(13.))
                .font_weight(FontWeight::BOLD)
                .color(colors::fg_primary()),
        )
        .into_element()
}

pub fn settings_row(
    icon: IconType,
    title: &'static str,
    description: impl Into<String>,
    trailing: impl IntoElement,
) -> impl IntoElement {
    settings_row_inner(icon, title, description, trailing, RowTone::Normal)
}

pub fn settings_row_disabled(
    icon: IconType,
    title: &'static str,
    description: impl Into<String>,
    trailing: impl IntoElement,
) -> impl IntoElement {
    settings_row_inner(icon, title, description, trailing, RowTone::Disabled)
}

/// For destructive actions, tinted red like the other danger notices
pub fn settings_row_danger(
    icon: IconType,
    title: &'static str,
    description: impl Into<String>,
    trailing: impl IntoElement,
) -> impl IntoElement {
    settings_row_inner(icon, title, description, trailing, RowTone::Danger)
}

#[derive(Clone, Copy, PartialEq)]
enum RowTone {
    Normal,
    Disabled,
    Danger,
}

fn settings_row_inner(
    icon: IconType,
    title: &'static str,
    description: impl Into<String>,
    trailing: impl IntoElement,
    tone: RowTone,
) -> impl IntoElement {
    let description = description.into();
    let danger = tone == RowTone::Danger;
    rect()
        .maybe(tone == RowTone::Disabled, |el| el.opacity(0.4))
        .horizontal()
        .width(Size::fill())
        .content(Content::Flex)
        .cross_align(Alignment::Center)
        .spacing(16.)
        .padding(Gaps::new_symmetric(12., 16.))
        .corner_radius(rounded(14.))
        .background(if danger {
            LinearGradient::new().angle(180.).stop((colors::danger().with_a(30), 0.)).stop((colors::danger().with_a(16), 100.))
        } else {
            LinearGradient::new()
                .angle(180.)
                .stop((colors::page_elevated(), 0.))
                .stop((colors::with_alpha(colors::page_elevated(), 200), 100.))
        })
        .border(border_all_color(1., if danger { colors::danger().with_a(128) } else { colors::component_border() }))
        .child({
            // the icon sits in a tinted chip
            let tint = if danger { colors::danger() } else { colors::brand() };
            rect()
                .center()
                .width(Size::px(34.))
                .height(Size::px(34.))
                .corner_radius(rounded(10.))
                .background(colors::with_alpha(tint, 34))
                .child(Icon::new(icon).size(18.).color(tint))
        })
        .child(
            rect()
                .vertical()
                .width(Size::flex(1.0))
                .spacing(2.)
                .child(
                    label()
                        .text(title)
                        .font_size(text_size(16.))
                        .font_weight(FontWeight::MEDIUM)
                        .color(colors::fg_primary()),
                )
                .child(
                    label()
                        .text(description)
                        .font_size(text_size(12.))
                        .color(colors::fg_secondary()),
                ),
        )
        .child(trailing)
        .into_element()
}

#[derive(PartialEq)]
struct ResetButton<T: Clone + PartialEq + 'static> {
    values: Vec<(State<T>, T)>,
}

impl<T: Clone + PartialEq + 'static> Component for ResetButton<T> {
    fn render(&self) -> impl IntoElement {
        let at_default = self
            .values
            .iter()
            .all(|(value, default)| *value.read() == *default);

        let values = self.values.clone();

        Button::new()
            .ghost()
            .icon()
            .disabled(at_default)
            .alt(if at_default {
                t("oneclient.settings.reset.at_default")
            } else {
                t("oneclient.settings.reset.to_default")
            })
            .on_press(move |_| {
                for (value, default) in &values {
                    let mut value = *value;
                    value.set(default.clone());
                }
            })
            .child(
                Icon::new(IconType::RefreshCcw02)
                    .size(14.)
                    .color(colors::fg_secondary()),
            )
    }
}

pub fn resettable<T: Clone + PartialEq + 'static>(
    control: impl IntoElement,
    value: State<T>,
    default: T,
) -> impl IntoElement {
    resettable_all(control, vec![(value, default)])
}

pub fn resettable_all<T: Clone + PartialEq + 'static>(
    control: impl IntoElement,
    values: Vec<(State<T>, T)>,
) -> impl IntoElement {
    rect()
        .horizontal()
        .cross_align(Alignment::Center)
        .spacing(8.)
        .child(control)
        .child(ResetButton { values })
        .into_element()
}

#[cfg(test)]
mod shot {
    use super::*;

    fn app() -> impl IntoElement {
        crate::hooks::use_provide_station(crate::state::AppState::default);
        settings_page()
            .padding(Gaps::new_all(28.))
            .background(colors::page())
            .height(Size::fill())
            .child(section_header("Game"))
            .child(settings_row(IconType::Rocket02, "Memory", "How much RAM the game may use", Button::new().secondary().small().text("4096 MB")))
            .child(settings_row(IconType::Maximize01, "Start in fullscreen", "Open the game window fullscreen", Button::new().primary().small().text("On")))
            .child(section_header("Launcher"))
            .child(settings_row(IconType::Bell01, "Notifications", "Friends coming online, plans and invites", Button::new().primary().small().text("On")))
            .child(settings_row_disabled(IconType::Globe01, "Language", "Only English for now", Button::new().secondary().small().text("English")))
            .child(settings_row_danger(IconType::Trash01, "Reset settings", "Puts every launcher setting back to default", Button::new().danger().small().text("Reset")))
    }

    /// `SOLAR_SETTINGS_PNG=out.png cargo test -p oneclient_app --lib settings_shot -- --ignored`
    #[test]
    #[ignore]
    fn settings_shot() {
        let path = std::env::var("SOLAR_SETTINGS_PNG").expect("SOLAR_SETTINGS_PNG");
        use freya_testing::prelude::*;
        let mut test = TestingRunner::new(app as fn() -> _, Size2D::new(760., 560.), |_| {}, 1.0).0;
        test.poll(std::time::Duration::from_millis(16), std::time::Duration::from_millis(300));
        test.render_to_file(path);
    }
}
