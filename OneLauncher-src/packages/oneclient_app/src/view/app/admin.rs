//! Solar Client admin page (only shown to admins; the server checks every action too):
//! announcements, news, capes, tags, admin access and player stats.

use freya::prelude::*;

use crate::components::{Button, Dropdown, ScrollArea, TextInput};
use crate::rclient_net::{self, AdminEvent, AdminPlayer, AdminStats, Featured, NewsItem, Release, format_hours};
use crate::view::app::home::rich_text;
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;

#[derive(PartialEq)]
pub struct Admin;

impl Component for Admin {
    fn render(&self) -> impl IntoElement {
        let mut stats = use_state(|| None::<Result<AdminStats, String>>);
        let mut news = use_state(|| None::<Result<Vec<NewsItem>, String>>);
        let uploading = use_state(|| false);
        let mut status = use_state(|| None::<(bool, String)>);

        let announcement = use_state(String::new);
        let news_title = use_state(String::new);
        let news_body = use_state(String::new);
        let player = use_state(String::new);
        let tags = use_state(String::new);
        let coin_amount = use_state(String::new);
        let mut cape_index = use_state(|| 0usize);
        let mut releases = use_state(|| None::<Result<Vec<Release>, String>>);
        let mut release_index = use_state(|| 0usize);
        let mut audience_index = use_state(|| 0usize);
        let audience_value = use_state(String::new);
        let mut partners = use_state(|| None::<Result<Vec<Featured>, String>>);
        // Server first: partner servers show on Home and at the top of Multiplayer in game
        let mut partner_kind = use_state(|| 1usize);
        let partner_title = use_state(String::new);
        let partner_value = use_state(String::new);
        let partner_desc = use_state(String::new);
        let mut events = use_state(|| None::<Result<Vec<AdminEvent>, String>>);

        use_hook(move || {
            spawn(async move {
                stats.set(Some(rclient_net::admin_stats().await));
                news.set(Some(rclient_net::news().await));
                releases.set(Some(rclient_net::admin_releases().await));
                partners.set(Some(rclient_net::admin_featured().await));
                events.set(Some(rclient_net::admin_events().await));
            });
        });

        // runs an admin action and reports the result in the status line
        let report = move |result: Result<String, String>| {
            let mut status = status;
            status.set(Some(match result {
                Ok(m) => (true, m),
                Err(e) => (false, e),
            }));
        };

        // picks an image, uploads it and adds it to the text as ![image](url)
        let add_image = move |mut target: State<String>| {
            let mut uploading = uploading;
            if *uploading.peek() {
                return;
            }
            spawn(async move {
                let Some(file) = rfd::AsyncFileDialog::new()
                    .set_title("Choose an image")
                    .add_filter("Image", &["png", "jpg", "jpeg", "gif", "webp"])
                    .pick_file()
                    .await
                else {
                    return;
                };
                uploading.set(true);
                match rclient_net::admin_upload_image(file.path().to_path_buf()).await {
                    Ok(url) => {
                        let mut text = target.peek().trim_end().to_string();
                        if !text.is_empty() {
                            text.push_str("\n\n");
                        }
                        text.push_str(&format!("![image]({url})"));
                        target.set(text);
                        report(Ok("Image uploaded and added to the text.".into()));
                    }
                    Err(e) => report(Err(e)),
                }
                uploading.set(false);
            });
        };

        let cape_ids: Vec<(String, String)> = match &*stats.read() {
            Some(Ok(s)) => s.capes.iter().map(|c| (c.id.clone(), c.name.clone())).collect(),
            _ => Vec::new(),
        };
        let cape_names: Vec<String> = cape_ids.iter().map(|(_, n)| n.clone()).collect();
        let selected_cape = cape_ids.get(*cape_index.read()).cloned();

        let send_announcement = move || {
            let message = announcement.peek().trim().to_string();
            let mut announcement = announcement;
            spawn(async move {
                let r = rclient_net::admin_announce(message, 24).await;
                if r.is_ok() {
                    announcement.set(String::new());
                }
                report(r.map(|_| "Announcement sent. Every launcher shows it within a minute.".to_string()));
            });
        };

        let post_news = move || {
            let (title, body) = (news_title.peek().trim().to_string(), news_body.peek().trim().to_string());
            let (mut news_title, mut news_body) = (news_title, news_body);
            spawn(async move {
                match rclient_net::admin_news_post(title, body).await {
                    Ok(list) => {
                        news.set(Some(Ok(list)));
                        news_title.set(String::new());
                        news_body.set(String::new());
                        report(Ok("News posted.".into()));
                    }
                    Err(e) => report(Err(e)),
                }
            });
        };

        let action_cape = selected_cape.clone();
        let player_action = move |kind: &'static str| {
            let name = player.peek().trim().to_string();
            let cape = action_cape.clone().map(|(id, _)| id).unwrap_or_default();
            let coin_text = coin_amount.peek().clone();
            let tag_list: Vec<String> = tags.peek().split(',').map(|t| t.trim().to_string()).filter(|t| !t.is_empty()).collect();
            spawn(async move {
                let result = match kind {
                    "give" => rclient_net::admin_give_cape(name.clone(), cape, false).await,
                    "take" => rclient_net::admin_give_cape(name.clone(), cape, true).await,
                    "tags" => rclient_net::admin_set_tags(name.clone(), tag_list).await,
                    "coins" => match coin_text.trim().parse::<i64>() {
                        Ok(n) => rclient_net::admin_give_coins(name.clone(), n).await,
                        Err(_) => Err("Enter a number of coins (negative takes coins away).".to_string()),
                    },
                    "admin" => rclient_net::admin_set_admin(name.clone(), true).await,
                    _ => rclient_net::admin_set_admin(name.clone(), false).await,
                };
                match result {
                    Ok(s) => {
                        stats.set(Some(Ok(s)));
                        report(Ok(format!("Updated {name}.")));
                    }
                    Err(e) => report(Err(e)),
                }
            });
        };

        // ---- updates: release a staged build to everyone / admins / a tag / one player ----
        let release_list: Vec<Release> = match &*releases.read() {
            Some(Ok(list)) => list.clone(),
            _ => Vec::new(),
        };
        let release_labels: Vec<String> = release_list
            .iter()
            .map(|r| format!("{}  ({})", r.version, audience_text(r)))
            .collect();
        let chosen_release = release_list.get(*release_index.read()).cloned();
        let chosen_audience = AUDIENCES[(*audience_index.read()).min(AUDIENCES.len() - 1)];
        let do_release = {
            let chosen = chosen_release.clone();
            move || {
                let Some(r) = chosen.clone() else { return };
                let value = audience_value.peek().trim().to_string();
                let (audience, label) = (chosen_audience.0.to_string(), chosen_audience.1);
                spawn(async move {
                    match rclient_net::admin_release(r.version.clone(), audience, value).await {
                        Ok(list) => {
                            releases.set(Some(Ok(list)));
                            report(Ok(format!("Released {} to {}. Their launchers update within 30 minutes (or on restart).", r.version, label.to_lowercase())));
                        }
                        Err(e) => report(Err(e)),
                    }
                });
            }
        };
        let unrelease = move |version: String| {
            spawn(async move {
                match rclient_net::admin_unrelease(version.clone()).await {
                    Ok(list) => {
                        releases.set(Some(Ok(list)));
                        report(Ok(format!("{version} is staged again; nobody new gets it.")));
                    }
                    Err(e) => report(Err(e)),
                }
            });
        };
        let needs_value = matches!(chosen_audience.0, "tag" | "player");
        let updates_card = card()
            .width(Size::fill())
            .child(title("UPDATES  (built with release.ps1, then released here)"))
            .child(
                rect()
                    .horizontal()
                    .spacing(10.)
                    .cross_align(Alignment::Center)
                    .child(
                        Dropdown::new(
                            chosen_release.as_ref().map(|r| r.version.clone()).unwrap_or_else(|| "Version".into()),
                            release_labels,
                        )
                        .width(Size::px(260.))
                        .on_select(move |i: usize| release_index.set(i)),
                    )
                    .child(label().text("to").font_size(text_size(14.)).color(colors::fg_secondary()))
                    .child(
                        Dropdown::new(chosen_audience.1.to_string(), AUDIENCES.iter().map(|a| a.1.to_string()).collect())
                            .width(Size::px(170.))
                            .on_select(move |i: usize| audience_index.set(i)),
                    )
                    .maybe_child(needs_value.then(|| {
                        rect()
                            .width(Size::px(200.))
                            .child(TextInput::new(audience_value).placeholder(if chosen_audience.0 == "tag" { "Tag, e.g. Beta tester" } else { "Player name" }))
                            .into_element()
                    }))
                    .child(Button::new().primary().text("Release").on_press(move |_| do_release())),
            )
            .child(releases_list(releases.read().clone(), unrelease));

        // ---- partners: modpacks and servers pinned on everyone's Home ----
        let kind = if *partner_kind.read() == 0 { "modpack" } else { "server" };
        let add_partner = move || {
            let (title, value, desc) = (
                partner_title.peek().trim().to_string(),
                partner_value.peek().trim().to_string(),
                partner_desc.peek().trim().to_string(),
            );
            let (mut partner_title, mut partner_value, mut partner_desc) = (partner_title, partner_value, partner_desc);
            spawn(async move {
                // a server is pinged first, so a typo in the address shows straight away
                let answer = if kind == "server" {
                    Some(oneclient_core::ping_server(&value).await)
                } else {
                    None
                };
                match rclient_net::admin_featured_add(kind.to_string(), title.clone(), value, desc).await {
                    Ok(list) => {
                        partners.set(Some(Ok(list)));
                        partner_title.set(String::new());
                        partner_value.set(String::new());
                        partner_desc.set(String::new());
                        report(Ok(partner_added_text(&title, answer.as_ref().map(|a| a.as_ref()))));
                    }
                    Err(e) => report(Err(e)),
                }
            });
        };
        let partner_action = move |id: i64, what: &'static str| {
            spawn(async move {
                let result = match what {
                    "pin" => rclient_net::admin_featured_pin(id, true).await,
                    "unpin" => rclient_net::admin_featured_pin(id, false).await,
                    _ => rclient_net::admin_featured_delete(id).await,
                };
                match result {
                    Ok(list) => partners.set(Some(Ok(list))),
                    Err(e) => report(Err(e)),
                }
            });
        };
        let partners_card = card()
            .width(Size::fill())
            .child(title("PARTNERS  (pinned modpacks and servers on everyone's Home, up to 4 shown)"))
            .child(
                rect()
                    .horizontal()
                    .spacing(10.)
                    .cross_align(Alignment::Center)
                    .child(
                        Dropdown::new(if kind == "modpack" { "Modpack" } else { "Server" }, vec!["Modpack".to_string(), "Server".to_string()])
                            .width(Size::px(130.))
                            .on_select(move |i: usize| partner_kind.set(i)),
                    )
                    .child(rect().width(Size::px(180.)).child(TextInput::new(partner_title).placeholder("Name")))
                    .child(rect().width(Size::px(280.)).child(TextInput::new(partner_value).placeholder(if kind == "modpack" { "Modrinth link" } else { "Server address" })))
                    .child(rect().width(Size::px(260.)).child(TextInput::new(partner_desc).placeholder("Short description (optional)")))
                    .child(Button::new().primary().text("Add").on_press(move |_| add_partner())),
            )
            .child(
                label()
                    .text("A server shows on everyone's Home and at the top of the Multiplayer list in game (the game refreshes the list every 10 minutes). A modpack shows on Home.")
                    .font_size(text_size(12.))
                    .color(colors::fg_secondary()),
            )
            .child(partners_list(partners.read().clone(), partner_action));

        // ---- community events: launch / stop
        let set_event = move |id: String, name: String, on: bool| {
            spawn(async move {
                match rclient_net::admin_event_set(id, on).await {
                    Ok(list) => {
                        events.set(Some(Ok(list)));
                        report(Ok(if on {
                            format!("{name} is live: hours count now, and a news post tells everyone.")
                        } else {
                            format!("{name} is stopped: hours don't count until you launch it again.")
                        }));
                    }
                    Err(e) => report(Err(e)),
                }
            });
        };
        let events_card = card()
            .width(Size::fill())
            .child(title("EVENTS  (players see the event page; hours only count while it is live)"))
            .child(events_list(events.read().clone(), set_event));

        let delete_news = move |id: i64| {
            spawn(async move {
                match rclient_net::admin_news_delete(id).await {
                    Ok(list) => news.set(Some(Ok(list))),
                    Err(e) => report(Err(e)),
                }
            });
        };

        let image_label = if *uploading.read() { "Uploading..." } else { "Add image" };
        let news_text = news_body.read().clone();

        let body = rect()
            .vertical()
            .width(Size::fill())
            .padding(Gaps::new(0., 40., 40., 40.))
            .spacing(20.)
            .child(header(&stats.read()))
            .maybe_child(status.read().clone().map(|(ok, text)| {
                label()
                    .text(text)
                    .font_size(text_size(14.))
                    .color(if ok { colors::success() } else { colors::danger() })
                    .into_element()
            }))
            .child(partners_card)
            .child(
                card()
                    .width(Size::fill())
                    .child(title("ANNOUNCEMENT  (pop-up for every player, up to 1000 characters)"))
                    .child(TextInput::new(announcement).multiline(true).placeholder("Write an announcement..."))
                    .child(Button::new().primary().text("Send to everyone").on_press(move |_| send_announcement())),
            )
            .child(
                card()
                    .width(Size::fill())
                    .child(title("NEWS  (shown on Home, up to 4000 characters)"))
                    .child(TextInput::new(news_title).placeholder("Title"))
                    .child(TextInput::new(news_body).multiline(true).placeholder("Text: # heading, **bold**, - list, images with Add image..."))
                    .child(
                        rect()
                            .horizontal()
                            .spacing(10.)
                            .child(Button::new().primary().text("Post news").on_press(move |_| post_news()))
                            .child(Button::new().secondary().text(image_label).on_press(move |_| add_image(news_body))),
                    )
                    .child(formatting_help())
                    .maybe_child(preview(&news_text)),
            )
            .child(
                card()
                    .width(Size::fill())
                    .child(title("PLAYER  (Minecraft name of someone who has used Solar Client)"))
                    .child(
                        rect()
                            .horizontal()
                            .spacing(10.)
                            .cross_align(Alignment::Center)
                            .child(rect().width(Size::px(220.)).child(TextInput::new(player).placeholder("Player name")))
                            .child(
                                Dropdown::new(
                                    selected_cape.clone().map(|(_, n)| n).unwrap_or_else(|| "Cape".into()),
                                    cape_names,
                                )
                                .width(Size::px(170.))
                                .on_select(move |i: usize| cape_index.set(i)),
                            )
                            .child(Button::new().secondary().text("Give cape").on_press({ let f = player_action.clone(); move |_| f("give") }))
                            .child(Button::new().ghost().text("Take cape").on_press({ let f = player_action.clone(); move |_| f("take") }))
                            .child(rect().width(Size::px(110.)).child(TextInput::new(coin_amount).placeholder("Coins")))
                            .child(Button::new().secondary().text("Give coins").on_press({ let f = player_action.clone(); move |_| f("coins") })),
                    )
                    .child(
                        rect()
                            .horizontal()
                            .spacing(10.)
                            .cross_align(Alignment::Center)
                            .child(rect().width(Size::px(400.)).child(TextInput::new(tags).placeholder("Tags, comma separated (e.g. Partner, Tester)")))
                            .child(Button::new().secondary().text("Set tags").on_press({ let f = player_action.clone(); move |_| f("tags") }))
                            .child(Button::new().secondary().text("Make admin").on_press({ let f = player_action.clone(); move |_| f("admin") }))
                            .child(Button::new().ghost().text("Remove admin").on_press({ let f = player_action.clone(); move |_| f("unadmin") })),
                    ),
            )
            .child(tags_card(&stats.read(), move |tag: String, color: String| {
                spawn(async move {
                    match rclient_net::admin_tag_color(tag.clone(), color).await {
                        Ok(s) => {
                            stats.set(Some(Ok(s)));
                            report(Ok(format!("Tag \"{tag}\" has a new colour. Players see it within 30 seconds.")));
                        }
                        Err(e) => report(Err(e)),
                    }
                });
            }))
            .child(updates_card)
            .child(events_card)
            .child(super::offer_admin::OfferAdminCard)
            .child(super::solar_plus::PlusAdminCard)
            .child(news_list(news.read().clone(), delete_news))
            .child(players_table(&stats.read()));

        rect()
            .vertical()
            .width(Size::fill())
            .height(Size::fill())
            .overflow(Overflow::Clip)
            .child(ScrollArea::new().width(Size::fill()).height(Size::fill()).child(body))
    }
}

fn card() -> Rect {
    rect()
        .vertical()
        .padding(Gaps::new_all(18.))
        .spacing(10.)
        .background(colors::card())
        .corner_radius(rounded(12.))
        .border(border_all_color(1., colors::component_border()))
}

fn title(text: &str) -> Element {
    label()
        .text(text.to_string())
        .font_size(text_size(12.))
        .font_weight(FontWeight::SEMI_BOLD)
        .color(colors::fg_secondary())
        .into_element()
}

fn header(stats: &Option<Result<AdminStats, String>>) -> Element {
    let sub = match stats {
        Some(Ok(s)) => format!(
            "{} players  ·  {} online now  ·  {} played in total",
            s.totals.players,
            s.totals.online,
            format_hours(s.totals.hours)
        ),
        Some(Err(e)) => e.clone(),
        None => "Loading...".into(),
    };
    rect()
        .vertical()
        .spacing(2.)
        .child(
            label()
                .text("Admin")
                .font_size(text_size(32.))
                .font_weight(FontWeight::BOLD)
                .color(colors::fg_primary()),
        )
        .child(label().text(sub).font_size(text_size(14.)).color(colors::fg_secondary()))
        .into_element()
}

fn preview(text: &str) -> Option<Element> {
    if text.trim().is_empty() {
        return None;
    }
    Some(
        rect()
            .vertical()
            .width(Size::fill())
            .spacing(6.)
            .padding(Gaps::new_all(12.))
            .corner_radius(rounded(8.))
            .border(border_all_color(1., colors::component_border()))
            .child(title("PREVIEW"))
            .child(rich_text(text))
            .into_element(),
    )
}

fn formatting_help() -> Element {
    label()
        .text("Formatting like Discord:  # Big heading   ## Heading   ### Small heading   **bold**   *italic*   - list item   > quote   -# small text   [link](https://...)")
        .font_size(text_size(12.))
        .color(colors::fg_secondary())
        .into_element()
}

fn events_list(list: Option<Result<Vec<AdminEvent>, String>>, set: impl Fn(String, String, bool) + Clone + 'static) -> Element {
    let list = match list {
        None => return label().text("Loading events...").color(colors::fg_secondary()).into_element(),
        Some(Err(e)) => return label().text(e).color(colors::danger()).into_element(),
        Some(Ok(list)) => list,
    };
    let mut c = rect().vertical().width(Size::fill()).spacing(8.);
    for e in list {
        let set = set.clone();
        let (id, name, active) = (e.id.clone(), e.name.clone(), e.active);
        let button = if active {
            Button::new().danger().text("Stop event")
        } else {
            Button::new().primary().text("LAUNCH EVENT")
        }
        .on_press(move |_| set(id.clone(), name.clone(), !active));
        c = c.child(
            rect()
                .horizontal()
                .width(Size::fill())
                .content(Content::Flex)
                .cross_align(Alignment::Center)
                .spacing(12.)
                .child(
                    label()
                        .text(format!(
                            "{}  ·  {}  ·  {:.1} / {} h  ·  {}",
                            e.name,
                            e.server,
                            e.hours,
                            e.goal_hours,
                            if active { "LIVE" } else { "not started" }
                        ))
                        .width(Size::flex(1.0))
                        .font_size(text_size(15.))
                        .color(if active { colors::success() } else { colors::fg_primary() }),
                )
                .child(button),
        );
    }
    c.into_element()
}

fn partners_list(list: Option<Result<Vec<Featured>, String>>, act: impl Fn(i64, &'static str) + Clone + 'static) -> Element {
    let list = match list {
        None => return label().text("Loading partners...").color(colors::fg_secondary()).into_element(),
        Some(Err(e)) => return label().text(e).color(colors::danger()).into_element(),
        Some(Ok(list)) if list.is_empty() => {
            return label().text("No partners yet.").color(colors::fg_secondary()).into_element();
        }
        Some(Ok(list)) => list,
    };
    let mut c = rect().vertical().width(Size::fill()).spacing(6.);
    for f in list {
        let (id, pinned) = (f.id, f.pinned);
        let (pin, del) = (act.clone(), act.clone());
        c = c.child(
            rect()
                .horizontal()
                .width(Size::fill())
                .content(Content::Flex)
                .cross_align(Alignment::Center)
                .spacing(10.)
                .child(
                    label()
                        .text(format!("{}  ·  {}  ·  {}", if f.kind == "server" { "Server" } else { "Modpack" }, f.title, f.value))
                        .width(Size::flex(1.0))
                        .font_size(text_size(14.))
                        .color(if pinned { colors::fg_primary() } else { colors::fg_secondary() }),
                )
                .child(
                    Button::new()
                        .secondary()
                        .small()
                        .text(if pinned { "Unpin" } else { "Pin" })
                        .on_press(move |_| pin(id, if pinned { "unpin" } else { "pin" })),
                )
                .child(Button::new().ghost().small().text("Delete").on_press(move |_| del(id, "delete"))),
        );
    }
    c.into_element()
}

/// What the admin sees after adding a partner: for a server also whether it answered.
fn partner_added_text(title: &str, ping: Option<Option<&oneclient_core::ServerStatus>>) -> String {
    match ping {
        None => format!("{title} is pinned on everyone's Home."),
        Some(Some(s)) => format!(
            "{title} is pinned on Home and in Multiplayer. It answers: {} players online, {} ms.",
            s.online, s.ping_ms
        ),
        Some(None) => format!(
            "{title} is pinned on Home and in Multiplayer, but it doesn't answer right now. Check the address; Delete removes it."
        ),
    }
}

/// Who a release can go to: (server value, label).
const AUDIENCES: [(&str, &str); 4] = [
    ("everyone", "Everyone"),
    ("admins", "Admins"),
    ("tag", "Players with a tag"),
    ("player", "One player"),
];

fn audience_text(r: &Release) -> String {
    if r.status != "released" {
        return "staged, nobody has it".into();
    }
    match (r.audience.as_deref(), r.audience_value.as_deref()) {
        (Some("everyone"), _) => "released to everyone".into(),
        (Some("admins"), _) => "released to admins".into(),
        (Some("tag"), Some(tag)) => format!("released to tag {tag}"),
        (Some("player"), Some(name)) => format!("released to {name}"),
        _ => "released".into(),
    }
}

fn releases_list(list: Option<Result<Vec<Release>, String>>, unrelease: impl Fn(String) + Clone + 'static) -> Element {
    let mut c = rect().vertical().width(Size::fill()).spacing(6.);
    match list {
        None => return label().text("Loading updates...").color(colors::fg_secondary()).into_element(),
        Some(Err(e)) => return label().text(e).color(colors::danger()).into_element(),
        Some(Ok(list)) if list.is_empty() => {
            return label().text("No builds yet. Run release.ps1 to stage one.").color(colors::fg_secondary()).into_element();
        }
        Some(Ok(list)) => {
            for r in list {
                let limited = r.status == "released" && r.audience.as_deref() != Some("everyone");
                let version = r.version.clone();
                let unrelease = unrelease.clone();
                let notes: String = r.notes.chars().take(110).collect();
                c = c.child(
                    rect()
                        .horizontal()
                        .width(Size::fill())
                        .content(Content::Flex)
                        .cross_align(Alignment::Center)
                        .spacing(10.)
                        .child(
                            label()
                                .text(r.version.clone())
                                .width(Size::px(70.))
                                .font_size(text_size(14.))
                                .font_weight(FontWeight::BOLD)
                                .color(colors::fg_primary()),
                        )
                        .child(
                            label()
                                .text(audience_text(&r))
                                .width(Size::px(220.))
                                .font_size(text_size(13.))
                                .color(if r.status == "released" { colors::success() } else { colors::brand() }),
                        )
                        .child(
                            label()
                                .text(format!("{}  [{}]", notes, r.platforms.join(", ")))
                                .width(Size::flex(1.0))
                                .font_size(text_size(12.))
                                .color(colors::fg_secondary()),
                        )
                        .maybe_child(limited.then(|| {
                            Button::new().ghost().small().text("Stop").on_press(move |_| unrelease(version.clone())).into_element()
                        })),
                );
            }
        }
    }
    c.into_element()
}

fn news_list(news: Option<Result<Vec<NewsItem>, String>>, delete: impl Fn(i64) + Clone + 'static) -> Element {
    let mut c = card().width(Size::fill()).child(title("POSTED NEWS"));
    match news {
        None => c = c.child(label().text("Loading...").color(colors::fg_secondary())),
        Some(Err(e)) => c = c.child(label().text(e).color(colors::danger())),
        Some(Ok(list)) if list.is_empty() => c = c.child(label().text("No news yet.").color(colors::fg_secondary())),
        Some(Ok(list)) => {
            for item in list {
                let id = item.id;
                let delete = delete.clone();
                c = c.child(
                    rect()
                        .horizontal()
                        .width(Size::fill())
                        .content(Content::Flex)
                        .cross_align(Alignment::Center)
                        .child(
                            label()
                                .text(format!("{}  —  by {}", item.title, item.author))
                                .width(Size::flex(1.0))
                                .font_size(text_size(14.))
                                .color(colors::fg_primary()),
                        )
                        .child(Button::new().ghost().text("Delete").on_press(move |_| delete(id))),
                );
            }
        }
    }
    c.into_element()
}

/// "#RRGGBB" -> colour (white if it can't be read).
fn hex_color(hex: &str) -> Color {
    let h = hex.trim_start_matches('#');
    let byte = |i: usize| h.get(i..i + 2).and_then(|b| u8::from_str_radix(b, 16).ok()).unwrap_or(255);
    if h.len() == 6 { Color::from_rgb(byte(0), byte(2), byte(4)) } else { Color::WHITE }
}

/// A tag as players see it: small capitals in the tag's colour on a dark pill.
fn tag_pill(text: &str, color: Color) -> Element {
    rect()
        .padding(Gaps::new(3., 9., 3., 9.))
        .corner_radius(rounded(6.))
        .background(Color::from_rgb(24, 24, 30))
        .border(border_all_color(1., colors::with_alpha(color, 120)))
        .child(
            label()
                .text(text.to_uppercase())
                .font_size(text_size(12.))
                .font_weight(FontWeight::BOLD)
                .color(color),
        )
        .into_element()
}

/// Every tag players have, with a palette to pick its colour in the in-game tab list.
fn tags_card(stats: &Option<Result<AdminStats, String>>, set: impl Fn(String, String) + Clone + 'static) -> Element {
    let mut c = card().width(Size::fill()).child(title(
        "TAGS  (shown after the player's name in the in-game tab list, Solar Client 1.0.20+; click a colour)",
    ));
    let Some(Ok(s)) = stats else { return c.into_element() };
    let mut seen = std::collections::BTreeMap::<String, String>::new();
    for p in &s.players {
        for t in &p.tags {
            seen.entry(t.to_lowercase()).or_insert_with(|| t.clone());
        }
    }
    if seen.is_empty() {
        return c
            .child(
                label()
                    .text("No tags yet. Give a player tags in the PLAYER card above (e.g. Owner, Partner, Beta Tester).")
                    .font_size(text_size(13.))
                    .color(colors::fg_secondary()),
            )
            .into_element();
    }
    let palette: Vec<String> = if s.tag_palette.is_empty() {
        ["#FF5A5A", "#FF9A3A", "#FFD23A", "#7AE85A", "#3AD8A0", "#3AC8FF", "#4A8CFF", "#A06BFF", "#FF6BD8", "#E8E8E8"]
            .iter()
            .map(|c| c.to_string())
            .collect()
    } else {
        s.tag_palette.clone()
    };
    for (key, text) in seen {
        let current = s.tag_colors.get(&key).cloned().unwrap_or_else(|| "#FFB43A".to_string());
        let mut swatches = rect().horizontal().spacing(6.).cross_align(Alignment::Center);
        for hex in &palette {
            let chosen = hex.eq_ignore_ascii_case(&current);
            let (set, key, hex) = (set.clone(), key.clone(), hex.clone());
            swatches = swatches.child(
                rect()
                    .width(Size::px(22.))
                    .height(Size::px(22.))
                    .corner_radius(11.)
                    .background(hex_color(&hex))
                    .border(border_all_color(if chosen { 3. } else { 1. }, if chosen { Color::WHITE } else { colors::component_border() }))
                    .cursor(CursorIcon::Pointer)
                    .on_press(move |_| set(key.clone(), hex.clone())),
            );
        }
        c = c.child(
            rect()
                .horizontal()
                .width(Size::fill())
                .spacing(14.)
                .cross_align(Alignment::Center)
                .child(rect().width(Size::px(180.)).child(tag_pill(&text, hex_color(&current))))
                .child(swatches),
        );
    }
    c.into_element()
}

fn players_table(stats: &Option<Result<AdminStats, String>>) -> Element {
    let mut c = card().width(Size::fill()).child(title("PLAYERS"));
    let Some(Ok(s)) = stats else { return c.into_element() };
    for p in &s.players {
        c = c.child(player_row(p, &s.tag_colors));
    }
    c.into_element()
}

fn player_row(p: &AdminPlayer, tag_colors: &std::collections::BTreeMap<String, String>) -> Element {
    let cell = |text: String, w: f32| {
        label().text(text).width(Size::px(w)).font_size(text_size(13.)).color(colors::fg_primary())
    };
    let mut tags = rect().horizontal().spacing(6.).cross_align(Alignment::Center);
    if p.admin {
        tags = tags.child(tag_pill("Admin", colors::fg_secondary()));
    }
    for t in &p.tags {
        let color = tag_colors.get(&t.to_lowercase()).map(|h| hex_color(h)).unwrap_or(colors::brand());
        tags = tags.child(tag_pill(t, color));
    }
    rect()
        .horizontal()
        .width(Size::fill())
        .padding(Gaps::new_symmetric(4., 0.))
        .cross_align(Alignment::Center)
        .child(
            rect()
                .width(Size::px(10.))
                .height(Size::px(10.))
                .corner_radius(5.)
                .margin(Gaps::new(0., 10., 0., 0.))
                .background(if p.online { colors::success() } else { colors::component_border() }),
        )
        .child(cell(p.name.clone(), 170.))
        .child(cell(format_hours(p.hours), 90.))
        .child(cell(format!("{} invites", p.invites), 100.))
        .child(cell(format!("{} coins", p.coins), 100.))
        .child(cell(format!("cape: {}", p.cape), 150.))
        .child(tags)
        .into_element()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn adding_a_server_says_whether_it_answers() {
        let up = oneclient_core::ServerStatus { online: 37, max: 200, ping_ms: 42 };
        assert_eq!(partner_added_text("Hypixel", Some(Some(&up))), "Hypixel is pinned on Home and in Multiplayer. It answers: 37 players online, 42 ms.");
        assert!(partner_added_text("Typo", Some(None)).contains("doesn't answer"));
        assert_eq!(partner_added_text("FO", None), "FO is pinned on everyone's Home.");
    }
}
