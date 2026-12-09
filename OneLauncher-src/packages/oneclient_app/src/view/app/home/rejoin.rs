//! Solar: Home's "Rejoin <server>" button (the server you played on last with the picked version) and
//! the PLAY head start (see `oneclient_core::warm_up_cluster`).

use std::cell::RefCell;
use std::collections::HashMap;
use std::time::{Duration, Instant};

use freya::prelude::*;

use crate::components::{Button, Icon, IconType};
use crate::hooks::Actions;
use crate::theme::{colors, text_size};

/// Warming the same version again soon after does nothing new.
const WARM_AGAIN_AFTER: Duration = Duration::from_secs(10 * 60);

thread_local! {
    static WARMED: RefCell<HashMap<i64, Instant>> = RefCell::new(HashMap::new());
}

/// Whether a hover should warm `cluster_id` now (not done in the last ten minutes); notes it when so.
pub(crate) fn claim_warm_up(warmed: &mut HashMap<i64, Instant>, cluster_id: i64, now: Instant) -> bool {
    match warmed.get(&cluster_id) {
        Some(at) if now.duration_since(*at) < WARM_AGAIN_AFTER => false,
        _ => {
            warmed.insert(cluster_id, now);
            true
        }
    }
}

/// The pointer is on PLAY: read the version's files in the background so the game starts sooner.
pub fn warm_up_on_hover(cluster_id: i64) {
    if !WARMED.with_borrow_mut(|w| claim_warm_up(w, cluster_id, Instant::now())) {
        return;
    }
    let Ok(state) = crate::launcher::state() else { return };
    tokio::spawn(async move {
        oneclient_core::warm_up_cluster(&state, cluster_id).await;
    });
}

/// The server last played on from `cluster`'s game folder; read again when a game of it ends.
pub fn use_last_server(cluster: Option<i64>, game_running: bool) -> Option<String> {
    let mut found = use_state(|| None::<(i64, String)>);
    use_side_effect_with_deps(&(cluster, game_running), move |&(cluster, running)| {
        let Some(id) = cluster else { return };
        if running {
            return;
        }
        spawn(async move {
            let Ok(state) = crate::launcher::state() else { return };
            let Ok(c) = state.clusters.get(id).await else { return };
            let Ok(dir) = c.game_dir() else { return };
            match oneclient_core::last_server(&dir).await {
                Some(server) => found.set(Some((id, server))),
                None => found.set(None),
            }
        });
    });
    let current = found.read().clone();
    current.filter(|(id, _)| Some(*id) == cluster).map(|(_, s)| s)
}

/// "Rejoin mc.server.net": starts the picked version and joins that server.
pub fn rejoin_button(dispatch: &Actions, cluster_id: i64, server: String, enabled: bool) -> Element {
    let dispatch = dispatch.clone();
    let address = server.clone();
    rejoin_button_with(server, enabled, move |_| dispatch.launch_cluster_to_server(cluster_id, &address))
}

pub(crate) fn rejoin_button_with(
    server: String,
    enabled: bool,
    on_press: impl FnMut(Event<PressEventData>) + 'static,
) -> Element {
    rect()
        .horizontal()
        .cross_align(Alignment::Center)
        .spacing(8.)
        .child(
            Button::new()
                .secondary()
                .enabled(enabled)
                .on_press(on_press)
                .child(
                    rect()
                        .horizontal()
                        .cross_align(Alignment::Center)
                        .spacing(8.)
                        .child(Icon::new(IconType::RefreshCw01).size(16.).color(colors::brand()))
                        .child(
                            label()
                                .text(format!("Rejoin {server}"))
                                .max_lines(1)
                                .font_size(text_size(14.))
                                .font_weight(FontWeight::MEDIUM),
                        ),
                ),
        )
        .into_element()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn each_version_is_warmed_once_per_ten_minutes() {
        let mut warmed = HashMap::new();
        let t0 = Instant::now();
        assert!(claim_warm_up(&mut warmed, 1, t0));
        assert!(!claim_warm_up(&mut warmed, 1, t0 + Duration::from_secs(60)));
        assert!(claim_warm_up(&mut warmed, 2, t0 + Duration::from_secs(60)));
        assert!(claim_warm_up(&mut warmed, 1, t0 + WARM_AGAIN_AFTER));
    }
}
