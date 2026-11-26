use freya::prelude::*;

use crate::components::Button;
use crate::hooks::{settled_or_loading, use_active_cluster_id, use_clusters};
use crate::rclient::Mode;
use crate::theme::text_size;

/// Rclient: "Rclient | Fabric | Vanilla" switch above the home hero.
/// Picking a mode makes its instance the active one; the hero's Play launches it.
#[derive(PartialEq)]
pub struct RclientModes;

impl Component for RclientModes {
    fn render(&self) -> impl IntoElement {
        let clusters_query = use_clusters();
        let mut active_id = use_active_cluster_id();
        let clusters = settled_or_loading(&clusters_query).unwrap_or_default();

        let active = *active_id.read();
        let mut row = rect()
            .horizontal()
            .spacing(8.)
            .cross_align(Alignment::Center)
            .margin(Gaps::new(0., 0., 16., 0.));

        for mode in Mode::ALL {
            let Some(cluster) = clusters.iter().find(|c| Mode::of(c) == Some(mode)) else {
                continue;
            };
            let id = cluster.id;
            let subtitle = format!("{} · {}", mode.short(), cluster.mc_version);
            let button = Button::new()
                .medium()
                .font_size(text_size(14.))
                .font_weight(FontWeight::SEMI_BOLD)
                .padding(Gaps::new_symmetric(6., 18.))
                .tooltip(mode.name())
                .on_press(move |_| {
                    *active_id.write() = Some(id);
                })
                .text(subtitle);
            row = row.child(if active == Some(id) {
                button.primary()
            } else {
                button.secondary()
            });
        }
        row
    }
}
