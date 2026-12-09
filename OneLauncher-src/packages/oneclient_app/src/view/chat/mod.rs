mod backdrop;
mod common;
mod list;
mod overlay;
mod panel;
mod people;
mod solar_cards;
mod thread;
mod window;

// Solar: the old slide-out panel is no longer mounted (chat lives on the Friends page)
#[allow(unused_imports)]
pub use overlay::{DOCKED_INSET_PX, SocialOverlay};
pub(crate) use thread::ThreadView;
pub(crate) use backdrop::{CHAT_BACKGROUNDS, gradient as chat_gradient};
pub(crate) use window::{main_window_focused, track_main_focus};
pub use window::{
    chat_on_screen, close_chat_window, is_chat_window_open, open_chat_window,
};
