//! Solar: the friends who are online, under PLAY on Home, with where they are and a Join button when
//! they play on a public server. Refreshed when Home opens and every 45 seconds while it is shown.

use std::time::Duration;

use freya::prelude::*;

use crate::components::{Avatar, Button};
use crate::hooks::{JoinOutcome, use_dispatch};
use crate::i18n::{t, tf};
use crate::solar_social::join::{self, JoinTarget};
use crate::solar_social::{self as social, FriendEntry};
use crate::theme::{colors, rounded, text_size};
use crate::view::app::friends::friends_tab::where_text;

const REFRESH: Duration = Duration::from_secs(45);
const SHOWN: usize = 8;

/// Online friends, those you can join first, then by name.
pub(crate) fn online_friends(all: &[FriendEntry]) -> Vec<FriendEntry> {
    let mut online: Vec<FriendEntry> = all.iter().filter(|f| f.online).cloned().collect();
    online.sort_by_key(|f| (join::joinable(f).is_none(), f.name.to_lowercase()));
    online
}

fn outcome_text(outcome: &JoinOutcome) -> String {
    match outcome {
        JoinOutcome::Launched(t) => tf("oneclient.solar.join.launched", &[&t.name, &t.server]),
        JoinOutcome::Running(t) => tf("oneclient.solar.join.running", &[&t.server]),
        JoinOutcome::Missing { target, version, .. } => tf("oneclient.solar.join.missing", &[&target.name, version]),
        JoinOutcome::NoInstance => t("oneclient.solar.join.no_instance").to_string(),
        JoinOutcome::Failed(e) => tf("oneclient.solar.join.failed", &[e]),
    }
}

#[derive(PartialEq)]
pub struct FriendsOnline {
    /// The version picked on Home, used when a friend's version isn't known.
    pub preferred: Option<i64>,
}

impl Component for FriendsOnline {
    fn render(&self) -> impl IntoElement {
        let dispatch = use_dispatch();
        let mut friends = use_state(Vec::<FriendEntry>::new);
        let mut notice = use_state(|| None::<String>);
        let mut joining = use_state(|| false);
        let preferred = self.preferred;

        use_hook(move || {
            spawn(async move {
                loop {
                    if social::client().is_some()
                        && let Ok(state) = social::friends_state().await
                    {
                        if let Some(client) = social::client() {
                            client.keep_state(state.clone());
                        }
                        friends.set(online_friends(&state.friends));
                    }
                    tokio::time::sleep(REFRESH).await;
                }
            });
        });

        let list = friends.read().clone();
        if list.is_empty() {
            return rect().into_element();
        }

        let mut row = rect().horizontal().width(Size::fill()).spacing(10.);
        for f in list.iter().take(SHOWN) {
            let target = join::joinable(f);
            let join_button = target.map(|target: JoinTarget| {
                let dispatch = dispatch.clone();
                Button::new()
                    .primary()
                    .small()
                    .enabled(!*joining.read())
                    .text(t("oneclient.solar.join.button"))
                    .on_press(move |_| {
                        let (dispatch, target) = (dispatch.clone(), target.clone());
                        joining.set(true);
                        spawn(async move {
                            let outcome = dispatch.join_friend(target, preferred, false).await;
                            notice.set(Some(outcome_text(&outcome)));
                            joining.set(false);
                        });
                    })
                    .into_element()
            });
            row = row.child(friend_chip(f, join_button));
        }

        let more = list.len().saturating_sub(SHOWN);
        rect()
            .vertical()
            .width(Size::fill())
            .spacing(12.)
            .child(
                label()
                    .text(format!("FRIENDS ONLINE ({})", list.len()))
                    .font_size(text_size(13.))
                    .font_weight(FontWeight::BOLD)
                    .color(colors::on_art_secondary()),
            )
            .child(row)
            .maybe_child((more > 0).then(|| {
                label()
                    .text(format!("+ {more} more on the Friends page"))
                    .font_size(text_size(12.))
                    .color(colors::on_art_secondary())
                    .into_element()
            }))
            .maybe_child(notice.read().clone().map(|n| {
                label().text(n).font_size(text_size(12.)).color(colors::fg_secondary()).into_element()
            }))
            .into_element()
    }
}

/// One friend: head with the online dot, name, where they are, and Join when possible.
pub(crate) fn friend_chip(f: &FriendEntry, join_button: Option<Element>) -> Element {
    rect()
        .horizontal()
        .cross_align(Alignment::Center)
        .spacing(10.)
        .padding(Gaps::new(8., 10., 8., 8.))
        .corner_radius(rounded(12.))
        .background(colors::with_alpha(colors::card(), 230))
        .child(
            rect()
                .width(Size::px(32.))
                .height(Size::px(32.))
                .child(Avatar::new(f.uuid.clone()).size(32.).radius(7.))
                .child(
                    rect()
                        .position(Position::new_absolute().top(23.).left(23.))
                        .width(Size::px(11.))
                        .height(Size::px(11.))
                        .corner_radius(rounded(6.))
                        .background(colors::success()),
                ),
        )
        .child(
            rect()
                .vertical()
                .spacing(1.)
                .child(
                    label()
                        .text(f.name.clone())
                        .font_size(text_size(13.))
                        .font_weight(FontWeight::BOLD)
                        .color(colors::fg_primary()),
                )
                .child(
                    label()
                        .text(where_text(f))
                        .max_lines(1)
                        .font_size(text_size(11.))
                        .color(colors::fg_secondary()),
                ),
        )
        .maybe_child(join_button)
        .into_element()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn friend(name: &str, online: bool, server: Option<&str>) -> FriendEntry {
        FriendEntry {
            uuid: format!("{name}-uuid"),
            name: name.into(),
            online,
            r#where: if server.is_some() { "multiplayer".into() } else { "menu".into() },
            server: server.map(Into::into),
            version: None,
            last_seen: None,
        }
    }

    fn picture_app() -> impl IntoElement {
        crate::hooks::use_provide_station(crate::state::AppState::default);
        let join = || Some(Button::new().primary().small().text("Join").into_element());
        let status = oneclient_core::ServerStatus { online: 37, max: 200, ping_ms: 42 };
        rect()
            .width(Size::fill())
            .height(Size::fill())
            .vertical()
            .spacing(18.)
            .padding(Gaps::new_all(24.))
            .background(colors::page())
            .child(super::super::rejoin::rejoin_button_with("mc.hypixel.net".into(), true, |_| {}))
            .child(
                label()
                    .text("FRIENDS ONLINE (3)")
                    .font_size(text_size(13.))
                    .font_weight(FontWeight::BOLD)
                    .color(colors::fg_secondary()),
            )
            .child(
                rect()
                    .horizontal()
                    .spacing(10.)
                    .child(friend_chip(&friend("Steve", true, Some("mc.hypixel.net")), join()))
                    .child(friend_chip(&friend("Alex", true, None), None)),
            )
            .child(super::super::index::server_status_line(Some(&status)))
            .child(super::super::index::server_status_line(None))
    }

    /// `SOLAR_HOME_PNG=out.png cargo test -p oneclient_app --lib home_extras_picture -- --ignored`
    #[test]
    #[ignore]
    fn home_extras_picture() {
        let path = std::env::var("SOLAR_HOME_PNG").expect("SOLAR_HOME_PNG");
        let mut test = freya_testing::prelude::launch_test(picture_app);
        test.poll(std::time::Duration::from_millis(16), std::time::Duration::from_millis(300));
        test.render_to_file(path);
    }

    #[test]
    fn only_online_friends_joinable_first() {
        let all = [
            friend("zed", true, None),
            friend("amy", false, Some("mc.hypixel.net")),
            friend("bob", true, Some("mc.hypixel.net")),
            friend("cat", true, None),
        ];
        let names: Vec<_> = online_friends(&all).into_iter().map(|f| f.name).collect();
        assert_eq!(names, ["bob", "cat", "zed"]);
    }
}
