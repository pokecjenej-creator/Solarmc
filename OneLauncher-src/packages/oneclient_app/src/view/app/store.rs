//! Solar Client Cosmetics Store: spend Solar coins (earned by playing and inviting friends) on capes,
//! hats, auras and boot trails. Every Solar Client player sees them in game (the mod asks the server).

use freya::prelude::*;

use crate::components::{AssetImage, Button, ScrollArea, TextInput};
use crate::rclient_net::{self, Equipped, Store, StoreItem};
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;

#[derive(Clone, Copy)]
struct SolarEquipped(State<Option<Equipped>>);

/// The Solar store items the signed-in player wears, once known. The wardrobe preview draws them; the store pages
/// keep it current when they load or equip something.
pub fn use_solar_equipped() -> State<Option<Equipped>> {
    GlobalContexts::get()
        .get_context_or_insert(|| SolarEquipped(State::create_global(None)))
        .0
}

fn publish_equipped(data: State<Option<Result<Store, String>>>) {
    if let Some(Ok(store)) = &*data.read() {
        let mut shared = use_solar_equipped();
        if shared.peek().as_ref() != Some(&store.equipped) {
            shared.set(Some(store.equipped.clone()));
        }
    }
}

#[derive(PartialEq)]
pub struct CosmeticsStore;

/// Wardrobe section: the store items you own, to equip or take off.
#[derive(PartialEq)]
pub struct OwnedCosmetics;

impl Component for OwnedCosmetics {
    fn render(&self) -> impl IntoElement {
        let mut data = use_state(|| None::<Result<Store, String>>);
        let busy = use_state(|| None::<String>);
        let mut error = use_state(|| None::<String>);

        use_hook(move || {
            spawn(async move { data.set(Some(rclient_net::store().await)) });
        });

        let act = move |_kind: &'static str, slot: String, id: String, _name: String| {
            let (mut data, mut busy) = (data, busy);
            if busy.peek().is_some() {
                return;
            }
            busy.set(Some(id.clone()));
            spawn(async move {
                match rclient_net::equip_item(slot, id).await {
                    Ok(store) => {
                        data.set(Some(Ok(store)));
                        error.set(None);
                    }
                    Err(e) => error.set(Some(e)),
                }
                busy.set(None);
            });
        };

        publish_equipped(data);
        let body: Element = match data.read().clone() {
            None => note("Loading your store items..."),
            Some(Err(e)) => note(&e),
            Some(Ok(store)) => {
                let owned: Vec<StoreItem> = store.items.iter().filter(|i| i.owned).cloned().collect();
                if owned.is_empty() {
                    note("You haven't bought anything yet. Spend your Solar coins in the Cosmetics Store.")
                } else {
                    let mut grid = rect().vertical().width(Size::fill()).spacing(14.);
                    for row in owned.chunks(4) {
                        let mut line = rect().horizontal().spacing(14.);
                        for item in row {
                            let equipped = store.equipped.get(&item.slot) == item.id;
                            let is_busy = busy.read().as_deref() == Some(item.id.as_str());
                            line = line.child(item_card(item, store.coins, equipped, is_busy, act));
                        }
                        grid = grid.child(line);
                    }
                    grid.into_element()
                }
            }
        };

        rect()
            .vertical()
            .width(Size::fill())
            .spacing(10.)
            .child(
                label()
                    .text("Your store items")
                    .font_size(text_size(22.))
                    .font_weight(FontWeight::BOLD)
                    .color(colors::fg_primary()),
            )
            .child(note("Cosmetics you bought. Equip one per slot, or take it off. Play emotes in game with B."))
            .child(body)
            .maybe_child(error.read().clone().map(|e| {
                label().text(e).font_size(text_size(13.)).color(colors::danger()).into_element()
            }))
    }
}

const SLOTS: [(&str, &str); 8] = [
    ("cape", "Capes"),
    ("hat", "Hats"),
    ("aura", "Auras"),
    ("boots", "Boots"),
    ("back", "Wings & Packs"),
    ("pet", "Pets"),
    ("face", "Face"),
    ("emote", "Emotes"),
];

/// Store items in this tab whose name contains the search text (any case).
fn visible_items(items: &[StoreItem], slot: &str, search: &str) -> Vec<StoreItem> {
    let needle = search.trim().to_lowercase();
    items
        .iter()
        .filter(|i| i.slot == slot && (needle.is_empty() || i.name.to_lowercase().contains(&needle)))
        .cloned()
        .collect()
}

impl Component for CosmeticsStore {
    fn render(&self) -> impl IntoElement {
        let mut data = use_state(|| None::<Result<Store, String>>);
        let mut tab = use_state(|| "cape");
        let search = use_state(String::new);
        let busy = use_state(|| None::<String>);
        let status = use_state(|| None::<(bool, String)>);

        use_hook(move || {
            spawn(async move { data.set(Some(rclient_net::store().await)) });
        });

        // buy or equip: `kind` is "buy" or "equip"; `id` "none" takes the slot off
        let act = move |kind: &'static str, slot: String, id: String, name: String| {
            let (mut data, mut busy, mut status) = (data, busy, status);
            if busy.peek().is_some() {
                return;
            }
            busy.set(Some(id.clone()));
            spawn(async move {
                let result = if kind == "buy" {
                    rclient_net::buy(id.clone()).await
                } else {
                    rclient_net::equip_item(slot, id.clone()).await
                };
                match result {
                    Ok(store) => {
                        data.set(Some(Ok(store)));
                        status.set(Some((
                            true,
                            match (kind, id.as_str()) {
                                ("buy", _) => format!("You bought {name}! Press Equip to wear it."),
                                (_, "none") => "Taken off.".to_string(),
                                _ => format!("{name} equipped. Solar Client players see it in game."),
                            },
                        )));
                    }
                    Err(e) => status.set(Some((false, e))),
                }
                busy.set(None);
            });
        };

        publish_equipped(data);
        let body: Element = match data.read().clone() {
            None => note("Loading the store..."),
            Some(Err(e)) => note(&e),
            Some(Ok(store)) => {
                let current = *tab.read();
                let items = visible_items(&store.items, current, &search.read());
                let equipped = store.equipped.get(current).to_string();

                let mut tabs = rect().horizontal().spacing(8.).cross_align(Alignment::Center);
                for (slot, label) in SLOTS {
                    let b = Button::new().text(label).on_press(move |_| tab.set(slot));
                    tabs = tabs.child(if slot == current { b.primary() } else { b.secondary() });
                }
                tabs = tabs.child(rect().width(Size::px(200.)).child(TextInput::new(search).placeholder("Search")));

                let mut grid = rect().vertical().width(Size::fill()).spacing(16.);
                if items.is_empty() {
                    grid = grid.child(note("Nothing here matches your search."));
                }
                for row in items.chunks(4) {
                    let mut line = rect().horizontal().spacing(16.);
                    for item in row {
                        let is_busy = busy.read().as_deref() == Some(item.id.as_str());
                        line = line.child(item_card(item, store.coins, equipped == item.id, is_busy, act));
                    }
                    grid = grid.child(line);
                }

                let take_off: Option<Element> = (equipped != "none" && current != "cape" && current != "emote").then(|| {
                    let slot = current.to_string();
                    Button::new()
                        .ghost()
                        .text("Take it off")
                        .on_press(move |_| act("equip", slot.clone(), "none".into(), String::new()))
                        .into_element()
                });

                rect()
                    .vertical()
                    .width(Size::fill())
                    .spacing(18.)
                    .child(balance_card(&store))
                    .child(tabs)
                    .child(grid)
                    .maybe_child(take_off)
                    .into_element()
            }
        };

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
                        .padding(Gaps::new(0., 40., 40., 40.))
                        .spacing(20.)
                        .child(
                            rect()
                                .vertical()
                                .spacing(2.)
                                .child(
                                    label()
                                        .text("Cosmetics Store")
                                        .font_size(text_size(32.))
                                        .font_weight(FontWeight::BOLD)
                                        .color(colors::fg_primary()),
                                )
                                .child(note("Capes, wings, pets, hats, auras, boots, face items and emotes for Solar coins. Every Solar Client player sees what you wear.")),
                        )
                        .maybe_child(status.read().clone().map(|(ok, text)| {
                            label()
                                .text(text)
                                .font_size(text_size(14.))
                                .color(if ok { colors::success() } else { colors::danger() })
                                .into_element()
                        }))
                        .child(body),
                ),
            )
    }
}

fn note(text: &str) -> Element {
    label()
        .text(text.to_string())
        .font_size(text_size(14.))
        .color(colors::fg_secondary())
        .into_element()
}

fn balance_card(store: &Store) -> Element {
    rect()
        .horizontal()
        .width(Size::fill())
        .padding(Gaps::new_all(18.))
        .spacing(16.)
        .cross_align(Alignment::Center)
        .background(colors::card())
        .corner_radius(rounded(12.))
        .border(border_all_color(2., colors::brand()))
        .child(AssetImage::new("solar-logo.png", 44.))
        .child(
            rect()
                .vertical()
                .spacing(2.)
                .child(
                    label()
                        .text(format!("{} Solar coins", store.coins))
                        .font_size(text_size(26.))
                        .font_weight(FontWeight::BOLD)
                        .color(colors::brand()),
                )
                .child(note(&format!(
                    "You earn {} coins for every hour you play and {} for every friend who joins with your code and plays 1 hour. Coin packs coming soon.",
                    store.coins_per_hour, store.coins_per_invite
                ))),
        )
        .into_element()
}

/// Accent color for items that are effects (hats, auras, boots) rather than textures.
fn effect_color(id: &str) -> Color {
    match id {
        "halo_sun" | "crown_star" => Color::from_rgb(255, 200, 40),
        "halo_frost" | "boots_snow" => Color::from_rgb(150, 210, 255),
        "crown_flame" | "boots_flame" => Color::from_rgb(255, 110, 30),
        "aura_sparks" => Color::from_rgb(120, 220, 255),
        "aura_enchant" => Color::from_rgb(170, 110, 255),
        "aura_cherry" => Color::from_rgb(255, 160, 200),
        "cat_ears" => Color::from_rgb(244, 166, 192),
        "horns_devil" => Color::from_rgb(216, 50, 42),
        "wizard_hat" => Color::from_rgb(160, 120, 255),
        "aura_orbit" => Color::from_rgb(90, 170, 240),
        "aura_hearts" => Color::from_rgb(255, 70, 110),
        "boots_winged" => Color::from_rgb(242, 181, 58),
        "boots_slime" => Color::from_rgb(126, 216, 106),
        "cu_crown" | "cu_aura" | "cu_boots" => Color::from_rgb(160, 48, 255),
        "headphones" => Color::from_rgb(47, 216, 255),
        "aura_bubbles" => Color::from_rgb(143, 216, 255),
        "boots_rocket" => Color::from_rgb(47, 140, 255),
        "bunny_ears" | "boots_bunny" => Color::from_rgb(247, 166, 196),
        "top_hat" | "boots_ninja" => Color::from_rgb(200, 32, 42),
        "propeller_cap" => Color::from_rgb(242, 200, 58),
        "viking_helmet" => Color::from_rgb(184, 122, 58),
        "flower_crown" => Color::from_rgb(255, 138, 184),
        "aura_fireflies" => Color::from_rgb(214, 255, 90),
        "aura_snow" | "boots_skates" => Color::from_rgb(191, 232, 255),
        "aura_notes" => Color::from_rgb(90, 200, 255),
        "aura_butterflies" => Color::from_rgb(255, 154, 42),
        "aura_galaxy" => Color::from_rgb(138, 90, 255),
        "boots_lava" => Color::from_rgb(255, 106, 20),
        "boots_crystal" => Color::from_rgb(200, 160, 255),
        // 1.0.22 items: one colour per kind
        // 1.0.35 winter cosmetics (advent calendar and the Winter Holidays event)
        _ if id.starts_with("xmas_") => Color::from_rgb(214, 48, 58),
        _ if id.starts_with("wings_") => Color::from_rgb(140, 200, 255),
        _ if id.starts_with("pack_") => Color::from_rgb(214, 160, 90),
        _ if id.starts_with("pet_") => Color::from_rgb(126, 216, 106),
        _ if id.starts_with("face_") => Color::from_rgb(255, 154, 210),
        _ if id.starts_with("emote_") => Color::from_rgb(255, 180, 60),
        _ if id.starts_with("hat_") => Color::from_rgb(255, 200, 40),
        _ if id.starts_with("aura_") => Color::from_rgb(170, 110, 255),
        _ if id.starts_with("boots_") => Color::from_rgb(90, 200, 255),
        _ => Color::from_rgb(230, 230, 230),
    }
}

/// Front view of a store cape (Rclient/cosmetics/previews, copied to assets/rclient_capes).
fn cape_preview(id: &str) -> String {
    let path = format!("rclient_capes/{id}.png");
    if AssetImage::exists(&path) { path } else { "rclient_capes/classic.png".to_string() }
}

fn preview(item: &StoreItem) -> Element {
    if item.slot == "cape" {
        let image = AssetImage::new(cape_preview(&item.id), 110.);
        if !item.id.starts_with("anim_") && item.id != "xmas_snow_cape" {
            return image.into_element();
        }
        // animated capes: the store shows the first frame with an ANIMATED tag
        return rect()
            .vertical()
            .cross_align(Alignment::Center)
            .spacing(4.)
            .child(image)
            .child(
                label()
                    .text("ANIMATED")
                    .font_size(text_size(11.))
                    .font_weight(FontWeight::BOLD)
                    .color(colors::brand()),
            )
            .into_element();
    }
    let color = effect_color(&item.id);
    // 3D render of the model (Rclient/cosmetics/render-icons.py), on a soft disc in the item's colour
    let icon = format!("rclient_cosmetics/{}.png", item.id);
    if AssetImage::exists(&icon) {
        return rect()
            .width(Size::px(110.))
            .height(Size::px(110.))
            .corner_radius(rounded(55.))
            .main_align(Alignment::Center)
            .cross_align(Alignment::Center)
            .background(colors::with_alpha(color, 38))
            .border(border_all_color(2., colors::with_alpha(color, 150)))
            .child(AssetImage::new(icon, 104.))
            .into_element();
    }
    let glyph = match item.slot.as_str() {
        "hat" => "HAT",
        "aura" => "AURA",
        "back" => "WINGS",
        "pet" => "PET",
        "face" => "FACE",
        "emote" => "EMOTE",
        _ => "BOOTS",
    };
    rect()
        .width(Size::px(110.))
        .height(Size::px(110.))
        .corner_radius(rounded(55.))
        .main_align(Alignment::Center)
        .cross_align(Alignment::Center)
        .background(colors::with_alpha(color, 60))
        .border(border_all_color(3., color))
        .child(
            label()
                .text(glyph)
                .font_size(text_size(16.))
                .font_weight(FontWeight::BOLD)
                .color(color),
        )
        .into_element()
}

fn item_card(
    item: &StoreItem,
    coins: i64,
    equipped: bool,
    busy: bool,
    act: impl Fn(&'static str, String, String, String) + Clone + 'static,
) -> Element {
    let (id, slot, name) = (item.id.clone(), item.slot.clone(), item.name.clone());
    let action: Element = if item.slot == "emote" && item.owned {
        label()
            .text("Owned - press B in game")
            .font_size(text_size(12.))
            .color(colors::success())
            .into_element()
    } else if equipped {
        Button::new()
            .ghost()
            .small()
            .enabled(!busy)
            .text("Equipped - take off")
            .on_press(move |_| act("equip", slot.clone(), "none".into(), name.clone()))
            .into_element()
    } else if item.owned {
        Button::new()
            .primary()
            .small()
            .enabled(!busy)
            .text(if busy { "Equipping..." } else { "Equip" })
            .on_press(move |_| act("equip", slot.clone(), id.clone(), name.clone()))
            .into_element()
    } else {
        let affordable = coins >= i64::from(item.price);
        Button::new()
            .primary()
            .small()
            .enabled(!busy && affordable)
            .text(if busy {
                "Buying...".to_string()
            } else if affordable {
                format!("Buy for {}", item.price)
            } else {
                format!("{} coins", item.price)
            })
            .on_press(move |_| act("buy", slot.clone(), id.clone(), name.clone()))
            .into_element()
    };

    rect()
        .vertical()
        .width(Size::px(190.))
        .padding(Gaps::new_all(14.))
        .spacing(8.)
        .cross_align(Alignment::Center)
        .background(colors::card())
        .corner_radius(rounded(12.))
        .border(border_all_color(if equipped { 2. } else { 1. }, if equipped { colors::brand() } else { colors::component_border() }))
        .child(preview(item))
        .child(
            label()
                .text(item.name.clone())
                .font_size(text_size(15.))
                .font_weight(FontWeight::BOLD)
                .color(colors::fg_primary()),
        )
        .child(
            label()
                .text(item.description.clone())
                .width(Size::fill())
                .text_align(TextAlign::Center)
                .font_size(text_size(12.))
                .color(colors::fg_secondary()),
        )
        .child(action)
        .into_element()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn item(id: &str, slot: &str, name: &str) -> StoreItem {
        StoreItem { id: id.into(), slot: slot.into(), name: name.into(), price: 300, description: String::new(), owned: false }
    }

    #[test]
    fn search_filters_by_name_in_the_tab() {
        let items = vec![
            item("wings_bat", "back", "Night Bat Wings"),
            item("pack_radio", "back", "Retro Radio"),
            item("pet_bat", "pet", "Pocket Bat"),
        ];
        let ids = |v: Vec<StoreItem>| v.into_iter().map(|i| i.id).collect::<Vec<_>>();
        assert_eq!(ids(visible_items(&items, "back", "")), ["wings_bat", "pack_radio"]);
        assert_eq!(ids(visible_items(&items, "back", "  BAT ")), ["wings_bat"]);
        assert!(visible_items(&items, "face", "").is_empty());
    }

    #[test]
    fn equipped_knows_the_new_slots() {
        let e: rclient_net::Equipped =
            serde_json::from_str(r#"{"cape":"gold","hat":"none","aura":"none","boots":"none","pet":"pet_fox"}"#).unwrap();
        assert_eq!(e.get("pet"), "pet_fox");
        assert_eq!(e.get("back"), "none");
        assert_eq!(e.get("emote"), "none");
    }
}
