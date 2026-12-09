//! Solar Client Home (from the user's layout draft): the player's name large, a big PLAY button
//! with the version under it, a launch progress bar, and NEWS below.

use freya::prelude::*;

use oneclient_core::clusters::Cluster;
use oneclient_events::LaunchStage;

use crate::components::{Button, Markdown, MarkdownStyle, ScrollArea, use_microsoft_login};
use crate::hooks::{
    settled_or_loading, try_default_account, use_active_cluster_id, use_clusters, use_current_account,
    use_dispatch, use_game_snapshot, use_launcher, use_notifications_snapshot,
};
use super::launch_bar::{LaunchBar, PlayHalo, launch_view};
use super::versions::VersionPicker;
use crate::rclient_net::{self, Featured, NewsItem};
use crate::routes::Route;
use freya::router::RouterContext;
use crate::theme::{self, colors, rounded, text_size};
use crate::ui::border_all_color;
use crate::utils::sort_clusters_for_home;
use crate::view::app::{launch_button_state, launch_syncing, shared_dir_taken};

#[derive(PartialEq)]
pub struct Home;

impl Component for Home {
    fn render(&self) -> impl IntoElement {
        let account = use_current_account();
        let clusters_query = use_clusters();
        let mut active_id = use_active_cluster_id();
        let dispatch = use_dispatch();
        let game = use_game_snapshot();
        let notifications = use_notifications_snapshot();
        let launcher = use_launcher();
        let mut news = use_state(|| None::<Result<Vec<NewsItem>, String>>);
        let msa = use_microsoft_login();
        let mut partners = use_state(Vec::<Featured>::new);
        let mut pings = use_state(std::collections::HashMap::<String, Option<oneclient_core::ServerStatus>>::new);
        // Solar: the hero fills the first screen so the winter scene behind it is fully visible;
        // partners and news start below the fold
        let mut view_h = use_state(|| 0f32);

        use_hook(move || {
            spawn(async move { news.set(Some(rclient_net::news().await)) });
            spawn(async move {
                if let Ok(list) = rclient_net::featured().await {
                    partners.set(list.clone());
                    // live players and ping on the partner server cards, every minute while Home is open
                    let servers: Vec<String> = list.into_iter().filter(|f| f.kind == "server").map(|f| f.value).collect();
                    if servers.is_empty() {
                        return;
                    }
                    loop {
                        for address in &servers {
                            let status = oneclient_core::ping_server(address).await;
                            pings.write().insert(address.clone(), status);
                        }
                        tokio::time::sleep(std::time::Duration::from_secs(60)).await;
                    }
                }
            });
        });

        let all_versions: Vec<String> = settled_or_loading(&clusters_query)
            .unwrap_or_default()
            .iter()
            .map(|c| c.mc_version.clone())
            .collect();
        let sorted: Vec<Cluster> = sort_clusters_for_home(settled_or_loading(&clusters_query).unwrap_or_default())
            .into_iter()
            .filter(crate::rclient::shown_on_home)
            .collect();
        if active_id.read().is_none()
            && let Some(first) = sorted.first()
        {
            *active_id.write() = Some(first.id);
        }
        let active = active_id
            .read()
            .and_then(|id| sorted.iter().find(|c| c.id == id).cloned())
            .or_else(|| sorted.first().cloned());

        let active_cid = active.as_ref().map(|c| c.id);
        let active_dir = active.as_ref().and_then(|c| c.game_dir().ok());
        let game_on = active_cid.is_some_and(|id| game.stage(id).is_some());
        let last_server = super::rejoin::use_last_server(active_cid, game_on);
        let friends_el = super::friends_online::FriendsOnline { preferred: active_cid }.into_element();
        let gallery_el = active.as_ref().map(|c| {
            super::gallery::HomeGallery { cluster_id: c.id, game_dir: c.game_dir().ok() }.into_element()
        });

        let signed_in_account = try_default_account(&account);
        let signed_in = signed_in_account.is_some();
        let partner_cluster = active.as_ref().map(|c| c.id);
        let partners_el = partners_section(partners.read().clone(), &pings.read(), partner_cluster, dispatch.clone(), signed_in);

        let player = signed_in_account
            .map(|a| a.username)
            .unwrap_or_else(|| "Player".to_string());

        let mut hero = rect()
            .vertical()
            .width(Size::fill())
            .cross_align(Alignment::Center)
            .spacing(14.)
            .child(
                label()
                    .text(player)
                    .font_size(text_size(64.))
                    .font_weight(FontWeight::BOLD)
                    .color(colors::on_art()),
            );

        match active {
            None => {
                hero = hero.child(
                    label()
                        .text("Setting up Solar Client...")
                        .font_size(text_size(16.))
                        .color(colors::on_art_secondary()),
                );
            }
            Some(cluster) => {
                let cluster_id = cluster.id;
                let syncing = launch_syncing(&launcher, cluster.uses_bundles());
                let taken = shared_dir_taken(&game, &sorted, cluster_id);
                let (text, enabled) = launch_button_state(&game, cluster_id, syncing, taken);
                let launch = dispatch.clone();
                let login = msa.clone();
                // Without an account PLAY can't start the game: it opens the Microsoft sign-in instead.
                let (button_text, button_enabled) = if signed_in {
                    (if !enabled { text } else { "PLAY" }, enabled)
                } else if msa.pending {
                    ("SIGNING IN...", false)
                } else {
                    ("SIGN IN TO PLAY", true)
                };


                let starting = game.is_launch_pending(cluster_id)
                    || game.stage(cluster_id).is_some_and(LaunchStage::is_busy);
                let play = Button::new()
                    .primary()
                    .large()
                    .enabled(button_enabled)
                    .width(Size::px(280.))
                    .height(Size::px(64.))
                    .font_size(text_size(if signed_in { 26. } else { 20. }))
                    .font_weight(FontWeight::BOLD)
                    .on_press(move |_| {
                        if !signed_in {
                            login.start();
                        } else if enabled {
                            launch.launch_cluster(cluster_id);
                        }
                    })
                    .text(button_text)
                    .into_element();

                let ready = signed_in && enabled;
                hero = hero
                    .child(
                        rect()
                            .on_pointer_enter(move |_| {
                                if ready {
                                    super::rejoin::warm_up_on_hover(cluster_id);
                                }
                            })
                            .child(PlayHalo {
                                busy: starting,
                                shine: button_enabled && signed_in,
                                width: 280.,
                                height: 64.,
                                child: play,
                            }),
                    )
                    .maybe_child(
                        last_server
                            .clone()
                            .filter(|_| signed_in)
                            .map(|server| super::rejoin::rejoin_button(&dispatch, cluster_id, server, enabled)),
                    )
                    .maybe_child((!signed_in).then(|| {
                        label()
                            .text("Sign in with Microsoft to play, or use an offline account from Settings.")
                            .font_size(text_size(13.))
                            .color(colors::on_art_secondary())
                            .into_element()
                    }))
                    .maybe_child(msa.error.clone().map(|e| {
                        label().text(e).font_size(text_size(13.)).color(colors::danger()).into_element()
                    }))
                    .child(rect().width(Size::px(560.)).child(super::pc_check::PcCheck))
                    .child(VersionPicker {
                        clusters: sorted.clone(),
                        active: cluster.clone(),
                        on_select: EventHandler::new(move |id: i64| *active_id.write() = Some(id)),
                    })
                    .child(super::presets::PresetChips { game_dir: cluster.game_dir().ok(), running: game_on })
                    .maybe_child(
                        launch_view(game.stage(cluster_id), game.is_launch_pending(cluster_id), &notifications.inbox)
                            .map(|view| LaunchBar { view }.into_element()),
                    );
            }
        }

        let top_pad = theme::HOME_PADDING_PX * 1.5;
        let first_screen = (*view_h.read() - top_pad - 56. - 48.).max(0.);

        rect()
            .vertical()
            .width(Size::fill())
            .height(Size::fill())
            .overflow(Overflow::Clip)
            .on_sized(move |e: Event<SizedEventData>| view_h.set_if_modified(e.area.height()))
            .child(
                ScrollArea::new().width(Size::fill()).height(Size::fill()).child(
                    rect()
                        .vertical()
                        .width(Size::fill())
                        .padding(Gaps::new(top_pad, theme::HOME_PADDING_PX, theme::HOME_PADDING_PX, theme::HOME_PADDING_PX))
                        .spacing(56.)
                        .child(rect().width(Size::fill()).height(Size::px(first_screen)).child(hero))
                        .child(super::new_release::NewRelease { have: all_versions.clone() })
                        .child(friends_el)
                        .child(super::cards::HomeCards { game_dir: active_dir.clone(), running: game_on })
                        .maybe_child(gallery_el)
                        .maybe_child(partners_el)
                        .child(news_section(news.read().clone())),
                ),
            )
            .child(super::whats_new::WhatsNewCard)
            .child(super::tour::Tour)
            .maybe_child(msa.popup())
    }
}

/// "● 37 / 200 playing · 42 ms" under a partner server, or that it didn't answer.
pub(crate) fn server_status_text(status: Option<&oneclient_core::ServerStatus>) -> (String, bool) {
    match status {
        Some(s) if s.max > 0 => (format!("{} / {} playing · {} ms", s.online, s.max, s.ping_ms), true),
        Some(s) => (format!("{} playing · {} ms", s.online, s.ping_ms), true),
        None => ("Not answering right now".to_string(), false),
    }
}

pub(crate) fn server_status_line(status: Option<&oneclient_core::ServerStatus>) -> Element {
    let (text, up) = server_status_text(status);
    rect()
        .horizontal()
        .cross_align(Alignment::Center)
        .spacing(6.)
        .child(
            rect()
                .width(Size::px(8.))
                .height(Size::px(8.))
                .corner_radius(rounded(4.))
                .background(if up { colors::success() } else { colors::fg_secondary() }),
        )
        .child(label().text(text).font_size(text_size(12.)).color(if up { colors::fg_primary() } else { colors::fg_secondary() }))
        .into_element()
}

/// Partner modpacks (open their page to install) and servers (start the game and join them),
/// pinned by admins on the Admin page.
fn partners_section(
    list: Vec<Featured>,
    pings: &std::collections::HashMap<String, Option<oneclient_core::ServerStatus>>,
    cluster_id: Option<i64>,
    dispatch: crate::hooks::Actions,
    signed_in: bool,
) -> Option<Element> {
    if list.is_empty() {
        return None;
    }
    let mut row = rect().horizontal().width(Size::fill()).spacing(14.);
    for item in list.into_iter().take(4) {
        let server = item.kind == "server";
        let value = item.value.clone();
        let launch = dispatch.clone();
        let button = Button::new()
            .primary()
            .small()
            .enabled(cluster_id.is_some() && (signed_in || !server))
            .text(if server { "Join server" } else { "View modpack" })
            .on_press(move |_| {
                let Some(cluster_id) = cluster_id else { return };
                if server {
                    launch.launch_cluster_to_server(cluster_id, &value);
                } else {
                    let _ = RouterContext::get().push(Route::BrowserPackage {
                        cluster_id,
                        package_type: "modpack".to_string(),
                        package_id: value.clone(),
                        add_to_cluster: false,
                    });
                }
            });
        let mut card = rect()
            .vertical()
            .width(Size::flex(1.0))
            .padding(Gaps::new_all(16.))
            .spacing(6.)
            .background(colors::with_alpha(colors::card(), 230))
            .corner_radius(rounded(12.))
            .border(border_all_color(1., colors::brand()))
            .child(
                label()
                    .text(if server { "PARTNER SERVER" } else { "PARTNER MODPACK" })
                    .font_size(text_size(11.))
                    .font_weight(FontWeight::BOLD)
                    .color(colors::brand()),
            )
            .child(
                label()
                    .text(item.title.clone())
                    .font_size(text_size(17.))
                    .font_weight(FontWeight::BOLD)
                    .color(colors::fg_primary()),
            );
        if !item.description.is_empty() {
            card = card.child(label().text(item.description.clone()).font_size(text_size(12.)).color(colors::fg_secondary()));
        }
        if server {
            card = card
                .child(label().text(item.value.clone()).font_size(text_size(12.)).color(colors::fg_secondary()))
                .maybe_child(pings.get(&item.value).map(|status| server_status_line(status.as_ref())));
        }
        row = row.child(card.child(button));
    }
    Some(
        rect()
            .vertical()
            .width(Size::fill())
            .spacing(14.)
            .child(
                label()
                    .text("PARTNERS")
                    .font_size(text_size(28.))
                    .font_weight(FontWeight::BOLD)
                    .color(colors::on_art()),
            )
            .child(row.content(Content::Flex))
            .into_element(),
    )
}

fn news_section(news: Option<Result<Vec<NewsItem>, String>>) -> Element {
    let mut list = rect().vertical().width(Size::fill()).spacing(12.);
    match news {
        None => list = list.child(note("Loading news...")),
        Some(Err(_)) => list = list.child(note("News couldn't be loaded.")),
        Some(Ok(items)) if items.is_empty() => list = list.child(note("No news posted yet. Admins post news on the Admin page.")),
        Some(Ok(items)) => {
            for item in items.into_iter().take(6) {
                list = list.child(news_card(item));
            }
        }
    }
    rect()
        .vertical()
        .width(Size::fill())
        .spacing(14.)
        .child(
            label()
                .text("NEWS")
                .font_size(text_size(28.))
                .font_weight(FontWeight::BOLD)
                .color(colors::on_art()),
        )
        .child(list)
        .into_element()
}

fn news_card(item: NewsItem) -> Element {
    let date = item.created_at.get(..10).unwrap_or("").to_string();
    rect()
        .vertical()
        .width(Size::fill())
        .padding(Gaps::new_all(18.))
        .spacing(6.)
        .background(colors::with_alpha(colors::card(), 230))
        .corner_radius(rounded(12.))
        .border(border_all_color(1., colors::component_border()))
        .child(
            label()
                .text(item.title)
                .font_size(text_size(18.))
                .font_weight(FontWeight::BOLD)
                .color(colors::fg_primary()),
        )
        .child(
            label()
                .text(format!("{date}  ·  {}", item.author))
                .font_size(text_size(12.))
                .color(colors::brand()),
        )
        .child(rich_text(&item.body))
        .into_element()
}

/// Discord-like formatting: `# big`, `## smaller`, `**bold**`, `*italic*`, lists, `> quote`, images `![](url)`.
pub fn rich_text(text: &str) -> Element {
    Markdown::new(rclient_net::discord_markdown(text))
        .width(Size::fill())
        .style(MarkdownStyle {
            color: colors::fg_secondary(),
            headings: [30., 24., 20., 17., 15., 14.],
            paragraph_size: text_size(14.),
            ..MarkdownStyle::default()
        })
        .into_element()
}


fn note(text: &str) -> Element {
    label()
        .text(text.to_string())
        .font_size(text_size(14.))
        .color(colors::on_art_secondary())
        .into_element()
}
