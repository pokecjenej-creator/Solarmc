//! Wardrobe "Rclient" section: capes unlocked by Rclient playtime and invites.
//! Other Rclient players see the equipped cape (and elytra) in game.

use freya::prelude::*;

use crate::components::{AssetImage, Button};
use crate::rclient_net::{self, Cape, Cosmetics, format_hours};
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;

#[derive(PartialEq)]
pub struct RclientCapes;

/// Public URL of a Solar Client cape texture (uploaded by Rclient/release/upload-capes.ps1).
pub const SOLAR_CAPES_URL: &str =
    "https://ovuqtzkvkpfdubvoejvx.supabase.co/storage/v1/object/public/rclient-updates/capes";

#[derive(Clone, Copy)]
struct SolarCape(State<Option<String>>);

/// The Solar Client cape the signed-in player wears ("none" = no Solar cape), once known.
pub fn use_solar_cape() -> State<Option<String>> {
    GlobalContexts::get()
        .get_context_or_insert(|| SolarCape(State::create_global(None)))
        .0
}

fn preview(id: &str) -> &'static str {
    match id {
        "bronze" => "rclient_capes/bronze.png",
        "silver" => "rclient_capes/silver.png",
        "gold" => "rclient_capes/gold.png",
        "reaper" => "rclient_capes/reaper.png",
        "legend" => "rclient_capes/legend.png",
        "recruiter" => "rclient_capes/recruiter.png",
        "ambassador" => "rclient_capes/ambassador.png",
        _ => "rclient_capes/classic.png",
    }
}

impl Component for RclientCapes {
    fn render(&self) -> impl IntoElement {
        let mut data = use_state(|| None::<Result<Cosmetics, String>>);
        let error = use_state(|| None::<String>);
        let busy = use_state(|| None::<String>);

        use_hook(move || {
            spawn(async move {
                let result = rclient_net::cosmetics().await;
                if let Ok(c) = &result {
                    use_solar_cape().set(Some(c.equipped.clone()));
                }
                data.set(Some(result));
            });
        });

        let equip = move |id: String| {
            let (mut data, mut error, mut busy) = (data, error, busy);
            if busy.peek().is_some() {
                return;
            }
            busy.set(Some(id.clone()));
            error.set(None);
            spawn(async move {
                match rclient_net::equip(id).await {
                    Ok(c) => {
                        use_solar_cape().set(Some(c.equipped.clone()));
                        data.set(Some(Ok(c)));
                    }
                    Err(e) => error.set(Some(e)),
                }
                busy.set(None);
            });
        };

        let header = rect()
            .vertical()
            .spacing(4.)
            .child(
                label()
                    .text("Solar Client capes")
                    .font_size(text_size(22.))
                    .font_weight(FontWeight::BOLD)
                    .color(colors::fg_primary()),
            )
            .child(
                label()
                    .text("Unlock capes by playing on Solar Client and inviting friends. Every Solar Client player on the same server sees your cape (and elytra).")
                    .font_size(text_size(13.))
                    .color(colors::fg_secondary()),
            );

        let body: Element = match data.read().clone() {
            None => note("Loading your capes..."),
            Some(Err(e)) => note(&e),
            Some(Ok(c)) => {
                let mut grid = rect().vertical().width(Size::fill()).spacing(14.);
                for row in c.capes.chunks(4) {
                    let mut line = rect().horizontal().spacing(14.);
                    for cape in row {
                        line = line.child(cape_card(cape, c.equipped == cape.id, busy.read().as_deref() == Some(&cape.id), equip));
                    }
                    grid = grid.child(line);
                }
                rect()
                    .vertical()
                    .width(Size::fill())
                    .spacing(14.)
                    .child(note(&format!(
                        "You: {} played  ·  {} invites",
                        format_hours(c.hours),
                        c.invites
                    )))
                    .child(grid)
                    .child(
                        Button::new()
                            .ghost()
                            .text(if c.equipped == "none" { "No Solar Client cape (selected)" } else { "Wear no Solar Client cape" })
                            .on_press(move |_| equip("none".to_string())),
                    )
                    .into_element()
            }
        };

        rect()
            .vertical()
            .width(Size::fill())
            .spacing(16.)
            .padding(Gaps::new(8., 0., 24., 0.))
            .child(header)
            .child(SkinCard)
            .child(body)
            .child(crate::view::app::OwnedCosmetics)
            .maybe_child(error.read().clone().map(|e| {
                label().text(e).font_size(text_size(13.)).color(colors::danger()).into_element()
            }))
    }
}

fn note(text: &str) -> Element {
    label()
        .text(text.to_string())
        .font_size(text_size(14.))
        .color(colors::fg_secondary())
        .into_element()
}

fn cape_card(cape: &Cape, equipped: bool, busy: bool, equip: impl Fn(String) + Clone + 'static) -> Element {
    let id = cape.id.clone();
    let border = if equipped { colors::brand() } else { colors::component_border() };
    let action: Element = if equipped {
        label()
            .text("Equipped")
            .font_size(text_size(13.))
            .font_weight(FontWeight::SEMI_BOLD)
            .color(colors::brand())
            .into_element()
    } else if cape.unlocked {
        Button::new()
            .primary()
            .small()
            .enabled(!busy)
            .text(if busy { "Equipping..." } else { "Equip" })
            .on_press(move |_| equip(id.clone()))
            .into_element()
    } else {
        label()
            .text(format!("Locked: {}", cape.requirement))
            .font_size(text_size(12.))
            .color(colors::fg_secondary())
            .into_element()
    };

    rect()
        .vertical()
        .width(Size::px(150.))
        .padding(Gaps::new_all(12.))
        .spacing(8.)
        .cross_align(Alignment::Center)
        .background(colors::card())
        .corner_radius(rounded(12.))
        .border(border_all_color(if equipped { 2. } else { 1. }, border))
        .opacity(if cape.unlocked { 1.0 } else { 0.5 })
        .child(AssetImage::new(preview(&cape.id), 110.))
        .child(
            label()
                .text(cape.name.clone())
                .font_size(text_size(15.))
                .font_weight(FontWeight::BOLD)
                .color(colors::fg_primary()),
        )
        .child(
            label()
                .text(cape.requirement.clone())
                .font_size(text_size(12.))
                .color(colors::fg_secondary()),
        )
        .child(action)
        .into_element()
}


/// Change the Minecraft skin (uploaded to Mojang, so it shows everywhere, not only on Solar Client).
#[derive(PartialEq)]
struct SkinCard;

impl Component for SkinCard {
    fn render(&self) -> impl IntoElement {
        let mut slim = use_state(|| false);
        let copy_from = use_state(String::new);
        let busy = use_state(|| false);
        let status = use_state(|| None::<(bool, String)>);

        let finish = move |result: Result<(), String>| {
            let (mut busy, mut status) = (busy, status);
            busy.set(false);
            match result {
                Ok(()) => {
                    status.set(Some((true, "Skin changed. It shows in game and on the preview in a moment.".into())));
                    spawn(crate::hooks::wardrobe::invalidate_wardrobe_queries());
                }
                Err(e) => status.set(Some((false, e))),
            }
        };

        let upload = move || {
            let (mut busy, is_slim) = (busy, *slim.peek());
            spawn(async move {
                let Some(file) = rfd::AsyncFileDialog::new()
                    .set_title("Choose a Minecraft skin (PNG)")
                    .add_filter("Skin", &["png"])
                    .pick_file()
                    .await
                else {
                    return;
                };
                busy.set(true);
                finish(rclient_net::upload_skin_file(file.path().to_path_buf(), is_slim).await);
            });
        };

        let copy = move || {
            let (mut busy, is_slim) = (busy, *slim.peek());
            let name = copy_from.peek().trim().to_string();
            if name.is_empty() {
                return;
            }
            busy.set(true);
            spawn(async move { finish(rclient_net::copy_skin_from(name, is_slim).await) });
        };

        let arm = |text: &'static str, value: bool| {
            let selected = *slim.read() == value;
            let b = Button::new().small().text(text).on_press(move |_| slim.set(value));
            if selected { b.primary() } else { b.secondary() }
        };

        rect()
            .vertical()
            .width(Size::fill())
            .padding(Gaps::new_all(16.))
            .spacing(10.)
            .background(colors::card())
            .corner_radius(rounded(12.))
            .border(border_all_color(1., colors::component_border()))
            .child(
                label()
                    .text("Your skin")
                    .font_size(text_size(16.))
                    .font_weight(FontWeight::BOLD)
                    .color(colors::fg_primary()),
            )
            .child(
                rect()
                    .horizontal()
                    .spacing(8.)
                    .cross_align(Alignment::Center)
                    .child(label().text("Arms:").font_size(text_size(13.)).color(colors::fg_secondary()))
                    .child(arm("Classic", false))
                    .child(arm("Slim", true))
                    .child(rect().width(Size::px(16.)))
                    .child(
                        Button::new()
                            .primary()
                            .enabled(!*busy.read())
                            .text(if *busy.read() { "Changing..." } else { "Upload skin file..." })
                            .on_press(move |_| upload()),
                    ),
            )
            .child(
                rect()
                    .horizontal()
                    .spacing(8.)
                    .cross_align(Alignment::Center)
                    .child(rect().width(Size::px(220.)).child(crate::components::TextInput::new(copy_from).placeholder("Copy skin from player...")))
                    .child(Button::new().secondary().enabled(!*busy.read()).text("Copy skin").on_press(move |_| copy())),
            )
            .maybe_child(status.read().clone().map(|(ok, text)| {
                label()
                    .text(text)
                    .font_size(text_size(13.))
                    .color(if ok { colors::success() } else { colors::danger() })
                    .into_element()
            }))
    }
}
