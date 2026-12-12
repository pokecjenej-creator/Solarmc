//! Solar Client Cosmetics Store: spend Solar coins (earned by playing and inviting friends) on capes,
//! hats, auras and boot trails. Every Solar Client player sees them in game (the mod asks the server).

use freya::prelude::*;

use super::shop_rotation::{self, Rarity};
use crate::components::{AssetImage, Button, Icon, IconType, ScrollArea, Segment, SegmentedControl, TextInput};
use crate::rclient_net::{self, Equipped, Offer, OfferItem, Store, StoreItem};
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
                            line = line.child(item_card(item, store.coins, equipped, is_busy, None, act));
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
/// This week's offer items that are in the store, each with its store entry (at the offer price).
fn offer_entries(store: &Store) -> Vec<(StoreItem, OfferItem)> {
    let Some(offer) = &store.offer else { return Vec::new() };
    offer
        .items
        .iter()
        .filter_map(|o| store.items.iter().find(|i| i.id == o.id).map(|i| (StoreItem { price: o.price, ..i.clone() }, o.clone())))
        .collect()
}

/// Items on offer cost the offer price everywhere in the store.
fn with_offer_prices(store: &mut Store) {
    let Some(offer) = store.offer.clone() else { return };
    for item in &mut store.items {
        if let Some(o) = offer.items.iter().find(|o| o.id == item.id) {
            item.price = o.price;
        }
    }
}

fn deal_of<'a>(store: &'a Store, id: &str) -> Option<&'a OfferItem> {
    store.offer.as_ref()?.items.iter().find(|o| o.id == id)
}

#[derive(Clone, Copy, PartialEq)]
enum StoreView {
    Shop,
    Collections,
    All,
}

impl StoreView {
    fn label(self) -> &'static str {
        match self {
            StoreView::Shop => "Hourly Shop",
            StoreView::Collections => "Collections",
            StoreView::All => "All items",
        }
    }
}

/// The 1.0.47 collections: id, title and what they are about.
const COLLECTIONS: [(&str, &str, &str); 4] = [
    ("mythic", "Mythic Realms", "Dragons, knights, runes and old magic."),
    ("neon", "Neon Future", "Neon lights, chrome, drones and robots."),
    ("nature", "Wild Nature", "Animals, forests, deserts and the arctic."),
    ("sweet", "Sweet Party", "Cake, candy, balloons and the dance floor."),
];

fn collection_title(id: &str) -> Option<&'static str> {
    COLLECTIONS.iter().find(|c| c.0 == id).map(|c| c.1)
}

fn rarity_color(r: Rarity) -> Color {
    match r {
        Rarity::Common => Color::from_rgb(170, 178, 190),
        Rarity::Rare => Color::from_rgb(86, 164, 255),
        Rarity::Epic => Color::from_rgb(190, 110, 255),
        Rarity::Legendary => Color::from_rgb(255, 190, 40),
    }
}

/// (id, normal price) of everything the Hourly Shop may show: what the store sells
/// (every item, on servers from before 1.0.47 that do not say).
fn shop_pool(items: &[StoreItem]) -> Vec<(String, u32)> {
    let sold: Vec<&StoreItem> = items.iter().filter(|i| i.buyable).collect();
    let list: Vec<&StoreItem> = if sold.is_empty() { items.iter().collect() } else { sold };
    list.into_iter().map(|i| (i.id.clone(), i.price)).collect()
}

/// The items of a collection: by slot (the store's tab order), rarest first, then by name.
fn collection_items(items: &[StoreItem], collection: &str) -> Vec<StoreItem> {
    let order = |slot: &str| SLOTS.iter().position(|(s, _)| *s == slot).unwrap_or(SLOTS.len());
    let mut out: Vec<StoreItem> = items.iter().filter(|i| i.collection == collection).cloned().collect();
    out.sort_by(|a, b| {
        order(&a.slot)
            .cmp(&order(&b.slot))
            .then(Rarity::of_price(b.price).cmp(&Rarity::of_price(a.price)))
            .then(a.name.cmp(&b.name))
    });
    out
}

/// Cards four to a row.
fn card_grid(items: &[StoreItem], store: &Store, busy: Option<&str>, act: impl Fn(&'static str, String, String, String) + Clone + 'static) -> Rect {
    let mut grid = rect().vertical().width(Size::fill()).spacing(16.);
    for row in items.chunks(4) {
        let mut line = rect().horizontal().spacing(16.);
        for item in row {
            let equipped = store.equipped.get(&item.slot) == item.id;
            line = line.child(item_card(item, store.coins, equipped, busy == Some(item.id.as_str()), deal_of(store, &item.id), act.clone()));
        }
        grid = grid.child(line);
    }
    grid
}

/// "New items in 23:41", ticking every second (its own component so only the pill redraws).
#[derive(PartialEq)]
struct ShopCountdown;

impl Component for ShopCountdown {
    fn render(&self) -> impl IntoElement {
        let mut tick = use_state(|| 0u64);
        use_hook(move || {
            spawn(async move {
                loop {
                    tokio::time::sleep(std::time::Duration::from_secs(1)).await;
                    *tick.write() += 1;
                }
            });
        });
        let _ = *tick.read();
        rect()
            .horizontal()
            .spacing(6.)
            .cross_align(Alignment::Center)
            .padding(Gaps::new(6., 14., 6., 14.))
            .corner_radius(rounded(999.))
            .background(colors::with_alpha(colors::brand(), 40))
            .child(Icon::new(IconType::ClockRewind).size(14.).color(colors::brand()))
            .child(
                label()
                    .text(format!("New items in {}", shop_rotation::countdown(chrono::Utc::now())))
                    .font_size(text_size(13.))
                    .font_weight(FontWeight::BOLD)
                    .color(colors::brand()),
            )
    }
}

fn shop_header() -> Element {
    let mut legend = rect().horizontal().spacing(8.).cross_align(Alignment::Center);
    for r in [Rarity::Common, Rarity::Rare, Rarity::Epic, Rarity::Legendary] {
        legend = legend.child(badge(r.label(), colors::with_alpha(rarity_color(r), 40), rarity_color(r)));
    }
    rect()
        .vertical()
        .width(Size::fill())
        .padding(Gaps::new_all(18.))
        .spacing(12.)
        .corner_radius(rounded(18.))
        .background(
            LinearGradient::new()
                .angle(100.)
                .stop((Color::from_af32rgb(0.30, 255, 150, 40), 0.))
                .stop((Color::from_af32rgb(0.16, 190, 110, 255), 60.))
                .stop((Color::from_af32rgb(0.06, 86, 164, 255), 100.)),
        )
        .border(border_all_color(1., colors::with_alpha(colors::brand(), 110)))
        .child(
            rect()
                .horizontal()
                .width(Size::fill())
                .cross_align(Alignment::Center)
                .main_align(Alignment::SpaceBetween)
                .child(
                    rect()
                        .vertical()
                        .spacing(3.)
                        .child(
                            rect()
                                .horizontal()
                                .spacing(10.)
                                .cross_align(Alignment::Center)
                                .child(Icon::new(IconType::Colors).size(20.).color(colors::brand()))
                                .child(label().text("HOURLY SHOP").font_size(text_size(18.)).font_weight(FontWeight::BOLD).color(colors::brand())),
                        )
                        .child(label().text("200 items, 50 of them new every hour. Each item stays 4 hours - the rarer it is, the less often it shows up.").font_size(text_size(12.)).color(colors::fg_secondary())),
                )
                .child(ShopCountdown),
        )
        .child(legend)
        .into_element()
}

fn row_title(hours_left: u8, count: usize) -> Element {
    let (title, hint) = match hours_left {
        4 => ("Just in", "here for 4 hours"),
        3 => ("Fresh", "3 more hours"),
        2 => ("Still here", "2 more hours"),
        _ => ("Last chance", "gone at the next hour"),
    };
    rect()
        .horizontal()
        .spacing(10.)
        .cross_align(Alignment::Center)
        .child(label().text(title).font_size(text_size(17.)).font_weight(FontWeight::BOLD).color(if hours_left == 1 { colors::danger() } else { colors::fg_primary() }))
        .child(label().text(format!("{hint} - {count} items")).font_size(text_size(12.)).color(colors::fg_secondary()))
        .into_element()
}

fn shop_view(store: &Store, pool: &[(String, u32)], busy: Option<&str>, act: impl Fn(&'static str, String, String, String) + Clone + 'static) -> Element {
    let slots = shop_rotation::shop(pool, shop_rotation::hour_of(chrono::Utc::now()));
    let mut col = rect().vertical().width(Size::fill()).spacing(16.).child(shop_header());
    if slots.is_empty() {
        return col.child(note("The shop is empty right now.")).into_element();
    }
    for hours in (1..=shop_rotation::ROWS as u8).rev() {
        let items: Vec<StoreItem> = slots
            .iter()
            .filter(|s| s.hours_left == hours)
            .filter_map(|s| store.items.iter().find(|i| i.id == s.id).cloned())
            .collect();
        if !items.is_empty() {
            col = col.child(row_title(hours, items.len())).child(card_grid(&items, store, busy, act.clone()));
        }
    }
    col.into_element()
}

fn collections_view(store: &Store, mut current: State<&'static str>, busy: Option<&str>, act: impl Fn(&'static str, String, String, String) + Clone + 'static) -> Element {
    let pick = *current.read();
    let mut chips = rect().horizontal().spacing(8.);
    for (id, title, _) in COLLECTIONS {
        let b = Button::new().text(title).on_press(move |_| current.set(id));
        chips = chips.child(if id == pick { b.primary() } else { b.secondary() });
    }
    let (_, title, about) = COLLECTIONS.iter().find(|c| c.0 == pick).copied().unwrap_or(COLLECTIONS[0]);
    let items = collection_items(&store.items, pick);
    let owned = items.iter().filter(|i| i.owned).count();
    let head = rect()
        .vertical()
        .width(Size::fill())
        .padding(Gaps::new_all(18.))
        .spacing(4.)
        .corner_radius(rounded(18.))
        .background(colors::card())
        .border(border_all_color(1., colors::component_border()))
        .child(label().text(title).font_size(text_size(22.)).font_weight(FontWeight::BOLD).color(colors::fg_primary()))
        .child(label().text(about).font_size(text_size(13.)).color(colors::fg_secondary()))
        .child(label().text(format!("{} items - you own {owned}", items.len())).font_size(text_size(12.)).font_weight(FontWeight::BOLD).color(colors::brand()));
    let body: Element = if items.is_empty() {
        note("This collection comes with the next server update.")
    } else {
        card_grid(&items, store, busy, act).into_element()
    };
    rect().vertical().width(Size::fill()).spacing(16.).child(chips).child(head).child(body).into_element()
}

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
        let view = use_state(|| StoreView::Shop);
        let collection = use_state(|| "mythic");
        // the Hourly Shop moves on at every full hour
        let mut hour_tick = use_state(|| 0u64);
        use_hook(move || {
            spawn(async move {
                loop {
                    let secs = 3600 - chrono::Utc::now().timestamp().rem_euclid(3600) + 1;
                    tokio::time::sleep(std::time::Duration::from_secs(secs as u64)).await;
                    *hour_tick.write() += 1;
                }
            });
        });
        let _ = *hour_tick.read();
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
            Some(Ok(mut store)) => {
                // rarity and the shop come from the normal prices, before this week's offer
                let pool = shop_pool(&store.items);
                with_offer_prices(&mut store);
                let current = *tab.read();
                let items = visible_items(&store.items, current, &search.read());
                let equipped = store.equipped.get(current).to_string();

                let mut tabs = rect().horizontal().spacing(8.).cross_align(Alignment::Center);
                for (slot, label) in SLOTS {
                    let b = Button::new().text(label).on_press(move |_| tab.set(slot));
                    tabs = tabs.child(if slot == current { b.primary() } else { b.secondary() });
                }
                tabs = tabs.child(rect().width(Size::px(200.)).child(TextInput::new(search).placeholder("Search")));

                let mut grid = card_grid(&items, &store, busy.read().as_deref(), act);
                if items.is_empty() {
                    grid = grid.child(note("Nothing here matches your search."));
                }

                let take_off: Option<Element> = (equipped != "none" && current != "cape" && current != "emote").then(|| {
                    let slot = current.to_string();
                    Button::new()
                        .ghost()
                        .text("Take it off")
                        .on_press(move |_| act("equip", slot.clone(), "none".into(), String::new()))
                        .into_element()
                });

                let mut views = SegmentedControl::new(view).height(34.);
                for v in [StoreView::Shop, StoreView::Collections, StoreView::All] {
                    views = views.segment(Segment::new(v).label(v.label()));
                }
                let page: Element = match *view.read() {
                    StoreView::Shop => shop_view(&store, &pool, busy.read().as_deref(), act),
                    StoreView::Collections => collections_view(&store, collection, busy.read().as_deref(), act),
                    StoreView::All => rect().vertical().width(Size::fill()).spacing(18.).child(tabs).child(grid).maybe_child(take_off).into_element(),
                };

                rect()
                    .vertical()
                    .width(Size::fill())
                    .spacing(18.)
                    .child(balance_card(&store))
                    .maybe_child(offer_section(&store, busy.read().as_deref(), act))
                    .child(views)
                    .child(page)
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

/// "WEEKLY OFFER" with a countdown and the discounted items; None without an offer.
fn offer_section(store: &Store, busy: Option<&str>, act: impl Fn(&'static str, String, String, String) + Clone + 'static) -> Option<Element> {
    let entries = offer_entries(store);
    let offer = store.offer.as_ref()?;
    if entries.is_empty() {
        return None;
    }
    let ends = chrono::DateTime::parse_from_rfc3339(&offer.ends_at).ok().map(|d| d.with_timezone(&chrono::Utc));
    let left = ends.and_then(|e| super::home::countdown(chrono::Utc::now(), e));
    let mut row = rect().horizontal().spacing(16.);
    for (item, deal) in &entries {
        let equipped = store.equipped.get(&item.slot) == item.id;
        row = row.child(item_card(item, store.coins, equipped, busy == Some(item.id.as_str()), Some(deal), act.clone()));
    }
    Some(
        rect()
            .vertical()
            .width(Size::fill())
            .padding(Gaps::new_all(16.))
            .spacing(14.)
            .corner_radius(rounded(18.))
            .background(
                LinearGradient::new()
                    .angle(90.)
                    .stop((colors::with_alpha(colors::brand(), 34), 0.))
                    .stop((colors::with_alpha(colors::brand(), 6), 100.)),
            )
            .border(border_all_color(1., colors::with_alpha(colors::brand(), 110)))
            .child(
                rect()
                    .horizontal()
                    .width(Size::fill())
                    .cross_align(Alignment::Center)
                    .main_align(Alignment::SpaceBetween)
                    .child(
                        rect()
                            .horizontal()
                            .spacing(10.)
                            .cross_align(Alignment::Center)
                            .child(Icon::new(IconType::Announcement01).size(18.).color(colors::brand()))
                            .child(label().text("WEEKLY OFFER").font_size(text_size(15.)).font_weight(FontWeight::BOLD).color(colors::brand()))
                            .child(label().text("New items every Monday").font_size(text_size(12.)).color(colors::fg_secondary())),
                    )
                    .maybe_child(left.map(|left| {
                        rect()
                            .horizontal()
                            .spacing(6.)
                            .cross_align(Alignment::Center)
                            .padding(Gaps::new(5., 12., 5., 12.))
                            .corner_radius(rounded(999.))
                            .background(colors::with_alpha(colors::brand(), 40))
                            .child(Icon::new(IconType::ClockRewind).size(13.).color(colors::brand()))
                            .child(label().text(format!("Ends in {left}")).font_size(text_size(12.)).font_weight(FontWeight::BOLD).color(colors::brand()))
                            .into_element()
                    })),
            )
            .child(row)
            .into_element(),
    )
}

fn note(text: &str) -> Element {
    label()
        .text(text.to_string())
        .font_size(text_size(14.))
        .color(colors::fg_secondary())
        .into_element()
}

/// A small rounded pill, e.g. "+60 / hour played", on the balance banner.
fn earn_chip(text: String) -> Rect {
    rect()
        .padding(Gaps::new(6., 12., 6., 12.))
        .corner_radius(rounded(999.))
        .background(Color::from_af32rgb(0.14, 0, 0, 0))
        .border(border_all_color(1., Color::from_af32rgb(0.35, 255, 243, 196)))
        .child(
            label()
                .text(text)
                .font_size(text_size(12.5))
                .font_weight(FontWeight::BOLD)
                .color(Color::from_rgb(255, 243, 196)),
        )
}

fn balance_card(store: &Store) -> Element {
    // sunrise banner: the coin total large on the left, how you earn on the right
    rect()
        .horizontal()
        .width(Size::fill())
        .cross_align(Alignment::Center)
        .main_align(Alignment::SpaceBetween)
        .padding(Gaps::new(20., 24., 20., 24.))
        .spacing(16.)
        .corner_radius(rounded(16.))
        .background(
            LinearGradient::new()
                .angle(90.)
                .stop((Color::from_rgb(58, 20, 46), 0.))
                .stop((Color::from_rgb(120, 40, 40), 55.))
                .stop((Color::from_rgb(255, 122, 26), 100.)),
        )
        .border(border_all_color(1., colors::with_alpha(colors::brand(), 150)))
        .shadow(Shadow::from((0., 10., 30., -6., Color::from_af32rgb(0.5, 255, 122, 26))))
        .child(
            rect()
                .horizontal()
                .spacing(14.)
                .cross_align(Alignment::Center)
                .child(
                    // the coin, glowing
                    rect()
                        .center()
                        .corner_radius(rounded(999.))
                        .shadow(Shadow::from((0., 0., 24., 2., Color::from_af32rgb(0.6, 255, 200, 40))))
                        .child(AssetImage::new("solar-logo.png", 52.)),
                )
                .child(
                    rect()
                        .vertical()
                        .child(
                            label()
                                .text(format!("{}", store.coins))
                                .font_size(text_size(34.))
                                .font_weight(FontWeight::BOLD)
                                .color(Color::WHITE),
                        )
                        .child(
                            label()
                                .text("Solar coins")
                                .font_size(text_size(13.))
                                .font_weight(FontWeight::BOLD)
                                .color(Color::from_af32rgb(0.85, 255, 243, 196)),
                        ),
                ),
        )
        .child(
            rect()
                .vertical()
                .spacing(8.)
                .cross_align(Alignment::End)
                .child(earn_chip(format!("+{} / hour played", store.coins_per_hour)))
                .child(earn_chip(format!("+{} / friend invited", store.coins_per_invite))),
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

/// A small status pill, e.g. "WEARING" or "OWNED".
fn badge(text: &str, fill: Color, fg: Color) -> Rect {
    rect()
        .padding(Gaps::new(4., 9., 4., 9.))
        .corner_radius(rounded(999.))
        .background(fill)
        .border(border_all_color(1., Color::from_af32rgb(0.5, 0, 0, 0)))
        .shadow(Shadow::from((0., 2., 8., 0., Color::from_af32rgb(0.55, 0, 0, 0))))
        .child(
            label()
                .text(text.to_string())
                .font_size(text_size(10.))
                .font_weight(FontWeight::BOLD)
                .color(fg),
        )
}

/// The preview art on a soft gradient tile tinted with the item's colour, with a wearing/owned badge on top.
fn preview_tile(item: &StoreItem, equipped: bool, off: Option<u32>) -> Rect {
    let color = effect_color(&item.id);
    let badge_el: Option<Rect> = if equipped {
        Some(badge("WEARING", Color::from_af32rgb(0.92, 30, 14, 6), colors::brand()))
    } else if item.owned {
        Some(badge("OWNED", Color::from_af32rgb(0.92, 20, 80, 50), Color::from_rgb(150, 240, 190)))
    } else {
        None
    };
    rect()
        .width(Size::fill())
        .height(Size::px(132.))
        .corner_radius(rounded(12.))
        .main_align(Alignment::Center)
        .cross_align(Alignment::Center)
        .overflow(Overflow::Clip)
        .background(
            LinearGradient::new()
                .angle(125.)
                .stop((colors::with_alpha(color, 48), 0.))
                .stop((Color::from_af32rgb(0.25, 0, 0, 0), 100.)),
        )
        .child(preview(item))
        // badge overlay: fills the tile on a higher layer, pinned top-right by alignment (not offsets)
        .maybe_child(badge_el.map(|b| {
            rect()
                .width(Size::fill())
                .height(Size::fill())
                .position(Position::new_absolute())
                .layer(Layer::Relative(5))
                .padding(Gaps::new_all(8.))
                .main_align(Alignment::Start)
                .cross_align(Alignment::End)
                .child(b)
                .into_element()
        }))
        // the offer's "-30 %", top-left so it never covers WEARING / OWNED
        .maybe_child(off.map(|off| {
            rect()
                .width(Size::fill())
                .height(Size::fill())
                .position(Position::new_absolute())
                .layer(Layer::Relative(5))
                .padding(Gaps::new_all(8.))
                .main_align(Alignment::Start)
                .cross_align(Alignment::Start)
                .child(badge(&format!("-{off} %"), Color::from_rgb(255, 122, 26), Color::from_rgb(40, 12, 4)))
                .into_element()
        }))
}

fn item_card(
    item: &StoreItem,
    coins: i64,
    equipped: bool,
    busy: bool,
    deal: Option<&OfferItem>,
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

    let mut card = rect()
        .vertical()
        .width(Size::px(196.))
        .padding(Gaps::new_all(12.))
        .spacing(9.)
        .cross_align(Alignment::Center)
        .background(colors::card())
        .corner_radius(rounded(16.))
        .border(border_all_color(if equipped { 2. } else { 1. }, if equipped { colors::brand() } else { colors::component_border() }));
    if equipped {
        card = card.shadow(Shadow::from((0., 8., 26., -6., colors::with_alpha(colors::brand(), 150))));
    }
    let rarity = Rarity::of_price(deal.map(|d| d.was).unwrap_or(item.price));
    let tag = match collection_title(&item.collection) {
        Some(c) => format!("{} - {c}", rarity.label()),
        None => rarity.label().to_string(),
    };
    card.child(preview_tile(item, equipped, deal.map(|d| d.off)))
        .child(
            label()
                .text(item.name.clone())
                .max_lines(1)
                .font_size(text_size(15.))
                .font_weight(FontWeight::BOLD)
                .color(colors::fg_primary()),
        )
        .child(label().text(tag).max_lines(1).font_size(text_size(10.)).font_weight(FontWeight::BOLD).color(rarity_color(rarity)))
        .child(match deal.filter(|_| !item.owned) {
            // on offer: what it normally costs instead of the description
            Some(d) => label()
                .text(format!("Normally {} coins", d.was))
                .width(Size::fill())
                .height(Size::px(32.))
                .text_align(TextAlign::Center)
                .font_size(text_size(12.))
                .font_weight(FontWeight::BOLD)
                .color(colors::brand()),
            None => label()
                .text(item.description.clone())
                .width(Size::fill())
                .height(Size::px(32.))
                .max_lines(2)
                .text_align(TextAlign::Center)
                .font_size(text_size(12.))
                .color(colors::fg_secondary()),
        })
        .child(action)
        .into_element()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn item(id: &str, slot: &str, name: &str) -> StoreItem {
        StoreItem { id: id.into(), slot: slot.into(), name: name.into(), price: 300, description: String::new(), owned: false, collection: String::new(), buyable: true }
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

#[cfg(test)]
mod shot {
    use super::*;

    fn si(id: &str, slot: &str, name: &str, price: u32, desc: &str, owned: bool) -> StoreItem {
        StoreItem { id: id.into(), slot: slot.into(), name: name.into(), price, description: desc.into(), owned, collection: String::new(), buyable: true }
    }

    fn fake() -> Store {
        Store {
            coins: 1840,
            coins_per_hour: 60,
            coins_per_invite: 500,
            equipped: serde_json::from_str(r#"{"cape":"gold","hat":"none","aura":"aura_galaxy","boots":"none","back":"none","face":"none","pet":"none"}"#).unwrap(),
            items: vec![
                si("gold", "cape", "Gold", 800, "A cape of pure sunrise gold.", true),
                si("halo_sun", "hat", "Sun Halo", 600, "A ring of warm light above your head.", true),
                si("aura_galaxy", "aura", "Galaxy Aura", 900, "A swirl of stars follows you.", true),
                si("boots_flame", "boots", "Flame Boots", 500, "Leave embers where you step.", false),
                si("wizard_hat", "hat", "Wizard Hat", 450, "For the arcane of heart.", false),
                si("aura_cherry", "aura", "Cherry Aura", 700, "Soft petals drift around you.", false),
                si("crown_flame", "hat", "Flame Crown", 1200, "A crown that burns.", false),
                si("boots_snow", "boots", "Snow Boots", 400, "Frost trails behind you.", false),
            ],
            offer: Some(Offer {
                week: "2026-12-07".into(),
                ends_at: "2026-12-14T00:00:00.000Z".into(),
                items: vec![
                    OfferItem { id: "crown_flame".into(), price: 840, was: 1200, off: 30 },
                    OfferItem { id: "aura_cherry".into(), price: 530, was: 700, off: 25 },
                    OfferItem { id: "boots_snow".into(), price: 320, was: 400, off: 20 },
                    OfferItem { id: "gone".into(), price: 1, was: 2, off: 50 },
                ],
            }),
        }
    }

    #[test]
    fn the_offer_lists_known_items_with_their_store_entry() {
        let store = fake();
        let entries = offer_entries(&store);
        let ids: Vec<_> = entries.iter().map(|(item, o)| (item.id.as_str(), o.off)).collect();
        assert_eq!(ids, [("crown_flame", 30), ("aura_cherry", 25), ("boots_snow", 20)]);
        // the store entry already carries the offer price
        assert_eq!(entries[0].0.price, 840);
        assert!(offer_entries(&Store { offer: None, ..fake() }).is_empty());
    }

    #[test]
    fn offer_prices_apply_to_the_whole_store() {
        let mut store = fake();
        with_offer_prices(&mut store);
        let price = |id: &str| store.items.iter().find(|i| i.id == id).unwrap().price;
        assert_eq!(price("crown_flame"), 840);
        assert_eq!(price("boots_snow"), 320);
        assert_eq!(price("wizard_hat"), 450);
    }

    fn app() -> impl IntoElement {
        crate::hooks::use_provide_station(crate::state::AppState::default);
        let mut store = fake();
        with_offer_prices(&mut store);
        let act = |_: &'static str, _: String, _: String, _: String| {};
        let mut grid = rect().vertical().width(Size::fill()).spacing(16.);
        for row in store.items.chunks(4) {
            let mut line = rect().horizontal().spacing(16.);
            for item in row {
                line = line.child(item_card(item, store.coins, store.equipped.get(&item.slot) == item.id, false, deal_of(&store, &item.id), act));
            }
            grid = grid.child(line);
        }
        let mut tabs = rect().horizontal().spacing(8.).cross_align(Alignment::Center);
        for (slot, lbl) in SLOTS {
            let b = Button::new().text(lbl);
            tabs = tabs.child(if slot == "cape" { b.primary() } else { b.secondary() });
        }
        rect()
            .vertical()
            .width(Size::fill())
            .height(Size::fill())
            .background(colors::page())
            .padding(Gaps::new_all(32.))
            .spacing(18.)
            .child(label().text("Cosmetics Store").font_size(text_size(32.)).font_weight(FontWeight::BOLD).color(colors::fg_primary()))
            .child(balance_card(&store))
            .maybe_child(offer_section(&store, None, act))
            .child(tabs)
            .child(grid)
    }

    #[test]
    fn the_shop_only_offers_what_the_store_sells() {
        let mut store = fake();
        store.items[0].buyable = false;
        let pool = shop_pool(&store.items);
        assert_eq!(pool.len(), store.items.len() - 1);
        assert!(!pool.iter().any(|(id, _)| id == "gold"));
        // old servers do not say what is sold: everything is
        for i in &mut store.items {
            i.buyable = false;
        }
        assert_eq!(shop_pool(&store.items).len(), store.items.len());
    }

    #[test]
    fn collections_sort_by_slot_then_rarity() {
        let mut items = fake().items;
        for i in &mut items {
            i.collection = "mythic".into();
        }
        items[0].collection = "neon".into();
        let sorted = collection_items(&items, "mythic");
        let got: Vec<&str> = sorted.iter().map(|i| i.id.as_str()).collect();
        assert_eq!(got, ["crown_flame", "halo_sun", "wizard_hat", "aura_galaxy", "aura_cherry", "boots_flame", "boots_snow"]);
        assert_eq!(collection_title("sweet"), Some("Sweet Party"));
        assert_eq!(collection_title(""), None);
    }

    /// Every item of the real catalog, as the store sends it (some owned).
    fn real_store() -> Store {
        let path = std::path::Path::new(env!("CARGO_MANIFEST_DIR")).join("../../../Rclient/cosmetics/catalog.json");
        let items: Vec<serde_json::Value> = serde_json::from_str(&std::fs::read_to_string(path).unwrap()).unwrap();
        let items = items
            .iter()
            .enumerate()
            .map(|(n, v)| StoreItem {
                id: v["id"].as_str().unwrap().into(),
                slot: v["slot"].as_str().unwrap().into(),
                name: v["name"].as_str().unwrap().into(),
                price: v["price"].as_u64().unwrap() as u32,
                description: v["description"].as_str().unwrap().into(),
                owned: n % 37 == 0,
                collection: v["collection"].as_str().unwrap_or("").into(),
                buyable: true,
            })
            .collect();
        Store { items, offer: None, ..fake() }
    }

    fn page(body: Element, view: StoreView) -> impl IntoElement {
        let v = use_state(move || view);
        let mut views = SegmentedControl::new(v).height(34.);
        for s in [StoreView::Shop, StoreView::Collections, StoreView::All] {
            views = views.segment(Segment::new(s).label(s.label()));
        }
        rect()
            .vertical()
            .width(Size::fill())
            .height(Size::fill())
            .background(colors::page())
            .padding(Gaps::new_all(32.))
            .spacing(18.)
            .child(label().text("Cosmetics Store").font_size(text_size(32.)).font_weight(FontWeight::BOLD).color(colors::fg_primary()))
            .child(views)
            .child(body)
    }

    fn shop_app() -> impl IntoElement {
        crate::hooks::use_provide_station(crate::state::AppState::default);
        let store = real_store();
        let act = |_: &'static str, _: String, _: String, _: String| {};
        page(shop_view(&store, &shop_pool(&store.items), None, act), StoreView::Shop)
    }

    fn collections_app() -> impl IntoElement {
        crate::hooks::use_provide_station(crate::state::AppState::default);
        let store = real_store();
        let act = |_: &'static str, _: String, _: String, _: String| {};
        let current = use_state(|| "mythic");
        page(collections_view(&store, current, None, act), StoreView::Collections)
    }

    /// `SOLAR_SHOP_PNG=shop.png SOLAR_COLLECTION_PNG=col.png cargo test -p oneclient_app --lib shop_shot -- --ignored`
    #[test]
    #[ignore]
    fn shop_shot() {
        use freya_testing::prelude::*;
        // the countdown pill ticks on a tokio timer
        let rt = tokio::runtime::Runtime::new().unwrap();
        let _guard = rt.enter();
        let mut test = TestingRunner::new(shop_app as fn() -> _, Size2D::new(980., 1400.), |_| {}, 1.0).0;
        test.poll(std::time::Duration::from_millis(16), std::time::Duration::from_millis(500));
        test.render_to_file(std::env::var("SOLAR_SHOP_PNG").expect("SOLAR_SHOP_PNG"));
        let mut test = TestingRunner::new(collections_app as fn() -> _, Size2D::new(980., 1400.), |_| {}, 1.0).0;
        test.poll(std::time::Duration::from_millis(16), std::time::Duration::from_millis(500));
        test.render_to_file(std::env::var("SOLAR_COLLECTION_PNG").expect("SOLAR_COLLECTION_PNG"));
    }

    #[test]
    #[ignore]
    fn store_shot() {
        let path = std::env::var("SOLAR_STORE_PNG").expect("SOLAR_STORE_PNG");
        use freya_testing::prelude::*;
        let mut test = TestingRunner::new(app as fn() -> _, Size2D::new(980., 1560.), |_| {}, 1.0).0;
        test.poll(std::time::Duration::from_millis(16), std::time::Duration::from_millis(400));
        test.render_to_file(path);
    }
}
