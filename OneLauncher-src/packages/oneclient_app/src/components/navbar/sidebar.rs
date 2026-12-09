//! Solar Client left sidebar: the main navigation, with a refresh and a collapse button.
//! New pages are added by appending to `items()`.

use freya::prelude::*;
use freya::router::{RouterContext, use_route};

use crate::Route;
use crate::components::{Icon, IconType};
use crate::theme::{self, colors, rounded, text_size};

pub const SIDEBAR_WIDE_PX: f32 = 196.;
pub const SIDEBAR_NARROW_PX: f32 = 64.;

#[derive(Clone, Copy)]
struct SidebarCollapsed(State<bool>);

#[derive(Clone, Copy)]
struct AdminFlag(State<bool>);

pub fn use_sidebar_collapsed() -> State<bool> {
    GlobalContexts::get()
        .get_context_or_insert(|| SidebarCollapsed(State::create_global(false)))
        .0
}

/// True once the server says the signed-in account is a Solar Client admin.
pub fn use_is_admin() -> State<bool> {
    GlobalContexts::get()
        .get_context_or_insert(|| AdminFlag(State::create_global(false)))
        .0
}

pub fn sidebar_width(collapsed: bool) -> f32 {
    if collapsed { SIDEBAR_NARROW_PX } else { SIDEBAR_WIDE_PX }
}

struct Item {
    icon: IconType,
    label: &'static str,
    target: Route,
    active: bool,
    dot: bool,
}

/// The sidebar's pages (icon, name, where it goes), for the Ctrl+K quick jump.
pub(crate) fn sidebar_pages(admin: bool) -> Vec<(IconType, &'static str, Route)> {
    items(&Route::Home {}, admin, false).into_iter().map(|i| (i.icon, i.label, i.target)).collect()
}

fn items(route: &Route, admin: bool, unread_chats: bool) -> Vec<Item> {
    let mut list = vec![
        Item { icon: IconType::Play, label: "Home", target: Route::Home {}, active: *route == Route::Home {}, dot: false },
        Item {
            icon: IconType::LayersThree01,
            label: "Versions",
            target: Route::Clusters {},
            active: matches!(route, Route::Clusters {})
                || format!("{route:?}").starts_with("Cluster"),
            dot: false,
        },
        Item { icon: IconType::Brush01, label: "Wardrobe", target: Route::Wardrobe {}, active: *route == Route::Wardrobe {}, dot: false },
        Item { icon: IconType::Colors, label: "Cosmetics Store", target: Route::CosmeticsStore {}, active: *route == Route::CosmeticsStore {}, dot: false },
        Item { icon: IconType::Globe01, label: "Corrupted Universe", target: Route::CorruptedUniverse {}, active: *route == Route::CorruptedUniverse {}, dot: false },
        Item { icon: IconType::LineChartUp01, label: "Playtime", target: Route::Stats {}, active: *route == Route::Stats {}, dot: false },
        Item { icon: IconType::Users01, label: "Referral", target: Route::Referral {}, active: *route == Route::Referral {}, dot: false },
        Item { icon: IconType::Plus, label: "Solar+", target: Route::SolarPlus {}, active: *route == Route::SolarPlus {}, dot: false },
        Item {
            icon: IconType::MessageTextSquare01,
            label: "Friends",
            target: Route::FriendsPage {},
            active: *route == Route::FriendsPage {},
            dot: unread_chats,
        },
    ];
    // December to 6 January: the advent calendar and the Winter Holidays event, right after the Cosmetics Store
    if crate::view::app::christmas_season() {
        list.insert(4, Item { icon: IconType::Calendar, label: "Christmas", target: Route::Christmas {}, active: *route == Route::Christmas {}, dot: false });
    }
    if admin {
        list.push(Item { icon: IconType::Key01, label: "Admin", target: Route::Admin {}, active: *route == Route::Admin {}, dot: false });
    }
    list.push(Item {
        icon: IconType::Settings01,
        label: "Settings",
        target: Route::SettingsLauncher {},
        active: format!("{route:?}").starts_with("Settings"),
        dot: false,
    });
    list
}

#[derive(PartialEq)]
pub struct Sidebar;

impl Component for Sidebar {
    fn render(&self) -> impl IntoElement {
        let route = use_route::<Route>();
        let mut collapsed = use_sidebar_collapsed();
        let mut admin = use_is_admin();
        let mut refreshing = use_state(|| false);

        use_hook(move || {
            spawn(async move {
                if let Ok(summary) = crate::rclient_net::summary().await {
                    admin.set(summary.is_admin);
                }
            });
        });

        let narrow = *collapsed.read();
        let width = sidebar_width(narrow);

        let mut nav = rect().vertical().width(Size::fill()).spacing(4.);
        let unread_chats = crate::hooks::use_chat_unread();
        for item in items(&route, *admin.read(), unread_chats) {
            nav = nav.child(SidebarButton {
                icon: item.icon,
                label: item.label,
                target: item.target,
                active: item.active,
                dot: item.dot,
                narrow,
            });
        }

        let bottom = rect()
            .width(Size::fill())
            .spacing(6.)
            .cross_align(Alignment::Center)
            .main_align(if narrow { Alignment::Center } else { Alignment::SpaceBetween })
            .direction(if narrow { Direction::Vertical } else { Direction::Horizontal })
            .child(round_button(
                IconType::RefreshCw01,
                "Refresh",
                *refreshing.read(),
                move || {
                    let mut refreshing = refreshing;
                    let mut admin = admin;
                    refreshing.set(true);
                    spawn(async move {
                        crate::hooks::invalidate_cluster_queries().await;
                        if let Ok(summary) = crate::rclient_net::summary().await {
                            admin.set(summary.is_admin);
                        }
                        refreshing.set(false);
                    });
                },
            ))
            .child(round_button(
                if narrow { IconType::ChevronsRight } else { IconType::ChevronsLeft },
                if narrow { "Expand" } else { "Collapse" },
                false,
                move || {
                    let mut collapsed = collapsed;
                    let next = !*collapsed.peek();
                    collapsed.set(next);
                },
            ));

        rect()
            .vertical()
            .width(Size::px(width))
            .height(Size::fill())
            .position(Position::new_absolute().top(theme::NAVBAR_HEIGHT_PX).left(0.))
            .layer(Layer::OverlayLevel(1))
            .padding(Gaps::new(8., 10., 70. + 16., 10.))
            .background(colors::with_alpha(colors::page_elevated(), 235))
            .border(Border::new().width(BorderWidth { right: 1., ..Default::default() }).fill(colors::component_border()))
            .child(rect().vertical().width(Size::fill()).height(Size::flex(1.0)).child(nav))
            .child(bottom)
    }
}

#[derive(PartialEq)]
struct SidebarButton {
    icon: IconType,
    label: &'static str,
    target: Route,
    active: bool,
    dot: bool,
    narrow: bool,
}

impl Component for SidebarButton {
    fn render(&self) -> impl IntoElement {
        let mut hovering = use_state(|| false);
        let target = self.target.clone();
        let fg = if self.active { colors::on_brand() } else { colors::fg_primary() };
        let bg = if self.active {
            colors::brand()
        } else if *hovering.read() {
            colors::component_bg_hover()
        } else {
            Color::TRANSPARENT
        };

        let mut row = rect()
            .horizontal()
            .width(Size::fill())
            .height(Size::px(40.))
            .padding(Gaps::new_symmetric(0., 12.))
            .spacing(12.)
            .cross_align(Alignment::Center)
            .main_align(if self.narrow { Alignment::Center } else { Alignment::Start })
            .corner_radius(rounded(10.))
            .background(bg)
            .on_pointer_enter(move |_| hovering.set(true))
            .on_pointer_leave(move |_| hovering.set(false))
            .on_press(move |_| {
                let _ = RouterContext::get().push(target.clone());
            })
            .child(
                rect()
                    .child(Icon::new(self.icon).size(18.).color(fg))
                    // unread chats / friend requests
                    .maybe_child(self.dot.then(|| {
                        rect()
                            .position(Position::new_absolute().top(-3.).right(-3.))
                            .width(Size::px(8.))
                            .height(Size::px(8.))
                            .corner_radius(rounded(4.))
                            .background(if self.active { colors::on_brand() } else { colors::brand() })
                            .into_element()
                    })),
            );
        if !self.narrow {
            row = row.child(
                label()
                    .text(self.label)
                    .font_size(text_size(15.))
                    .font_weight(if self.active { FontWeight::SEMI_BOLD } else { FontWeight::NORMAL })
                    .color(fg),
            );
        }
        row
    }
}

fn round_button(icon: IconType, tooltip: &'static str, spinning: bool, on_press: impl Fn() + 'static) -> Element {
    crate::components::Button::new()
        .ghost()
        .icon()
        .tooltip(tooltip)
        .enabled(!spinning)
        .on_press(move |_| on_press())
        .child(Icon::new(icon).size(18.).color(colors::fg_primary()))
        .into_element()
}
