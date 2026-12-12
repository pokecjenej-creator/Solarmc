//! Solar: Ctrl+K (Cmd+K on macOS) opens a quick jump box over any page. Type a few letters of a
//! page, one of your versions or a setting, pick it with the arrows and press Enter.

use freya::prelude::*;
use freya::router::RouterContext;
use oneclient_common::search::{MatchScore, SearchQuery};

use super::settings_shell::{SearchItem, search_index, set_pending_setting_focus};
use crate::components::{Icon, IconType, OverlayPopup, TextInput};
use crate::hooks::{settled_or_loading, use_clusters};
use crate::routes::Route;
use crate::theme::{colors, rounded, text_size};

const MAX_RESULTS: usize = 8;
const PANEL_WIDTH: f32 = 520.;

/// What a result is, shown on its right.
#[derive(Clone, Copy, Debug, PartialEq)]
pub(crate) enum JumpKind {
    Page,
    Version,
    Setting,
}

impl JumpKind {
    fn label(self) -> &'static str {
        match self {
            Self::Page => "Page",
            Self::Version => "Version",
            Self::Setting => "Setting",
        }
    }
}

#[derive(Clone, Debug, PartialEq)]
pub(crate) struct JumpEntry {
    pub kind: JumpKind,
    pub icon: IconType,
    pub title: String,
    pub detail: String,
    pub keywords: Vec<String>,
    pub route: Route,
    /// A setting row to highlight once its page opens.
    pub focus: Option<&'static str>,
}

/// Everything the box can jump to: sidebar pages, then your versions, then settings.
pub(crate) fn jump_entries(
    pages: Vec<(IconType, &'static str, Route)>,
    versions: &[(i64, String, String)],
    settings: Vec<SearchItem>,
) -> Vec<JumpEntry> {
    let mut out = Vec::new();
    for (icon, title, route) in pages {
        out.push(JumpEntry {
            kind: JumpKind::Page,
            icon,
            title: title.to_string(),
            detail: String::new(),
            keywords: Vec::new(),
            route,
            focus: None,
        });
    }
    for (id, name, mc) in versions {
        out.push(JumpEntry {
            kind: JumpKind::Version,
            icon: IconType::LayersThree01,
            title: name.clone(),
            detail: format!("Minecraft {mc}"),
            keywords: vec![mc.clone()],
            route: Route::ClusterOverview { cluster_id: *id },
            focus: None,
        });
    }
    for item in settings {
        out.push(JumpEntry {
            kind: JumpKind::Setting,
            icon: item.icon,
            title: item.title.to_string(),
            detail: item.description.to_string(),
            keywords: item.keywords.iter().map(|k| k.to_string()).collect(),
            route: item.route,
            focus: Some(item.id),
        });
    }
    out
}

/// The best matches for `query`, best first. A title hit beats a keyword hit beats a description
/// hit; pages come before versions before settings when they score the same. An empty query lists
/// the pages.
pub(crate) fn rank(entries: &[JumpEntry], query: &str) -> Vec<JumpEntry> {
    let query = SearchQuery::new(query);
    if query.is_empty() {
        return entries
            .iter()
            .filter(|e| e.kind == JumpKind::Page)
            .take(MAX_RESULTS)
            .cloned()
            .collect();
    }
    let mut scored: Vec<(u8, MatchScore, usize, &JumpEntry)> = entries
        .iter()
        .enumerate()
        .filter_map(|(i, e)| {
            let hit = if let Some(s) = query.score(&e.title) {
                (2, s)
            } else if let Some(s) = query.best_score(e.keywords.iter().map(String::as_str)) {
                (1, s)
            } else {
                (0, query.score(&e.detail)?)
            };
            Some((hit.0, hit.1, i, e))
        })
        .collect();
    scored.sort_by_key(|(field, score, i, _)| (std::cmp::Reverse(*field), std::cmp::Reverse(*score), *i));
    scored.into_iter().take(MAX_RESULTS).map(|(_, _, _, e)| e.clone()).collect()
}

/// Ctrl+K anywhere in the app opens the box; Escape or a click outside closes it.
#[derive(PartialEq)]
pub struct QuickJump;

impl Component for QuickJump {
    fn render(&self) -> impl IntoElement {
        let mut open = use_state(|| false);

        rect()
            .width(Size::px(0.))
            .height(Size::px(0.))
            .on_global_key_down(move |e: Event<KeyboardEventData>| {
                let k = matches!(&e.key, Key::Character(c) if c.as_str().eq_ignore_ascii_case("k"));
                if k && e.modifiers.contains(Modifiers::ctrl_or_meta()) {
                    e.stop_propagation();
                    e.prevent_default();
                    let now = *open.peek();
                    open.set(!now);
                }
            })
            .maybe_child(open().then(|| QuickJumpBox { open }.into_element()))
    }
}

#[derive(PartialEq)]
struct QuickJumpBox {
    open: State<bool>,
}

impl Component for QuickJumpBox {
    fn render(&self) -> impl IntoElement {
        let mut open = self.open;
        let query = use_state(String::new);
        let mut selected = use_state(|| 0usize);
        let mut last_query = use_state(String::new);
        let clusters = use_clusters();
        let admin = *crate::components::use_is_admin().read();

        let versions: Vec<(i64, String, String)> = settled_or_loading(&clusters)
            .unwrap_or_default()
            .into_iter()
            .map(|c| (c.id, c.name, c.mc_version))
            .collect();
        let entries = jump_entries(crate::components::sidebar_pages(admin), &versions, search_index());
        let typed = query.read().clone();
        // a new query starts at the top result again
        if *last_query.peek() != typed {
            last_query.set(typed.clone());
            selected.set(0);
        }
        let results = rank(&entries, &typed);
        let count = results.len();
        let current = (*selected.read()).min(count.saturating_sub(1));

        let go = {
            let results = results.clone();
            move |index: usize| {
                if let Some(entry) = results.get(index) {
                    if let Some(id) = entry.focus {
                        set_pending_setting_focus(id);
                    }
                    let _ = RouterContext::get().push(entry.route.clone());
                    open.set(false);
                }
            }
        };
        let mut go_key = go.clone();

        let input = TextInput::new(query)
            .placeholder("Jump to a page, version or setting…")
            .auto_focus(true)
            .width(Size::fill())
            .leading(Icon::new(IconType::SearchMd).size(16.).color(colors::fg_secondary()).into_element())
            .on_pre_key_down(Callback::new(move |e: Event<KeyboardEventData>| match &e.key {
                Key::Named(NamedKey::ArrowDown) => {
                    if count > 0 {
                        selected.set((current + 1) % count);
                    }
                    false
                }
                Key::Named(NamedKey::ArrowUp) => {
                    if count > 0 {
                        selected.set((current + count - 1) % count);
                    }
                    false
                }
                Key::Named(NamedKey::Enter) => {
                    go_key(current);
                    false
                }
                _ => true,
            }));

        let mut pick = go.clone();
        OverlayPopup::new()
            .position(Position::new_global().top(0.).left(0.))
            .on_close(move |_| open.set(false))
            .child(
                rect()
                    .width(Size::window_percent(100.))
                    .height(Size::window_percent(100.))
                    .main_align(Alignment::Start)
                    .cross_align(Alignment::Center)
                    .padding(Gaps::new(110., 0., 0., 0.))
                    .child(jump_panel(input.into_element(), &results, current, move |i| selected.set(i), move |i| pick(i))),
            )
    }
}

/// The box itself: the input, up to eight results with the chosen one lit, and the key hints.
fn jump_panel(
    input: Element,
    results: &[JumpEntry],
    current: usize,
    hover: impl FnMut(usize) + Clone + 'static,
    pick: impl FnMut(usize) + Clone + 'static,
) -> Rect {
    let mut list = rect().vertical().width(Size::fill()).spacing(2.);
    if results.is_empty() {
        list = list.child(
            rect().padding(Gaps::new_symmetric(14., 12.)).child(
                label()
                    .text("Nothing matches. Try a page name, a version or a setting.")
                    .font_size(text_size(12.))
                    .color(colors::fg_secondary()),
            ),
        );
    }
    for (i, entry) in results.iter().enumerate() {
        let on = i == current;
        let mut pick = pick.clone();
        let mut hover = hover.clone();
        list = list.child(
            rect()
                .horizontal()
                .width(Size::fill())
                .content(Content::Flex)
                .cross_align(Alignment::Center)
                .spacing(12.)
                .padding(Gaps::new_symmetric(9., 12.))
                .corner_radius(rounded(10.))
                .background(if on { colors::brand().with_a(46) } else { Color::TRANSPARENT })
                .cursor(CursorIcon::Pointer)
                .on_pointer_enter(move |_| hover(i))
                .on_press(move |_| pick(i))
                .child(Icon::new(entry.icon).size(18.).color(if on { colors::brand() } else { colors::fg_secondary() }))
                .child(
                    rect()
                        .vertical()
                        .width(Size::flex(1.))
                        .spacing(1.)
                        .child(
                            label()
                                .text(entry.title.clone())
                                .max_lines(1)
                                .font_size(text_size(14.))
                                .font_weight(FontWeight::MEDIUM)
                                .color(colors::fg_primary()),
                        )
                        .maybe_child((!entry.detail.is_empty()).then(|| {
                            label()
                                .text(entry.detail.clone())
                                .max_lines(1)
                                .font_size(text_size(11.))
                                .color(colors::fg_secondary())
                                .into_element()
                        })),
                )
                .child(
                    label()
                        .text(entry.kind.label())
                        .font_size(text_size(11.))
                        .color(colors::fg_secondary()),
                ),
        );
    }

    let hint = label()
        .text("↑ ↓ to choose · Enter to open · Esc to close")
        .font_size(text_size(11.))
        .color(colors::fg_secondary());

    rect()
        .vertical()
        .width(Size::px(PANEL_WIDTH))
        .spacing(10.)
        .padding(Gaps::new_all(12.))
        .corner_radius(rounded(16.))
        .background(colors::page_elevated().with_a(235))
        .backdrop_blur(14.)
        .border(Border::new().fill(colors::component_border()).width(1.).alignment(BorderAlignment::Inner))
        .shadow(Shadow::from((0., 18., 48., 0., Color::BLACK.with_a(110))))
        .on_pointer_press(|e: Event<PointerEventData>| e.stop_propagation())
        .child(input)
        .child(list)
        .child(rect().padding(Gaps::new(2., 4., 0., 4.)).child(hint))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn entries() -> Vec<JumpEntry> {
        let pages = vec![
            (IconType::Play, "Home", Route::Home {}),
            (IconType::Brush01, "Wardrobe", Route::Wardrobe {}),
            (IconType::MessageTextSquare01, "Friends", Route::FriendsPage {}),
        ];
        let versions = vec![(7, "Solar Client Better".to_string(), "1.21.11".to_string())];
        jump_entries(pages, &versions, Vec::new())
    }

    #[test]
    fn an_empty_box_lists_the_pages() {
        let r = rank(&entries(), "  ");
        assert_eq!(r.iter().map(|e| e.title.as_str()).collect::<Vec<_>>(), ["Home", "Wardrobe", "Friends"]);
    }

    #[test]
    fn a_few_letters_find_a_page() {
        let r = rank(&entries(), "ward");
        assert_eq!(r[0].route, Route::Wardrobe {});
    }

    #[test]
    fn versions_are_found_by_name_and_by_minecraft_version() {
        assert_eq!(rank(&entries(), "better")[0].route, Route::ClusterOverview { cluster_id: 7 });
        let by_mc = rank(&entries(), "1.21.11");
        assert_eq!(by_mc[0].kind, JumpKind::Version);
    }

    fn picture_app() -> impl IntoElement {
        crate::hooks::use_provide_station(crate::state::AppState::default);
        let query = use_state(|| "wa".to_string());
        let mut all = entries();
        all.push(JumpEntry {
            kind: JumpKind::Setting,
            icon: IconType::Sliders04,
            title: "Window size".into(),
            detail: "How big the game window opens".into(),
            keywords: Vec::new(),
            route: Route::SettingsMinecraft {},
            focus: None,
        });
        all.push(JumpEntry {
            kind: JumpKind::Version,
            icon: IconType::LayersThree01,
            title: "Solar Wars PvP".into(),
            detail: "Minecraft 1.8.9".into(),
            keywords: Vec::new(),
            route: Route::ClusterOverview { cluster_id: 9 },
            focus: None,
        });
        let results = rank(&all, "wa");
        let input = TextInput::new(query)
            .width(Size::fill())
            .leading(Icon::new(IconType::SearchMd).size(16.).color(colors::fg_secondary()).into_element())
            .into_element();
        rect()
            .width(Size::fill())
            .height(Size::fill())
            .cross_align(Alignment::Center)
            .padding(Gaps::new(40., 0., 0., 0.))
            .background(colors::page())
            .child(jump_panel(input, &results, 0, |_| {}, |_| {}))
    }

    /// Writes the open box to $SOLAR_JUMP_PNG:
    /// `SOLAR_JUMP_PNG=out.png cargo test -p oneclient_app --lib quick_jump_picture -- --ignored`
    #[test]
    #[ignore]
    fn quick_jump_picture() {
        let path = std::env::var("SOLAR_JUMP_PNG").expect("SOLAR_JUMP_PNG");
        let mut test = freya_testing::prelude::launch_test(picture_app);
        test.poll(std::time::Duration::from_millis(16), std::time::Duration::from_millis(400));
        test.render_to_file(path);
    }

    #[test]
    fn nothing_matches_gibberish() {
        assert!(rank(&entries(), "zzqx").is_empty());
    }
}
