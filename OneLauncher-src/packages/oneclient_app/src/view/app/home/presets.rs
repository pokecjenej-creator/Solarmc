//! Solar: PvP / Balanced / Building under the version picker. One click writes the preset into the
//! version's options.txt (after a settings backup, so Settings → Launcher → Settings backups can undo it).

use std::path::PathBuf;

use freya::prelude::*;
use oneclient_core::Preset;

use crate::theme::{colors, rounded, text_size};

pub(crate) fn preset_chip(preset: Preset, on: bool, enabled: bool) -> Rect {
    rect()
        .padding(Gaps::new(5., 12., 5., 12.))
        .corner_radius(rounded(14.))
        .background(if on { colors::brand() } else { colors::with_alpha(colors::card(), 220) })
        .opacity(if enabled { 1. } else { 0.5 })
        .child(
            label()
                .text(preset.name())
                .font_size(text_size(12.))
                .font_weight(FontWeight::BOLD)
                .color(if on { colors::on_brand() } else { colors::fg_primary() }),
        )
}

#[derive(PartialEq)]
pub struct PresetChips {
    pub game_dir: Option<PathBuf>,
    pub running: bool,
}

impl Component for PresetChips {
    fn render(&self) -> impl IntoElement {
        let mut current = use_state(|| None::<Preset>);
        let mut note = use_state(|| None::<String>);
        let mut hovered = use_state(|| None::<Preset>);
        let dir = self.game_dir.clone();
        use_side_effect_with_deps(&dir, move |dir| {
            let dir = dir.clone();
            spawn(async move {
                let found = match dir {
                    Some(d) => tokio::task::spawn_blocking(move || oneclient_core::preset_of(&d)).await.ok().flatten(),
                    None => None,
                };
                current.set(found);
            });
        });
        let Some(game_dir) = self.game_dir.clone() else { return rect().into_element() };
        let running = self.running;

        let mut row = rect().horizontal().cross_align(Alignment::Center).spacing(6.).child(
            label().text("Settings:").font_size(text_size(12.)).color(colors::on_art_secondary()),
        );
        for preset in Preset::ALL {
            let dir = game_dir.clone();
            row = row.child(
                preset_chip(preset, *current.read() == Some(preset), !running)
                    .on_pointer_enter(move |_| hovered.set(Some(preset)))
                    .on_pointer_leave(move |_| hovered.set(None))
                    .on_press(move |_| {
                        if running {
                            note.set(Some("Close the game first: it writes its own settings when it closes.".into()));
                            return;
                        }
                        let dir = dir.clone();
                        spawn(async move {
                            let _ = oneclient_core::backup_settings(format!("before-{}", preset.name()), vec![dir.clone()]).await;
                            let result = tokio::task::spawn_blocking(move || oneclient_core::apply_preset(&dir, preset)).await;
                            match result {
                                Ok(Ok(())) => {
                                    current.set(Some(preset));
                                    note.set(Some(format!("{} settings are on. Start the game to use them.", preset.name())));
                                }
                                _ => note.set(Some("Couldn't change the settings.".into())),
                            }
                        });
                    }),
            );
        }
        let hint = (*hovered.read()).map(|p| p.description().to_string()).or_else(|| note.read().clone());
        rect()
            .vertical()
            .cross_align(Alignment::Center)
            .spacing(4.)
            .child(row)
            .maybe_child(hint.map(|h| label().text(h).font_size(text_size(11.)).color(colors::on_art_secondary()).into_element()))
            .into_element()
    }
}
