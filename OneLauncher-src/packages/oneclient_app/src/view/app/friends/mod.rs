//! Solar Friends page: friends, party and Solar Chat (left), the open conversation (right), and the Club tab.
//! Data comes from the Solar chat adapter (`solar_social`) and the old OneClient chat state it feeds.

mod club_tab;
mod conversation;
mod plan;
pub(crate) mod friends_tab;

use freya::prelude::*;

use crate::components::{Button, ScrollArea};
use crate::hooks::{use_chat_inbox, use_chat_roster, use_dispatch};
use crate::state::{AppChannel, SocialTab};
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;

const LIST_WIDTH_PX: f32 = 320.;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum FriendsTab {
    Friends,
    Club,
}

#[derive(PartialEq)]
pub struct FriendsPage;

/// Marks the page open for the chat logic (mark-read, toasts) and the Solar poll while it is mounted.
fn set_page_open(dispatch: &crate::hooks::Actions, open: bool) {
    let station = dispatch.station();
    {
        let mut guard = station.clone().write_channel(AppChannel::Social);
        guard.social_open = open;
        guard.social_popped_notice = false;
        if open {
            guard.social_tab = SocialTab::Chat;
        }
    }
    station.clone().write_channel(AppChannel::Chat).friends_page_open = open;
}

impl Component for FriendsPage {
    fn render(&self) -> impl IntoElement {
        let dispatch = use_dispatch();
        let tab = use_state(|| FriendsTab::Friends);
        // the page re-renders when the chat state or the roster changes (polls write these channels)
        let inbox = use_chat_inbox();
        let _roster = use_chat_roster();

        let opening = dispatch.clone();
        use_hook(move || {
            set_page_open(&opening, true);
            opening.refresh_chat();
        });
        let closing = dispatch.clone();
        use_drop(move || set_page_open(&closing, false));
        // the conversation counts as read, and toasts skip it, only while the launcher window has focus
        crate::view::chat::track_main_focus(&dispatch);

        let Some(client) = crate::solar_social::client() else {
            return rect()
                .width(Size::fill())
                .height(Size::fill())
                .center()
                .child(note("Sign in with a Microsoft account to see your friends."))
                .into_element();
        };
        let me = client.me();

        let tabs = rect()
            .horizontal()
            .width(Size::fill())
            .spacing(6.)
            .child(tab_button("Friends", *tab.read() == FriendsTab::Friends, move || {
                let mut tab = tab;
                tab.set(FriendsTab::Friends);
            }))
            .child(tab_button("Club", *tab.read() == FriendsTab::Club, move || {
                let mut tab = tab;
                tab.set(FriendsTab::Club);
                crate::solar_social::poll::refresh_club_soon();
            }));

        let left: Element = match *tab.read() {
            FriendsTab::Friends => rect()
                .vertical()
                .width(Size::fill())
                .spacing(14.)
                .child(plan::PlanGame)
                .child(friends_tab::FriendsList { me })
                .into_element(),
            FriendsTab::Club => club_tab::ClubTab.into_element(),
        };

        let right = conversation::ConversationPane { me, inbox: inbox.clone() };

        rect()
            .horizontal()
            .width(Size::fill())
            .height(Size::fill())
            .padding(Gaps::new(0., 24., 24., 24.))
            .spacing(16.)
            .content(Content::Flex)
            .child(
                rect()
                    .vertical()
                    .width(Size::px(LIST_WIDTH_PX))
                    .height(Size::fill())
                    .spacing(12.)
                    .content(Content::Flex)
                    .child(header())
                    .child(tabs)
                    .child(
                        ScrollArea::new()
                            .width(Size::fill())
                            .height(Size::flex(1.0))
                            .child(rect().vertical().width(Size::fill()).padding(Gaps::new(0., 8., 8., 0.)).child(left)),
                    ),
            )
            .child(
                rect()
                    .width(Size::flex(1.0))
                    .height(Size::fill())
                    .background(colors::card())
                    .corner_radius(rounded(12.))
                    .border(border_all_color(1., colors::component_border()))
                    .overflow(Overflow::Clip)
                    .child(right),
            )
            .into_element()
    }
}

fn header() -> Element {
    label()
        .text("Friends")
        .font_size(text_size(28.))
        .font_weight(FontWeight::BOLD)
        .color(colors::fg_primary())
        .into_element()
}

fn tab_button(text: &'static str, active: bool, on_press: impl Fn() + 'static) -> Element {
    let b = Button::new().small().text(text).on_press(move |_| on_press());
    if active { b.primary() } else { b.secondary() }.into_element()
}

pub(super) fn note(text: &str) -> Element {
    label()
        .text(text.to_string())
        .font_size(text_size(14.))
        .color(colors::fg_secondary())
        .into_element()
}

pub(super) fn section(text: &str) -> Element {
    label()
        .text(text.to_string())
        .font_size(text_size(11.))
        .font_weight(FontWeight::SEMI_BOLD)
        .color(colors::fg_secondary())
        .margin(Gaps::new(10., 0., 2., 0.))
        .into_element()
}

pub(super) fn error_line(text: String) -> Element {
    label()
        .text(text)
        .font_size(text_size(12.))
        .color(colors::danger())
        .max_lines(3)
        .into_element()
}

/// Re-renders the page after a party/club action changed the Solar state outside the chat logic.
pub(super) fn bump(dispatch: &crate::hooks::Actions) {
    dispatch.station().clone().write_channel(AppChannel::ChatRoster);
}
