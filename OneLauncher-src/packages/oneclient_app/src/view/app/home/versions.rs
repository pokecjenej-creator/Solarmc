//! Home's version picker: which group each instance belongs to, and how it is named and described.

use oneclient_core::clusters::Cluster;

use crate::rclient::{Mode, is_solar_version_instance};
use crate::utils::version_sort_key;

/// Sections of the version picker, in the order they are shown.
#[derive(Clone, Copy, Debug, PartialEq, Eq, PartialOrd, Ord, Hash)]
pub enum VersionGroup {
    /// The Solar Client instance (the modpack version).
    Recommended,
    /// 1.21+ and 26.x: cosmetics, emotes, wardrobe, SolarConfig.
    Full,
    /// 1.8 - 1.13 on Ornithe: the PvP classics, with Solar capes.
    Classic,
    /// 1.14 - 1.20 on Fabric: Solar branding and capes.
    Lite,
    /// Clean Fabric / Vanilla and the player's own instances.
    Own,
}

impl VersionGroup {
    pub fn title(self) -> &'static str {
        match self {
            Self::Recommended => "Recommended",
            Self::Full => "Solar Client",
            Self::Classic => "Classic PvP versions",
            Self::Lite => "Solar Lite",
            Self::Own => "Clean and your own",
        }
    }

    pub fn blurb(self) -> &'static str {
        match self {
            Self::Recommended => "The Solar Client modpack with every feature.",
            Self::Full => "Cosmetics, emotes, wardrobe and SolarConfig.",
            Self::Classic => "Old-school versions with Solar capes.",
            Self::Lite => "Solar capes and branding.",
            Self::Own => "No Solar mod, or instances you made yourself.",
        }
    }
}

/// The picker group of an instance shown on Home.
pub fn group_of(cluster: &Cluster) -> VersionGroup {
    match Mode::of(cluster) {
        Some(Mode::Rclient) => return VersionGroup::Recommended,
        Some(Mode::Fabric | Mode::Vanilla) => return VersionGroup::Own,
        None => {}
    }
    if !is_solar_version_instance(cluster) {
        return VersionGroup::Own;
    }
    // version_sort_key drops the leading "1.": 1.8.9 -> (8, 9, 0), 1.21.11 -> (21, 11, 0), 26.2 -> (26, 2, 0)
    match version_sort_key(&cluster.mc_version).0 {
        major if major < 14 => VersionGroup::Classic,
        major if major < 21 => VersionGroup::Lite,
        _ => VersionGroup::Full,
    }
}

/// Name on the card and the picker button: "Solar Client 1.8.9", "Fabric (clean) 26.3", or the instance's own name.
pub fn title_of(cluster: &Cluster) -> String {
    if let Some(mode) = Mode::of(cluster) {
        return format!("{} {}", mode.name(), cluster.mc_version);
    }
    if is_solar_version_instance(cluster) {
        return format!("{} {}", Mode::Rclient.name(), cluster.mc_version);
    }
    cluster.name.clone()
}

/// One line under the name: what the version has, and its loader.
pub fn caption_of(cluster: &Cluster) -> String {
    let what = match group_of(cluster) {
        VersionGroup::Recommended => "Every Solar feature",
        VersionGroup::Full => "Cosmetics and emotes",
        VersionGroup::Classic => "Solar capes",
        VersionGroup::Lite => "Solar capes",
        VersionGroup::Own => match Mode::of(cluster) {
            Some(Mode::Vanilla) => "No mods",
            Some(Mode::Fabric) => "Empty mods folder",
            _ => return format!("{} \u{b7} {}", cluster.mc_version, cluster.mc_loader),
        },
    };
    format!("{what} \u{b7} {}", cluster.mc_loader)
}

/// Instances split into the picker's sections, in section order, newest version first inside each.
pub fn grouped(clusters: &[Cluster]) -> Vec<(VersionGroup, Vec<Cluster>)> {
    let mut groups: Vec<(VersionGroup, Vec<Cluster>)> = Vec::new();
    for cluster in clusters {
        let group = group_of(cluster);
        match groups.iter_mut().find(|(g, _)| *g == group) {
            Some((_, list)) => list.push(cluster.clone()),
            None => groups.push((group, vec![cluster.clone()])),
        }
    }
    groups.sort_by_key(|(g, _)| *g);
    for (group, list) in &mut groups {
        // the player's own instances keep their (recently played) order
        if *group != VersionGroup::Own {
            list.sort_by(|a, b| version_sort_key(&b.mc_version).cmp(&version_sort_key(&a.mc_version)));
        }
    }
    groups
}

// ---------------------------------------------------------------------------------------------------------------
// UI: the picker button under PLAY, and the popup with every version as a card, grouped by what Solar has there.

use freya::prelude::*;

use crate::components::{ART_PREVIEW_EDGE, DynamicArt, OverlayPopup, ScrollArea, VersionCard, popup_surface, use_popup_intro};
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;
use crate::utils::GridSelection;

const CARDS_PER_ROW: usize = 3;
const PANEL_WIDTH_PX: f32 = 860.;
const BUTTON_WIDTH_PX: f32 = 320.;

/// The current version as a button (artwork, name, what it has); pressing it opens the picker.
#[derive(PartialEq)]
pub struct VersionPicker {
    pub clusters: Vec<Cluster>,
    pub active: Cluster,
    pub on_select: EventHandler<i64>,
}

impl Component for VersionPicker {
    fn render(&self) -> impl IntoElement {
        let mut open = use_state(|| false);
        let mut hovering = use_state(|| false);
        let active = &self.active;

        let border = if *hovering.read() {
            border_all_color(1., colors::brand())
        } else {
            border_all_color(1., colors::component_border())
        };

        let button = rect()
            .horizontal()
            .width(Size::px(BUTTON_WIDTH_PX))
            .height(Size::px(58.))
            .padding(Gaps::new_symmetric(8., 12.))
            .spacing(12.)
            .cross_align(Alignment::Center)
            .corner_radius(rounded(14.))
            .background(colors::with_alpha(colors::card(), 230))
            .border(border)
            .a11y_role(AccessibilityRole::Button)
            .on_pointer_enter(move |_| hovering.set(true))
            .on_pointer_leave(move |_| hovering.set(false))
            .on_press(move |_| open.set(true))
            .child(
                rect()
                    .width(Size::px(42.))
                    .height(Size::px(42.))
                    .corner_radius(rounded(10.))
                    .overflow(Overflow::Clip)
                    .child(DynamicArt::for_cluster(active).max_edge(ART_PREVIEW_EDGE)),
            )
            .child(
                rect()
                    .vertical()
                    .width(Size::flex(1.))
                    .spacing(2.)
                    .child(
                        label()
                            .text(title_of(active))
                            .font_size(text_size(16.))
                            .font_weight(FontWeight::BOLD)
                            .max_lines(1)
                            .text_overflow(TextOverflow::Ellipsis)
                            .color(colors::fg_primary()),
                    )
                    .child(
                        label()
                            .text(caption_of(active))
                            .font_size(text_size(12.))
                            .max_lines(1)
                            .text_overflow(TextOverflow::Ellipsis)
                            .color(colors::fg_secondary()),
                    ),
            )
            .child(
                label()
                    .text("Change")
                    .font_size(text_size(12.))
                    .font_weight(FontWeight::SEMI_BOLD)
                    .color(colors::brand()),
            )
            .content(Content::Flex);

        let popup = (*open.read()).then(|| {
            let on_select = self.on_select.clone();
            OverlayPopup::new()
                .on_close(move |()| open.set(false))
                .child(PickerPanel {
                    clusters: self.clusters.clone(),
                    active_id: active.id,
                    on_pick: EventHandler::new(move |id: i64| {
                        on_select.call(id);
                        open.set(false);
                    }),
                    on_close: EventHandler::new(move |()| open.set(false)),
                })
                .into_element()
        });

        rect().child(button).maybe_child(popup)
    }
}

#[derive(PartialEq)]
struct PickerPanel {
    clusters: Vec<Cluster>,
    active_id: i64,
    on_pick: EventHandler<i64>,
    on_close: EventHandler<()>,
}

impl Component for PickerPanel {
    fn render(&self) -> impl IntoElement {
        let intro = use_popup_intro();
        let close = self.on_close.clone();
        let scrim_close = self.on_close.clone();

        let mut sections = rect().vertical().width(Size::fill()).spacing(26.);
        for (group, list) in grouped(&self.clusters) {
            let mut grid = rect().vertical().width(Size::fill()).spacing(12.);
            for row in list.chunks(CARDS_PER_ROW) {
                let mut line = rect().horizontal().width(Size::fill()).spacing(12.);
                for cluster in row {
                    let id = cluster.id;
                    let pick = self.on_pick.clone();
                    line = line.child(
                        rect().width(Size::flex(1.)).child(VersionCard {
                            key: GridSelection::Instance(id),
                            art: DynamicArt::for_cluster(cluster).max_edge(ART_PREVIEW_EDGE),
                            title: title_of(cluster),
                            caption: caption_of(cluster),
                            count: 1,
                            selected: id == self.active_id,
                            on_press: EventHandler::new(move |_| pick.call(id)),
                            menu: None,
                        }),
                    );
                }
                // keep cards the same width in a short last row
                for _ in row.len()..CARDS_PER_ROW {
                    line = line.child(rect().width(Size::flex(1.)));
                }
                grid = grid.child(line.content(Content::Flex));
            }
            sections = sections.child(
                rect()
                    .vertical()
                    .width(Size::fill())
                    .spacing(10.)
                    .child(
                        rect()
                            .vertical()
                            .spacing(2.)
                            .child(
                                label()
                                    .text(group.title().to_uppercase())
                                    .font_size(text_size(13.))
                                    .font_weight(FontWeight::BOLD)
                                    .color(colors::brand()),
                            )
                            .child(
                                label()
                                    .text(group.blurb())
                                    .font_size(text_size(12.))
                                    .color(colors::fg_secondary()),
                            ),
                    )
                    .child(grid),
            );
        }

        let header = rect()
            .horizontal()
            .width(Size::fill())
            .cross_align(Alignment::Center)
            .child(
                label()
                    .text("Choose a version")
                    .width(Size::flex(1.))
                    .font_size(text_size(22.))
                    .font_weight(FontWeight::BOLD)
                    .color(colors::fg_primary()),
            )
            .child(
                rect()
                    .padding(Gaps::new_symmetric(6., 10.))
                    .corner_radius(rounded(8.))
                    .a11y_role(AccessibilityRole::Button)
                    .on_press(move |_| close.call(()))
                    .child(label().text("Close").font_size(text_size(13.)).color(colors::fg_secondary())),
            )
            .content(Content::Flex);

        // Full-window layer: the panel in the middle; pressing beside it closes the picker.
        rect()
            .width(Size::window_percent(100.))
            .height(Size::window_percent(100.))
            .main_align(Alignment::Center)
            .cross_align(Alignment::Center)
            .on_press(move |_| scrim_close.call(()))
            .child(
                popup_surface(intro)
                    .width(Size::px(PANEL_WIDTH_PX))
                    .height(Size::window_percent(82.))
                    .padding(22.)
                    .spacing(16.)
                    .on_press(|e: Event<PressEventData>| e.stop_propagation())
                    .child(header)
                    .child(ScrollArea::new().width(Size::fill()).height(Size::fill()).child(sections)),
            )
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::rclient::extra_tag;
    use oneclient_common::domain::GameLoader;
    use oneclient_core::clusters::ClusterKind;
    use freya::prelude::*;

    fn cluster(id: i64, version: &str, kind: ClusterKind, user_created: bool, tags: Vec<String>) -> Cluster {
        Cluster {
            id,
            name: format!("{version} Fabric"),
            folder_name: version.into(),
            setting_profile_name: None,
            mc_version: version.into(),
            mc_loader: GameLoader::Fabric,
            mc_loader_version: None,
            stage: Default::default(),
            created_at: None,
            last_played: None,
            overall_played: std::time::Duration::ZERO,
            linked_modpack_hash: None,
            kind,
            user_created,
            description: None,
            tags,
            cover_path: None,
            dir_target: Default::default(),
            takes_bundles: false,
        }
    }

    fn bundle(id: i64, version: &str) -> Cluster {
        cluster(id, version, ClusterKind::OneClient, false, vec![])
    }

    fn extra(id: i64, version: &str) -> Cluster {
        cluster(id, version, ClusterKind::Modded, true, vec![extra_tag(version)])
    }

    #[test]
    fn versions_land_in_their_group() {
        assert_eq!(group_of(&bundle(1, "1.8.9")), VersionGroup::Classic);
        assert_eq!(group_of(&extra(2, "1.12.2")), VersionGroup::Classic);
        assert_eq!(group_of(&extra(3, "1.16.5")), VersionGroup::Lite);
        assert_eq!(group_of(&extra(4, "1.20.1")), VersionGroup::Lite);
        assert_eq!(group_of(&bundle(5, "1.21.11")), VersionGroup::Full);
        assert_eq!(group_of(&bundle(6, "26.3")), VersionGroup::Full);
        assert_eq!(group_of(&cluster(7, "1.21.11", ClusterKind::Modded, true, vec![])), VersionGroup::Own);
    }

    #[test]
    fn groups_come_in_order_with_newest_first() {
        let clusters = vec![bundle(1, "1.8.9"), bundle(2, "1.21.1"), extra(3, "1.12.2"), bundle(4, "26.3"), extra(5, "1.20.1")];
        let groups = grouped(&clusters);
        let order: Vec<VersionGroup> = groups.iter().map(|(g, _)| *g).collect();
        assert_eq!(order, vec![VersionGroup::Full, VersionGroup::Classic, VersionGroup::Lite]);
        let full: Vec<&str> = groups[0].1.iter().map(|c| c.mc_version.as_str()).collect();
        assert_eq!(full, vec!["26.3", "1.21.1"]);
        let classic: Vec<&str> = groups[1].1.iter().map(|c| c.mc_version.as_str()).collect();
        assert_eq!(classic, vec!["1.12.2", "1.8.9"]);
    }

    #[test]
    fn own_instances_keep_their_order() {
        let a = cluster(1, "1.20.1", ClusterKind::Modded, true, vec![]);
        let b = cluster(2, "1.21.11", ClusterKind::Modded, true, vec![]);
        let groups = grouped(&[a, b]);
        let ids: Vec<i64> = groups[0].1.iter().map(|c| c.id).collect();
        assert_eq!(ids, vec![1, 2]);
    }

    fn picker() -> Element {
        let clusters = vec![
            cluster(1, "26.2", ClusterKind::Modded, true, vec!["rc:pack@26.2".into()]),
            bundle(2, "26.3"),
            bundle(3, "1.21.11"),
            bundle(4, "1.8.9"),
            extra(5, "1.12.2"),
            extra(6, "1.20.1"),
            extra(7, "1.16.5"),
            cluster(8, "26.3", ClusterKind::Modded, true, vec!["rclient:mode:fabric".into()]),
        ];
        let active = clusters[0].clone();
        rect()
            .width(Size::fill())
            .height(Size::fill())
            .main_align(Alignment::Center)
            .cross_align(Alignment::Center)
            .background(Color::from_rgb(12, 10, 6))
            .child(VersionPicker { clusters, active, on_select: EventHandler::new(|_: i64| {}) })
            .into_element()
    }

    fn label_node(test: &freya_testing::TestingRunner, text: &str) -> Option<freya_testing::TestingNode> {
        test.find(|node, element| Label::try_downcast(element).filter(|label| label.text.as_ref() == text).map(|_| node))
    }

    /// Opens the picker like a player would and checks its sections and cards are there. With SOLAR_SNAPSHOT_DIR
    /// set it also saves picture of the button and of the open picker (for reviewing the design).
    #[test]
    fn the_picker_opens_with_every_group() {
        let (mut test, ()) =
            freya_testing::TestingRunner::new(picker, Size2D::new(1500., 1000.), |_| {}, 1.0);
        for _ in 0..4 {
            test.sync_and_update();
        }
        let snapshots = std::env::var("SOLAR_SNAPSHOT_DIR").ok().map(std::path::PathBuf::from);
        if let Some(dir) = &snapshots {
            test.render_to_file(dir.join("picker-button.png"));
        }

        let button = label_node(&test, "Solar Client 26.2").expect("the picker button shows the active version");
        let area = button.layout().area;
        test.click_cursor((area.center().x as f64, area.center().y as f64));
        test.poll(std::time::Duration::from_millis(50), std::time::Duration::from_millis(600));
        for _ in 0..4 {
            test.sync_and_update();
        }
        if let Some(dir) = &snapshots {
            test.render_to_file(dir.join("picker-open.png"));
        }

        for text in ["Choose a version", "RECOMMENDED", "SOLAR CLIENT", "CLASSIC PVP VERSIONS", "SOLAR LITE",
            "CLEAN AND YOUR OWN", "Solar Client 1.8.9", "Solar Client 1.12.2", "Solar Client 1.20.1"]
        {
            assert!(label_node(&test, text).is_some(), "{text} should be in the open picker");
        }
    }

    #[test]
    fn names_and_captions() {
        assert_eq!(title_of(&bundle(1, "1.8.9")), "Solar Client 1.8.9");
        assert_eq!(caption_of(&bundle(1, "1.8.9")), "Solar capes \u{b7} Fabric");
        assert_eq!(caption_of(&bundle(2, "26.3")), "Cosmetics and emotes \u{b7} Fabric");
        let mine = cluster(3, "1.21.11", ClusterKind::Modded, true, vec![]);
        assert_eq!(title_of(&mine), "1.21.11 Fabric");
        assert_eq!(caption_of(&mine), "1.21.11 \u{b7} Fabric");
    }
}
