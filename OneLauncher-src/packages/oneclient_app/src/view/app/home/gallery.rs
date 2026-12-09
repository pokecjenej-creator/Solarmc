//! Solar: the newest screenshots and Solar Clips of the version on Home. A screenshot opens the
//! viewer (copy to clipboard, open the file); a clip shows Play, Copy link and Send to a friend
//! (the clip's share link goes into a direct message; the chat carries text only).

use std::collections::HashMap;
use std::path::{Path, PathBuf};

use chrono::{DateTime, Utc};
use freya::prelude::*;
use oneclient_cluster::screenshots::ScreenshotInfo;

use crate::components::{Button, Icon, IconType, LocalImage, ScreenshotViewer};
use crate::hooks::{try_cluster_screenshots, use_cluster_screenshots};
use crate::solar_social::{self as social, FriendEntry};
use crate::theme::{colors, rounded, text_size};

const SHOWN: usize = 6;
const TILE_W: f32 = 168.;
const TILE_H: f32 = 95.;

#[derive(Clone, Debug, PartialEq)]
pub struct Clip {
    pub name: String,
    pub path: PathBuf,
    pub created: DateTime<Utc>,
    /// the link the mod got when the clip was uploaded (`solar-clips/uploads.json`)
    pub share_url: Option<String>,
}

#[derive(Clone, Debug, PartialEq)]
pub enum Media {
    /// index into the screenshot list the viewer gets
    Shot(usize, ScreenshotInfo),
    Clip(Clip),
}

impl Media {
    fn created(&self) -> DateTime<Utc> {
        match self {
            Self::Shot(_, s) => s.created,
            Self::Clip(c) => c.created,
        }
    }
}

/// The share links in `uploads.json` (file name -> {"id", "url"}).
#[must_use]
pub fn share_links(json: &str) -> HashMap<String, String> {
    let Ok(serde_json::Value::Object(map)) = serde_json::from_str::<serde_json::Value>(json) else {
        return HashMap::new();
    };
    map.into_iter()
        .filter_map(|(name, v)| v.get("url").and_then(|u| u.as_str()).map(|u| (name, u.to_string())))
        .collect()
}

/// The clips in `<game dir>/solar-clips`, newest first.
#[must_use]
pub fn clips_in(game_dir: &Path) -> Vec<Clip> {
    let dir = game_dir.join("solar-clips");
    let links = std::fs::read_to_string(dir.join("uploads.json")).map(|s| share_links(&s)).unwrap_or_default();
    let mut clips: Vec<Clip> = std::fs::read_dir(&dir)
        .into_iter()
        .flatten()
        .flatten()
        .filter_map(|e| {
            let name = e.file_name().to_string_lossy().into_owned();
            if !name.to_ascii_lowercase().ends_with(".mp4") {
                return None;
            }
            let created = e.metadata().ok()?.modified().ok().map(DateTime::<Utc>::from)?;
            Some(Clip { share_url: links.get(&name).cloned(), path: e.path(), name, created })
        })
        .collect();
    clips.sort_by(|a, b| b.created.cmp(&a.created));
    clips
}

/// Screenshots and clips together, newest first, at most `max`.
#[must_use]
pub fn newest(shots: &[ScreenshotInfo], clips: &[Clip], max: usize) -> Vec<Media> {
    let mut all: Vec<Media> = shots
        .iter()
        .cloned()
        .enumerate()
        .map(|(i, s)| Media::Shot(i, s))
        .chain(clips.iter().cloned().map(Media::Clip))
        .collect();
    all.sort_by(|a, b| b.created().cmp(&a.created()));
    all.truncate(max);
    all
}

fn tile(body: Element, on_press: impl FnMut(Event<PressEventData>) + 'static) -> Element {
    rect()
        .width(Size::px(TILE_W))
        .height(Size::px(TILE_H))
        .corner_radius(rounded(10.))
        .overflow(Overflow::Clip)
        .background(colors::with_alpha(colors::card(), 230))
        .on_press(on_press)
        .child(body)
        .into_element()
}

fn clip_body(clip: &Clip) -> Element {
    rect()
        .width(Size::fill())
        .height(Size::fill())
        .main_align(Alignment::Center)
        .cross_align(Alignment::Center)
        .spacing(6.)
        .child(Icon::new(IconType::Play).size(26.).color(colors::brand()))
        .child(
            label()
                .text(if clip.share_url.is_some() { "Clip · shared" } else { "Clip" })
                .font_size(text_size(11.))
                .color(colors::fg_secondary()),
        )
        .into_element()
}

/// What you can do with the clip you clicked.
fn clip_actions(clip: Clip, friends: Vec<FriendEntry>, mut status: State<Option<String>>) -> Element {
    let mut bar = rect()
        .horizontal()
        .width(Size::fill())
        .cross_align(Alignment::Center)
        .spacing(8.)
        .child(label().text(clip.name.clone()).font_size(text_size(12.)).color(colors::fg_primary()));
    let path = clip.path.to_string_lossy().into_owned();
    bar = bar.child(Button::new().primary().small().text("Play").on_press(move |_| crate::platform::open_path(&path)));
    match clip.share_url.clone() {
        Some(url) => {
            let copy = url.clone();
            bar = bar.child(Button::new().secondary().small().text("Copy link").on_press(move |_| {
                let text = match freya::text_edit::Clipboard::set(copy.clone()) {
                    Ok(()) => "Link copied.".to_string(),
                    Err(e) => format!("Couldn't copy: {e:?}"),
                };
                status.set(Some(text));
            }));
            for f in friends.into_iter().take(4) {
                let (url, name, uuid) = (url.clone(), f.name.clone(), f.uuid.clone());
                bar = bar.child(Button::new().secondary().small().text(format!("Send to {name}")).on_press(move |_| {
                    let (url, name, uuid) = (url.clone(), name.clone(), uuid.clone());
                    spawn(async move {
                        status.set(Some(send_clip(&uuid, &url).await.map_or_else(|e| e, |()| format!("Sent to {name}."))));
                    });
                }));
            }
        }
        None => {
            bar = bar.child(
                label()
                    .text("Upload it in game (Solar Clips) to get a link you can send.")
                    .font_size(text_size(11.))
                    .color(colors::fg_secondary()),
            );
        }
    }
    bar.into_element()
}

async fn send_clip(friend: &str, url: &str) -> Result<(), String> {
    let client = social::client().ok_or("Sign in to send clips.")?;
    let player = social::parse_uuid(friend).ok_or("Unknown friend.")?;
    let dm = client.open_direct_message(player).await.map_err(|e| e.to_string())?;
    client
        .send_message(dm.id, &format!("Check out my clip: {url}"), uuid::Uuid::new_v4())
        .await
        .map(|_| ())
        .map_err(|e| e.to_string())
}

/// The gallery row on Home (nothing when the version has no screenshots or clips yet).
#[derive(PartialEq)]
pub struct HomeGallery {
    pub cluster_id: i64,
    pub game_dir: Option<PathBuf>,
}

impl Component for HomeGallery {
    fn render(&self) -> impl IntoElement {
        let query = use_cluster_screenshots(self.cluster_id);
        let mut clips = use_state(Vec::<Clip>::new);
        let mut viewing = use_state(|| None::<usize>);
        let mut picked = use_state(|| None::<Clip>);
        let status = use_state(|| None::<String>);
        let mut friends = use_state(Vec::<FriendEntry>::new);
        let game_dir = self.game_dir.clone();
        use_side_effect_with_deps(&game_dir, move |dir| {
            let dir = dir.clone();
            spawn(async move {
                let found = match dir {
                    Some(d) => tokio::task::spawn_blocking(move || clips_in(&d)).await.unwrap_or_default(),
                    None => Vec::new(),
                };
                clips.set(found);
            });
        });
        use_hook(move || {
            if let Some(state) = social::client().and_then(|c| c.friends_snapshot()) {
                friends.set(state.friends);
            }
        });

        let mut shots = try_cluster_screenshots(&query).unwrap_or_default();
        shots.sort_by(|a, b| b.created.cmp(&a.created));
        let items = newest(&shots, &clips.read(), SHOWN);
        if items.is_empty() {
            return rect().into_element();
        }

        let mut row = rect().horizontal().spacing(10.);
        for item in items {
            row = row.child(match item {
                Media::Shot(i, s) => tile(LocalImage::new(s.path.clone(), 336, true).into_element(), move |_| viewing.set(Some(i))),
                Media::Clip(c) => {
                    let body = clip_body(&c);
                    tile(body, move |_| {
                        picked.set(Some(c.clone()));
                    })
                }
            });
        }

        rect()
            .vertical()
            .width(Size::fill())
            .spacing(10.)
            .child(
                label()
                    .text("YOUR SCREENSHOTS AND CLIPS")
                    .font_size(text_size(12.))
                    .font_weight(FontWeight::BOLD)
                    .color(colors::on_art()),
            )
            .child(row)
            .maybe_child(picked.read().clone().map(|c| clip_actions(c, friends.read().clone(), status)))
            .maybe_child(status.read().clone().map(|s| label().text(s).font_size(text_size(12.)).color(colors::on_art()).into_element()))
            .maybe_child((*viewing.read()).map(|start| {
                ScreenshotViewer::new(shots.clone(), start, move |_| viewing.set(None)).into_element()
            }))
            .into_element()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn share_links_come_from_uploads_json() {
        let links = share_links(r#"{"a.mp4":{"id":"x1","url":"https://solar.gg/c/x1"},"b.mp4":{"id":"x2"}}"#);
        assert_eq!(links.get("a.mp4").map(String::as_str), Some("https://solar.gg/c/x1"));
        assert!(!links.contains_key("b.mp4"));
        assert!(share_links("not json").is_empty());
    }

    #[test]
    fn clips_and_screenshots_mix_newest_first() {
        let at = |s: &str| DateTime::parse_from_rfc3339(s).unwrap().with_timezone(&Utc);
        let shot = |n: &str, t: &str| ScreenshotInfo { name: n.into(), size_bytes: 1, created: at(t), resolution: None, path: n.into() };
        let shots = [shot("s1", "2026-12-09T10:00:00Z"), shot("s2", "2026-12-07T10:00:00Z")];
        let clips = [Clip { name: "c1".into(), path: "c1".into(), created: at("2026-12-08T10:00:00Z"), share_url: None }];
        let order: Vec<String> = newest(&shots, &clips, 2)
            .into_iter()
            .map(|m| match m {
                Media::Shot(i, s) => format!("{}#{i}", s.name),
                Media::Clip(c) => c.name,
            })
            .collect();
        assert_eq!(order, ["s1#0", "c1"]);
    }

    #[test]
    fn only_mp4_files_are_clips() {
        let dir = std::env::temp_dir().join(format!("solar-clips-test-{}", std::process::id()));
        let clips_dir = dir.join("solar-clips");
        std::fs::create_dir_all(&clips_dir).unwrap();
        std::fs::write(clips_dir.join("one.mp4"), b"x").unwrap();
        std::fs::write(clips_dir.join("uploads.json"), r#"{"one.mp4":{"url":"https://x/1"}}"#).unwrap();
        std::fs::write(clips_dir.join("notes.txt"), b"x").unwrap();
        let found = clips_in(&dir);
        assert_eq!(found.len(), 1);
        assert_eq!(found[0].share_url.as_deref(), Some("https://x/1"));
        let _ = std::fs::remove_dir_all(&dir);
    }
}
