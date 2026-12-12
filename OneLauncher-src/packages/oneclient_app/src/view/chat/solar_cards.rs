//! Solar: invites and play plans in the chat thread show as cards with Join / I'm in.

use freya::prelude::*;

use crate::components::{Button, Icon, IconType};
use crate::hooks::{Actions, JoinOutcome};
use crate::solar_extras::{self, Plan};
use crate::solar_social::join::JoinTarget;
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;

fn card(icon: IconType, title: String, line: String) -> Rect {
    rect()
        .vertical()
        .width(Size::px(320.))
        .padding(Gaps::new_all(12.))
        .spacing(6.)
        .corner_radius(rounded(10.))
        .background(colors::brand().with_a(24))
        .border(border_all_color(1., colors::brand().with_a(150)))
        .child(
            rect()
                .horizontal()
                .cross_align(Alignment::Center)
                .spacing(8.)
                .child(Icon::new(icon).size(16.).color(colors::brand()))
                .child(label().text(title).font_size(text_size(14.)).font_weight(FontWeight::BOLD).color(colors::fg_primary())),
        )
        .child(label().text(line).font_size(text_size(12.)).color(colors::fg_secondary()))
}

fn join(dispatch: &Actions, name: String, server: String) {
    let dispatch = dispatch.clone();
    spawn(async move {
        if let JoinOutcome::Failed(e) = dispatch.join_friend(JoinTarget { name, server, version: None }, None, false).await {
            dispatch.notify(format!("Couldn't join: {e}")).send();
        }
    });
}

/// The card for a Solar invite or plan message, or None for an ordinary message.
pub fn solar_card(content: &str, sender: String, own: bool, group_id: i32, dispatch: &Actions) -> Option<Element> {
    if let Some(server) = solar_extras::parse_invite(content) {
        let title = if own { format!("You invited them to {server}") } else { format!("{sender} invites you to {server}") };
        let mut c = card(IconType::Users01, title, "Join starts Solar Client and connects to the server.".into());
        if !own {
            let d = dispatch.clone();
            c = c.child(Button::new().primary().small().text("Join").on_press(move |_| join(&d, sender.clone(), server.clone())));
        }
        return Some(c.into_element());
    }
    let plan = solar_extras::parse_plan(content)?;
    let when = solar_extras::when_text(plan.at.with_timezone(&chrono::Local), chrono::Local::now());
    let title = format!("Play plan: {}", plan.place);
    let line = if own { format!("{when} · you planned it") } else { format!("{when} · from {sender}") };
    let mut row = rect().horizontal().spacing(8.);
    if !own {
        let (d, plan_in, sender_in) = (dispatch.clone(), plan.clone(), sender.clone());
        row = row.child(Button::new().primary().small().text("I'm in").on_press(move |_| {
            solar_extras::remember_plan(Plan { with: vec![sender_in.clone()], ..plan_in.clone() });
            let when = solar_extras::when_text(plan_in.at.with_timezone(&chrono::Local), chrono::Local::now());
            d.send_chat_message(group_id, format!("I'm in: {} {when}. The launcher will remind me.", plan_in.place));
        }));
    }
    if let Some(server) = plan.server() {
        let d = dispatch.clone();
        row = row.child(Button::new().secondary().small().text("Join now").on_press(move |_| join(&d, sender.clone(), server.clone())));
    }
    Some(card(IconType::Calendar, title, line).child(row).into_element())
}

#[cfg(test)]
mod tests {
    #[test]
    fn plain_messages_get_no_card() {
        assert!(crate::solar_extras::parse_invite("hello").is_none());
        assert!(crate::solar_extras::parse_plan("[Solar plan] broken").is_none());
    }
}
