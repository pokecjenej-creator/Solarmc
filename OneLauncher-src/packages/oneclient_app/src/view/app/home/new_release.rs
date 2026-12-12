//! Solar: "Minecraft 26.4 is out" on Home when Mojang releases a version none of your versions has yet.
//! "Add it" makes a clean (vanilla) version of it right away; Solar Client's own version of it comes with
//! the launcher's version list once Solar supports it. "Later" hides the card until the next release.

use freya::prelude::*;
use oneclient_cluster::CreateClusterOptions;
use oneclient_common::domain::GameLoader;
use oneclient_core::clusters::ClusterKind;

use crate::components::{Button, Icon, IconType};
use crate::hooks::{use_dispatch, use_settings_snapshot};
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;

const MANIFEST: &str = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";

/// The newest release in Mojang's version manifest.
#[must_use]
pub fn latest_release(manifest: &serde_json::Value) -> Option<String> {
    manifest.get("latest")?.get("release")?.as_str().map(str::to_string)
}

/// The release to tell about: newest, not in any version, not closed before.
#[must_use]
pub fn release_to_offer(latest: Option<String>, have: &[String], dismissed: Option<&str>) -> Option<String> {
    let v = latest?;
    (!have.iter().any(|h| *h == v) && dismissed != Some(v.as_str())).then_some(v)
}

async fn fetch_latest() -> Option<String> {
    let state = crate::launcher::state().ok()?;
    let res = state.services.requester.http().get(MANIFEST).timeout(std::time::Duration::from_secs(15)).send().await.ok()?;
    latest_release(&res.json::<serde_json::Value>().await.ok()?)
}

async fn add_vanilla(version: String) -> Result<(), String> {
    let state = crate::launcher::state().map_err(|e| e.to_string())?;
    let options = CreateClusterOptions::new(format!("Minecraft {version}"), version, GameLoader::Vanilla)
        .kind(ClusterKind::Vanilla)
        .user_created(true);
    let global = state.settings.read().global_game_settings.clone();
    state.clusters.create(&global, options).await.map_err(|e| e.to_string())?;
    crate::hooks::invalidate_cluster_queries().await;
    Ok(())
}

pub(crate) fn release_card(version: &str, status: Option<String>, on_add: impl FnMut(Event<PressEventData>) + 'static, on_later: impl FnMut(Event<PressEventData>) + 'static) -> Element {
    rect()
        .horizontal()
        .width(Size::fill())
        .content(Content::Flex)
        .cross_align(Alignment::Center)
        .spacing(12.)
        .padding(Gaps::new_all(14.))
        .corner_radius(rounded(12.))
        .background(colors::with_alpha(colors::card(), 235))
        .border(border_all_color(1., colors::brand()))
        .child(Icon::new(IconType::Rocket02).size(20.).color(colors::brand()))
        .child(
            rect()
                .vertical()
                .width(Size::flex(1.))
                .spacing(3.)
                .child(label().text(format!("Minecraft {version} is out")).font_size(text_size(15.)).font_weight(FontWeight::BOLD).color(colors::fg_primary()))
                .child(
                    label()
                        .text(status.unwrap_or_else(|| {
                            "Add it to play it clean right now. Solar Client's own version follows once Solar supports it.".into()
                        }))
                        .font_size(text_size(12.))
                        .color(colors::fg_secondary()),
                ),
        )
        .child(Button::new().primary().small().text("Add it").on_press(on_add))
        .child(Button::new().ghost().small().text("Later").on_press(on_later))
        .into_element()
}

#[derive(PartialEq)]
pub struct NewRelease {
    /// the Minecraft versions you already have
    pub have: Vec<String>,
}

impl Component for NewRelease {
    fn render(&self) -> impl IntoElement {
        let dispatch = use_dispatch();
        let dismissed = use_settings_snapshot().settings.dismissed_mc_release.clone();
        let mut latest = use_state(|| None::<String>);
        let mut status = use_state(|| None::<String>);
        let mut adding = use_state(|| false);
        use_hook(move || {
            spawn(async move { latest.set(fetch_latest().await) });
        });
        let Some(version) = release_to_offer(latest.read().clone(), &self.have, dismissed.as_deref()) else {
            return rect().into_element();
        };
        let (v_add, v_later) = (version.clone(), version.clone());
        release_card(
            &version,
            status.read().clone(),
            move |_| {
                if *adding.peek() {
                    return;
                }
                adding.set(true);
                let v = v_add.clone();
                status.set(Some(format!("Adding Minecraft {v}...")));
                spawn(async move {
                    match add_vanilla(v.clone()).await {
                        Ok(()) => status.set(Some(format!("Minecraft {v} is in your versions. Pick it under PLAY."))),
                        Err(e) => status.set(Some(format!("Couldn't add it: {e}"))),
                    }
                    adding.set(false);
                });
            },
            move |_| dispatch.dismiss_mc_release(v_later.clone()),
        )
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reads_the_newest_release() {
        let m = serde_json::json!({"latest": {"release": "26.4", "snapshot": "26w50a"}, "versions": []});
        assert_eq!(latest_release(&m).as_deref(), Some("26.4"));
        assert_eq!(latest_release(&serde_json::json!({})), None);
    }

    #[test]
    fn only_a_release_you_dont_have_and_didnt_close() {
        let have = vec!["1.21.11".to_string(), "26.3".to_string()];
        assert_eq!(release_to_offer(Some("26.4".into()), &have, None).as_deref(), Some("26.4"));
        assert_eq!(release_to_offer(Some("26.3".into()), &have, None), None);
        assert_eq!(release_to_offer(Some("26.4".into()), &have, Some("26.4")), None);
        assert_eq!(release_to_offer(None, &have, None), None);
    }
}
