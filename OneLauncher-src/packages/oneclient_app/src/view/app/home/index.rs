//! Solar Client Home (from the user's layout draft): the player's name large, a big PLAY button
//! with the version under it, a launch progress bar, and NEWS below.

use freya::prelude::*;

use oneclient_core::clusters::Cluster;
use oneclient_events::LaunchStage;

use crate::components::{Button, Dropdown, Markdown, MarkdownStyle, ScrollArea, use_microsoft_login};
use crate::hooks::{
    settled_or_loading, try_default_account, use_active_cluster_id, use_clusters, use_current_account,
    use_dispatch, use_game_snapshot, use_launcher,
};
use crate::rclient::Mode;
use crate::rclient_net::{self, Featured, NewsItem};
use crate::routes::Route;
use freya::router::RouterContext;
use crate::theme::{self, colors, rounded, text_size};
use crate::ui::border_all_color;
use crate::utils::sort_clusters_for_home;
use crate::view::app::{launch_button_state, launch_syncing, shared_dir_taken};

#[derive(PartialEq)]
pub struct Home;

fn version_label(c: &Cluster) -> String {
    if let Some(mode) = Mode::of(c) {
        return format!("{} {}", mode.name(), c.mc_version);
    }
    if crate::rclient::is_solar_version_instance(c) {
        return format!("{} {}", Mode::Rclient.name(), c.mc_version);
    }
    format!("{} {}", c.mc_loader, c.mc_version)
}

impl Component for Home {
    fn render(&self) -> impl IntoElement {
        let account = use_current_account();
        let clusters_query = use_clusters();
        let mut active_id = use_active_cluster_id();
        let dispatch = use_dispatch();
        let game = use_game_snapshot();
        let launcher = use_launcher();
        let mut news = use_state(|| None::<Result<Vec<NewsItem>, String>>);
        let msa = use_microsoft_login();
        let mut partners = use_state(Vec::<Featured>::new);

        use_hook(move || {
            spawn(async move { news.set(Some(rclient_net::news().await)) });
            spawn(async move {
                if let Ok(list) = rclient_net::featured().await {
                    partners.set(list);
                }
            });
        });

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

        let signed_in_account = try_default_account(&account);
        let signed_in = signed_in_account.is_some();
        let demo = signed_in_account.as_ref().is_some_and(|a| a.is_demo());
        let partner_cluster = active.as_ref().map(|c| c.id);
        let partners_el = partners_section(partners.read().clone(), partner_cluster, dispatch.clone(), signed_in);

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
                    (if !enabled { text } else if demo { "PLAY DEMO" } else { "PLAY" }, enabled)
                } else if msa.pending {
                    ("SIGNING IN...", false)
                } else {
                    ("SIGN IN TO PLAY", true)
                };

                let labels: Vec<String> = sorted.iter().map(version_label).collect();
                let ids: Vec<i64> = sorted.iter().map(|c| c.id).collect();

                hero = hero
                    .child(
                        Button::new()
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
                            .text(button_text),
                    )
                    .maybe_child(demo.then(|| {
                        label()
                            .text("This Microsoft account doesn't own Minecraft, so it plays the official Minecraft Demo (singleplayer, about 5 in-game days). Buy Minecraft: Java Edition for the full game.")
                            .width(Size::px(520.))
                            .text_align(TextAlign::Center)
                            .font_size(text_size(13.))
                            .color(colors::on_art_secondary())
                            .into_element()
                    }))
                    .maybe_child((!signed_in).then(|| {
                        label()
                            .text("Sign in with Microsoft. No Minecraft yet? You can still play the free official Demo.")
                            .font_size(text_size(13.))
                            .color(colors::on_art_secondary())
                            .into_element()
                    }))
                    .maybe_child(msa.error.clone().map(|e| {
                        label().text(e).font_size(text_size(13.)).color(colors::danger()).into_element()
                    }))
                    .child(
                        Dropdown::new(version_label(&cluster), labels)
                            .width(Size::px(280.))
                            .on_select(move |i: usize| {
                                if let Some(id) = ids.get(i) {
                                    *active_id.write() = Some(*id);
                                }
                            }),
                    )
                    .maybe_child(launch_progress(game.stage(cluster_id), game.is_launch_pending(cluster_id)));
            }
        }

        rect()
            .vertical()
            .width(Size::fill())
            .height(Size::fill())
            .overflow(Overflow::Clip)
            .child(
                ScrollArea::new().width(Size::fill()).height(Size::fill()).child(
                    rect()
                        .vertical()
                        .width(Size::fill())
                        .padding(Gaps::new(theme::HOME_PADDING_PX * 1.5, theme::HOME_PADDING_PX, theme::HOME_PADDING_PX, theme::HOME_PADDING_PX))
                        .spacing(56.)
                        .child(hero)
                        .maybe_child(partners_el)
                        .child(news_section(news.read().clone())),
                ),
            )
            .maybe_child(msa.popup())
    }
}

/// A progress bar under PLAY while the game is being prepared and started.
fn launch_progress(stage: Option<LaunchStage>, pending: bool) -> Option<Element> {
    let (fraction, text) = match stage {
        Some(LaunchStage::Checking) => (0.15, "Checking files..."),
        Some(LaunchStage::Waiting) => (0.25, "Waiting for another game..."),
        Some(LaunchStage::Downloading) => (0.55, "Downloading game files..."),
        Some(LaunchStage::Launching) => (0.88, "Starting Minecraft..."),
        _ if pending => (0.06, "Preparing..."),
        _ => return None,
    };
    Some(
        rect()
            .vertical()
            .width(Size::px(280.))
            .spacing(6.)
            .child(
                rect()
                    .width(Size::fill())
                    .height(Size::px(8.))
                    .corner_radius(rounded(4.))
                    .background(colors::with_alpha(colors::fg_primary(), 40))
                    .child(
                        rect()
                            .width(Size::percent(fraction * 100.))
                            .height(Size::fill())
                            .corner_radius(rounded(4.))
                            .background(colors::brand()),
                    ),
            )
            .child(
                label()
                    .text(text)
                    .width(Size::fill())
                    .text_align(TextAlign::Center)
                    .font_size(text_size(13.))
                    .color(colors::on_art_secondary()),
            )
            .into_element(),
    )
}

/// Partner modpacks (open their page to install) and servers (start the game and join them),
/// pinned by admins on the Admin page.
fn partners_section(
    list: Vec<Featured>,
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
            card = card.child(label().text(item.value.clone()).font_size(text_size(12.)).color(colors::fg_secondary()));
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
