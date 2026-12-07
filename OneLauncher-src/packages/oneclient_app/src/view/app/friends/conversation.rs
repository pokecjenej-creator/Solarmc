//! The right side of the Friends page: the open conversation (the existing chat thread view) or a hint.

use freya::prelude::*;
use uuid::Uuid;

use crate::chat::ChatInbox;
use crate::components::Button;
use crate::hooks::use_dispatch;
use crate::theme::colors;
use crate::view::chat::ThreadView;

use super::{error_line, note};

#[derive(PartialEq)]
pub(super) struct ConversationPane {
    pub me: Uuid,
    pub inbox: ChatInbox,
}

impl Component for ConversationPane {
    fn render(&self) -> impl IntoElement {
        let dispatch = use_dispatch();
        let open = self
            .inbox
            .active
            .and_then(|id| self.inbox.conversations.iter().find(|c| c.id == id).cloned());

        // server errors ("Slow down a little.", "You can only message friends.") as the server wrote them
        let error = self.inbox.error.clone().map(|e| {
            let clear = dispatch.clone();
            rect()
                .horizontal()
                .width(Size::fill())
                .padding(Gaps::new(8., 16., 8., 16.))
                .spacing(8.)
                .content(Content::Flex)
                .cross_align(Alignment::Center)
                .background(colors::with_alpha(colors::danger(), 30))
                .child(rect().width(Size::flex(1.0)).child(error_line(e)))
                .child(Button::new().ghost().small().text("Dismiss").on_press(move |_| clear.clear_chat_error()))
                .into_element()
        });

        let body: Element = match open {
            Some(conversation) => {
                let back = dispatch.clone();
                ThreadView {
                    conversation,
                    own_id: self.me,
                    expanded: true,
                    windowed: false,
                    on_back: EventHandler::new(move |_| back.close_conversation()),
                }
                .into_element()
            }
            None => rect()
                .width(Size::fill())
                .height(Size::fill())
                .center()
                .child(note("Pick a friend, your party or your club to start chatting."))
                .into_element(),
        };

        rect()
            .vertical()
            .width(Size::fill())
            .height(Size::fill())
            .content(Content::Flex)
            .maybe_child(error)
            .child(rect().width(Size::fill()).height(Size::flex(1.0)).child(body))
    }
}
