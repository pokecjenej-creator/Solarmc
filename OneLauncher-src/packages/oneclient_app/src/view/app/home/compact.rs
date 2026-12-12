//! Solar: compact mode. The launcher shrinks to a small window with only your name, PLAY, the version,
//! "Rejoin" and the launch bar, for players who just want to play. The button in the top bar switches
//! between it and the full launcher; the choice is kept in the settings.

use freya::prelude::*;
use freya::winit::dpi::LogicalSize;

use oneclient_core::clusters::Cluster;
use oneclient_events::LaunchStage;

use super::launch_bar::{LaunchBar, PlayHalo, launch_view};
use super::versions::VersionPicker;
use crate::components::{Button, Icon, IconType};
use crate::hooks::{
    settled_or_loading, try_default_account, use_active_cluster_id, use_clusters, use_current_account, use_dispatch,
    use_game_snapshot, use_launcher, use_notifications_snapshot, use_settings_snapshot,
};
use crate::theme::{colors, rounded, text_size};
use crate::utils::sort_clusters_for_home;
use crate::view::app::{launch_button_state, launch_syncing, shared_dir_taken};

pub const COMPACT_SIZE: (f64, f64) = (420., 560.);
const FULL_SIZE: (f64, f64) = (1200., 800.);
const FULL_MIN: (f64, f64) = (800., 600.);

/// Window size and smallest size for each mode.
pub(crate) fn window_sizes(compact: bool) -> ((f64, f64), (f64, f64)) {
    if compact { (COMPACT_SIZE, COMPACT_SIZE) } else { (FULL_SIZE, FULL_MIN) }
}

/// Resizes the launcher window for `compact`.
pub fn apply_window_mode(compact: bool) {
    let ((w, h), (min_w, min_h)) = window_sizes(compact);
    Platform::get().with_window(Platform::window_id(), move |win| {
        if compact {
            win.set_maximized(false);
        }
        win.set_min_inner_size(Some(LogicalSize::new(min_w, min_h)));
        let _ = win.request_inner_size(LogicalSize::new(w, h));
        win.set_resizable(!compact);
    });
}

/// Keeps the window size in step with the setting (also on start, when it was left compact).
pub fn use_compact_window() -> bool {
    let compact = use_settings_snapshot().settings.compact_window;
    use_side_effect_with_deps(&compact, move |&compact| apply_window_mode(compact));
    compact
}

fn bar_button(icon: IconType, tooltip: &'static str, on_press: impl FnMut(Event<PressEventData>) + 'static) -> Button {
    Button::new()
        .ghost()
        .icon()
        .width(Size::px(32.))
        .height(Size::px(32.))
        .tooltip(tooltip)
        .child(Icon::new(icon).size(16.))
        .on_press(on_press)
}

#[derive(PartialEq)]
pub struct CompactLauncher;

impl Component for CompactLauncher {
    fn render(&self) -> impl IntoElement {
        let account = use_current_account();
        let clusters_query = use_clusters();
        let mut active_id = use_active_cluster_id();
        let dispatch = use_dispatch();
        let game = use_game_snapshot();
        let notifications = use_notifications_snapshot();
        let launcher = use_launcher();

        let sorted: Vec<Cluster> = sort_clusters_for_home(settled_or_loading(&clusters_query).unwrap_or_default())
            .into_iter()
            .filter(crate::rclient::shown_on_home)
            .collect();
        let active = active_id
            .read()
            .and_then(|id| sorted.iter().find(|c| c.id == id).cloned())
            .or_else(|| sorted.first().cloned());
        let active_cid = active.as_ref().map(|c| c.id);
        let game_on = active_cid.is_some_and(|id| game.stage(id).is_some());
        let last_server = super::rejoin::use_last_server(active_cid, game_on);

        let signed_in_account = try_default_account(&account);
        let signed_in = signed_in_account.is_some();
        let player = signed_in_account.map(|a| a.username).unwrap_or_else(|| "Player".to_string());

        let expand = dispatch.clone();
        let top = rect()
            .horizontal()
            .width(Size::fill())
            .height(Size::px(44.))
            .content(Content::Flex)
            .cross_align(Alignment::Center)
            .padding(Gaps::new(0., 8., 0., 14.))
            .child(
                rect()
                    .window_drag()
                    .width(Size::flex(1.))
                    .height(Size::fill())
                    .main_align(Alignment::Center)
                    .child(
                        label()
                            .text("Solar Client")
                            .font_size(text_size(14.))
                            .font_weight(FontWeight::BOLD)
                            .color(colors::brand()),
                    ),
            )
            .child(bar_button(IconType::Maximize01, "Full launcher", move |_| expand.set_compact_window(false)))
            .child(bar_button(IconType::Minus, "Minimize", |_| {
                Platform::get().with_window(Platform::window_id(), |win| win.set_minimized(true));
            }))
            .child(bar_button(IconType::X, "Close", |_| crate::components::close_launcher()));

        let mut body = rect()
            .vertical()
            .width(Size::fill())
            .height(Size::flex(1.))
            .main_align(Alignment::Center)
            .cross_align(Alignment::Center)
            .spacing(14.)
            .padding(Gaps::new_symmetric(0., 24.))
            .child(
                label()
                    .text(player)
                    .max_lines(1)
                    .font_size(text_size(34.))
                    .font_weight(FontWeight::BOLD)
                    .color(colors::fg_primary()),
            );

        match active {
            None => {
                body = body.child(
                    label().text("Setting up Solar Client...").font_size(text_size(14.)).color(colors::fg_secondary()),
                );
            }
            Some(cluster) => {
                let cluster_id = cluster.id;
                let syncing = launch_syncing(&launcher, cluster.uses_bundles());
                let taken = shared_dir_taken(&game, &sorted, cluster_id);
                let (text, enabled) = launch_button_state(&game, cluster_id, syncing, taken);
                let starting =
                    game.is_launch_pending(cluster_id) || game.stage(cluster_id).is_some_and(LaunchStage::is_busy);
                let launch = dispatch.clone();
                let sign_in = dispatch.clone();
                let play = Button::new()
                    .primary()
                    .large()
                    .enabled(enabled || !signed_in)
                    .width(Size::px(260.))
                    .height(Size::px(60.))
                    .font_size(text_size(if signed_in { 24. } else { 16. }))
                    .font_weight(FontWeight::BOLD)
                    .on_press(move |_| {
                        if !signed_in {
                            // signing in needs the full launcher
                            sign_in.set_compact_window(false);
                        } else if enabled {
                            launch.launch_cluster(cluster_id);
                        }
                    })
                    .text(if !signed_in { "SIGN IN TO PLAY" } else if enabled { "PLAY" } else { text })
                    .into_element();
                let ready = signed_in && enabled;
                body = body
                    .child(
                        rect()
                            .on_pointer_enter(move |_| {
                                if ready {
                                    super::rejoin::warm_up_on_hover(cluster_id);
                                }
                            })
                            .child(PlayHalo { busy: starting, shine: ready, width: 260., height: 60., child: play }),
                    )
                    .maybe_child(
                        last_server
                            .filter(|_| signed_in)
                            .map(|server| super::rejoin::rejoin_button(&dispatch, cluster_id, server, enabled)),
                    )
                    .child(VersionPicker {
                        clusters: sorted.clone(),
                        active: cluster.clone(),
                        on_select: EventHandler::new(move |id: i64| *active_id.write() = Some(id)),
                    })
                    .maybe_child(
                        launch_view(game.stage(cluster_id), game.is_launch_pending(cluster_id), &notifications.inbox)
                            .map(|view| LaunchBar { view }.into_element()),
                    );
            }
        }

        rect()
            .vertical()
            .width(Size::fill())
            .height(Size::fill())
            .background(colors::page())
            .corner_radius(rounded(0.))
            .color(colors::fg_primary())
            .child(top)
            .child(body)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn compact_is_small_and_fixed_full_keeps_the_old_sizes() {
        let (size, min) = window_sizes(true);
        assert_eq!(size, min);
        assert!(size.0 < 500. && size.1 < 600.);
        assert_eq!(window_sizes(false), ((1200., 800.), (800., 600.)));
    }
}
