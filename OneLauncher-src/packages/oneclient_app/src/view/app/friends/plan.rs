//! Solar: plan a game with friends. The plan goes to each picked friend as a Solar chat message (a card
//! with "I'm in" in their launcher) and the launcher reminds you 10 minutes before and at the start.

use std::collections::BTreeSet;

use freya::prelude::*;

use crate::components::{Button, TextInput};
use crate::solar_extras::{self, Plan};
use crate::solar_social::{self as social, FriendEntry};
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;

use super::section;

fn chip(name: &str, on: bool) -> Rect {
    rect()
        .padding(Gaps::new(4., 10., 4., 10.))
        .corner_radius(rounded(12.))
        .background(if on { colors::brand() } else { colors::component_bg() })
        .child(label().text(name.to_string()).font_size(text_size(12.)).color(if on { colors::on_brand() } else { colors::fg_primary() }))
}

#[derive(PartialEq)]
pub struct PlanGame;

impl Component for PlanGame {
    fn render(&self) -> impl IntoElement {
        let mut open = use_state(|| false);
        let place = use_state(|| "mc.hypixel.net".to_string());
        let time = use_state(|| "19:00".to_string());
        let mut picked = use_state(BTreeSet::<String>::new);
        let mut status = use_state(|| None::<String>);
        let mut plans = use_state(Vec::<Plan>::new);
        use_hook(move || {
            spawn(async move { plans.set(tokio::task::spawn_blocking(solar_extras::load_plans).await.unwrap_or_default()) });
        });

        let upcoming = solar_extras::upcoming(&plans.read(), chrono::Utc::now());
        let mut col = rect().vertical().width(Size::fill()).spacing(8.).child(section("PLAY PLANS"));
        for p in &upcoming {
            let when = solar_extras::when_text(p.at.with_timezone(&chrono::Local), chrono::Local::now());
            let with = if p.with.is_empty() { String::new() } else { format!(" · with {}", p.with.join(", ")) };
            col = col.child(label().text(format!("{when} · {}{with}", p.place)).font_size(text_size(12.)).color(colors::fg_primary()));
        }

        if !*open.read() {
            return col
                .child(Button::new().secondary().small().text("Plan a game").on_press(move |_| open.set(true)))
                .maybe_child(status.read().clone().map(|s| label().text(s).font_size(text_size(12.)).color(colors::fg_secondary()).into_element()))
                .into_element();
        }

        let friends: Vec<FriendEntry> = social::client().and_then(|c| c.friends_snapshot()).map(|s| s.friends).unwrap_or_default();
        let mut chips = rect().horizontal().width(Size::fill()).spacing(6.);
        for f in friends.iter().take(12) {
            let on = picked.read().contains(&f.uuid);
            let uuid = f.uuid.clone();
            chips = chips.child(chip(&f.name, on).on_press(move |_| {
                let mut set = picked.write();
                if !set.remove(&uuid) {
                    set.insert(uuid.clone());
                }
            }));
        }

        let send = move |_| {
            let place_text = place.peek().trim().to_string();
            let Some(at) = solar_extras::next_time(&time.peek(), chrono::Local::now()) else {
                status.set(Some("Write the time like 19:00.".into()));
                return;
            };
            let who: Vec<FriendEntry> = friends.iter().filter(|f| picked.peek().contains(&f.uuid)).cloned().collect();
            if place_text.is_empty() || who.is_empty() {
                status.set(Some("Write what you play and pick at least one friend.".into()));
                return;
            }
            let text = solar_extras::plan_text(&place_text, at, chrono::Local::now());
            spawn(async move {
                let mut sent = Vec::new();
                let mut failed = None;
                for f in &who {
                    match solar_extras::send_dm(&f.uuid, &text).await {
                        Ok(()) => sent.push(f.name.clone()),
                        Err(e) => failed = Some(e),
                    }
                }
                if !sent.is_empty() {
                    let plan = Plan { place: place_text.clone(), at, with: sent.clone(), reminded_soon: false, reminded_start: false };
                    let saved = tokio::task::spawn_blocking(move || {
                        solar_extras::remember_plan(plan);
                        solar_extras::load_plans()
                    })
                    .await
                    .unwrap_or_default();
                    plans.set(saved);
                    open.set(false);
                    picked.write().clear();
                }
                status.set(Some(match (sent.is_empty(), failed) {
                    (false, None) => format!("Sent to {}. You'll get a reminder 10 minutes before.", sent.join(", ")),
                    (false, Some(e)) => format!("Sent to {}, but not everyone: {e}", sent.join(", ")),
                    (true, Some(e)) => e,
                    (true, None) => "Nothing sent.".into(),
                }));
            });
        };

        col.child(
            rect()
                .vertical()
                .width(Size::fill())
                .spacing(8.)
                .padding(Gaps::new_all(10.))
                .corner_radius(rounded(10.))
                .border(border_all_color(1., colors::component_border()))
                .child(
                    rect()
                        .horizontal()
                        .width(Size::fill())
                        .spacing(8.)
                        .child(rect().width(Size::px(200.)).child(TextInput::new(place).placeholder("Server or game")))
                        .child(rect().width(Size::px(80.)).child(TextInput::new(time).placeholder("19:00"))),
                )
                .child(chips)
                .child(
                    rect()
                        .horizontal()
                        .spacing(8.)
                        .child(Button::new().primary().small().text("Send plan").on_press(send))
                        .child(Button::new().ghost().small().text("Cancel").on_press(move |_| open.set(false))),
                ),
        )
        .maybe_child(status.read().clone().map(|s| label().text(s).font_size(text_size(12.)).color(colors::fg_secondary()).into_element()))
        .into_element()
    }
}
