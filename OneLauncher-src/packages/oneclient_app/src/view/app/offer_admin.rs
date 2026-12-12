//! Solar: Admin card for the store's weekly offer (server: offer.ts, admin_offer / admin_offer_set).

use freya::prelude::*;

use crate::components::{Button, Dropdown};
use crate::rclient_net::{self, AdminOffer};
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;

const MAX_ITEMS: usize = 8;

/// The offer price for `was` coins at `off` percent, rounded like the server does.
#[must_use]
pub fn offer_price(was: u32, off: u32) -> u32 {
    ((f64::from(was) * f64::from(100 - off.min(100)) / 1000.).round() as u32) * 10
}

/// Changes one item's discount by `delta` points, kept between 5 and 90 %.
pub fn nudge(draft: &mut [(String, u32)], id: &str, delta: i32) {
    if let Some((_, off)) = draft.iter_mut().find(|(i, _)| i == id) {
        *off = (*off as i32 + delta).clamp(5, 90) as u32;
    }
}

/// Adds an item at 25 % off; false when it is already in or the offer is full.
pub fn add(draft: &mut Vec<(String, u32)>, id: &str) -> bool {
    if draft.len() >= MAX_ITEMS || draft.iter().any(|(i, _)| i == id) {
        return false;
    }
    draft.push((id.to_string(), 25));
    true
}

#[derive(PartialEq)]
pub struct OfferAdminCard;

impl Component for OfferAdminCard {
    fn render(&self) -> impl IntoElement {
        let mut data = use_state(|| None::<Result<AdminOffer, String>>);
        let mut draft = use_state(Vec::<(String, u32)>::new);
        let mut pick = use_state(|| 0usize);
        let mut status = use_state(|| None::<(bool, String)>);

        // the editor starts from what players see this week
        let mut load = move |r: Result<AdminOffer, String>| {
            if let Ok(a) = &r {
                draft.set(a.offer.items.iter().map(|i| (i.id.clone(), i.off)).collect());
            }
            data.set(Some(r));
        };
        use_hook(move || {
            spawn(async move { load(rclient_net::admin_offer().await) });
        });
        let save = move |items: Vec<(String, u32)>| {
            let back_to_auto = items.is_empty();
            spawn(async move {
                match rclient_net::admin_offer_set(items).await {
                    Ok(a) => {
                        status.set(Some((
                            true,
                            if back_to_auto { "Back to the automatic offer." } else { "Saved: players see it the next time they open the store." }.to_string(),
                        )));
                        load(Ok(a));
                    }
                    Err(e) => status.set(Some((false, e))),
                }
            });
        };

        let body: Element = match data.read().clone() {
            None => note("Loading the offer..."),
            Some(Err(e)) => note(&e),
            Some(Ok(a)) => {
                let name_of = |id: &str| a.items.iter().find(|i| i.id == id).map_or(id.to_string(), |i| i.name.clone());
                let price_of = |id: &str| a.items.iter().find(|i| i.id == id).map_or(0, |i| i.price);
                let mut rows = rect().vertical().width(Size::fill()).spacing(6.);
                let current = draft.read().clone();
                if current.is_empty() {
                    rows = rows.child(note("No items: saving an empty offer goes back to the automatic one."));
                }
                for (id, off) in current {
                    let was = price_of(&id);
                    let (down, up, gone) = (id.clone(), id.clone(), id.clone());
                    rows = rows.child(
                        rect()
                            .horizontal()
                            .width(Size::fill())
                            .content(Content::Flex)
                            .spacing(10.)
                            .cross_align(Alignment::Center)
                            .padding(Gaps::new_symmetric(8., 12.))
                            .corner_radius(rounded(8.))
                            .background(colors::component_bg())
                            .child(label().text(name_of(&id)).width(Size::flex(1.)).font_weight(FontWeight::SEMI_BOLD).color(colors::fg_primary()))
                            .child(label().text(format!("{was} → {} coins", offer_price(was, off))).width(Size::px(150.)).color(colors::fg_secondary()))
                            .child(Button::new().ghost().small().text("-5").on_press(move |_| nudge(&mut draft.write(), &down, -5)))
                            .child(label().text(format!("{off} % off")).width(Size::px(70.)).text_align(TextAlign::Center).font_weight(FontWeight::BOLD).color(colors::brand()))
                            .child(Button::new().ghost().small().text("+5").on_press(move |_| nudge(&mut draft.write(), &up, 5)))
                            .child(Button::new().ghost().small().text("Remove").on_press(move |_| draft.write().retain(|(i, _)| *i != gone))),
                    );
                }
                let names: Vec<String> = a.items.iter().map(|i| format!("{} ({} coins)", i.name, i.price)).collect();
                let chosen = a.items.get(*pick.read()).cloned();
                let adding = chosen.as_ref().map(|i| i.id.clone());
                rect()
                    .vertical()
                    .width(Size::fill())
                    .spacing(10.)
                    .child(
                        label()
                            .text(format!(
                                "Week of {} · {}",
                                a.offer.week,
                                if a.pinned { "your pick" } else { "automatic pick (changes every Monday)" }
                            ))
                            .font_size(text_size(13.))
                            .color(if a.pinned { colors::brand() } else { colors::fg_secondary() }),
                    )
                    .child(rows)
                    .child(
                        rect()
                            .horizontal()
                            .spacing(10.)
                            .cross_align(Alignment::Center)
                            .child(
                                Dropdown::new(chosen.map(|i| i.name).unwrap_or_else(|| "Item".into()), names)
                                    .width(Size::px(260.))
                                    .on_select(move |i: usize| pick.set(i)),
                            )
                            .child(Button::new().secondary().text("Add to offer").on_press(move |_| {
                                if let Some(id) = &adding
                                    && !add(&mut draft.write(), id)
                                {
                                    status.set(Some((false, format!("Already in the offer, or it has {MAX_ITEMS} items."))));
                                }
                            }))
                            .child(rect().width(Size::flex(1.)))
                            .child(Button::new().primary().text("Save for this week").on_press(move |_| save(draft.read().clone())))
                            .child(Button::new().ghost().text("Back to automatic").on_press(move |_| save(Vec::new()))),
                    )
                    .into_element()
            }
        };

        rect()
            .vertical()
            .width(Size::fill())
            .padding(Gaps::new_all(18.))
            .spacing(10.)
            .background(colors::card())
            .corner_radius(rounded(12.))
            .border(border_all_color(1., colors::component_border()))
            .child(
                label()
                    .text("WEEKLY OFFER  (discounted store items until Monday; automatic unless you save your own)")
                    .font_size(text_size(12.))
                    .font_weight(FontWeight::SEMI_BOLD)
                    .color(colors::fg_secondary()),
            )
            .maybe_child(status.read().clone().map(|(ok, text)| {
                label().text(text).font_size(text_size(13.)).color(if ok { colors::success() } else { colors::danger() }).into_element()
            }))
            .child(body)
    }
}

fn note(text: &str) -> Element {
    label().text(text.to_string()).font_size(text_size(13.)).color(colors::fg_secondary()).into_element()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_preview_price_matches_the_server() {
        // offer.ts: Math.round(price * (100 - off) / 1000) * 10
        assert_eq!(offer_price(1200, 30), 840);
        assert_eq!(offer_price(450, 25), 340);
        assert_eq!(offer_price(700, 25), 530);
    }

    #[test]
    fn discounts_stay_between_5_and_90() {
        let mut draft = vec![("a".to_string(), 30), ("b".to_string(), 85)];
        nudge(&mut draft, "a", -5);
        nudge(&mut draft, "b", 10);
        assert_eq!(draft, [("a".to_string(), 25), ("b".to_string(), 90)]);
        nudge(&mut draft, "a", -40);
        assert_eq!(draft[0].1, 5);
    }

    #[test]
    fn adding_skips_duplicates_and_stops_at_eight() {
        let mut draft = Vec::new();
        assert!(add(&mut draft, "a"));
        assert!(!add(&mut draft, "a"));
        for i in 0..10 {
            add(&mut draft, &format!("x{i}"));
        }
        assert_eq!(draft.len(), 8);
        assert_eq!(draft[0], ("a".to_string(), 25));
    }
}
