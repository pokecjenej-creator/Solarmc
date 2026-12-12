//! Solar: a quick look at the PC before playing. Warns with a Fix button when the game gets too
//! little or too much memory, when the Java picked in settings no longer exists (the launcher then
//! uses its own), or when the disk with the game is almost full.

use freya::prelude::*;
use oneclient_common::Patch;
use oneclient_core::settings::ProfileUpdate;

use crate::components::{Button, Icon, IconType};
use crate::hooks::use_dispatch;
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;

const MIN_GAME_MB: u32 = 2048;
/// what Windows and the launcher need next to the game
const SYSTEM_MB: u32 = 2048;
const LOW_DISK_MB: u64 = 2048;

#[derive(Clone, Debug, PartialEq, Eq)]
pub enum PcIssue {
    /// (given, suggested)
    RamTooLow(u32, u32),
    /// (given, suggested, total)
    RamTooHigh(u32, u32, u32),
    /// the java path set in settings that is missing
    JavaMissing(String),
    /// free MB on the game's disk
    LowDisk(u64),
}

impl PcIssue {
    fn text(&self) -> String {
        match self {
            Self::RamTooLow(given, want) => {
                format!("The game only gets {given} MB of memory, so it may stutter or crash. {want} MB suits this PC.")
            }
            Self::RamTooHigh(given, want, total) => format!(
                "The game gets {given} MB of the {total} MB this PC has, which leaves too little for Windows. {want} MB suits this PC."
            ),
            Self::JavaMissing(path) => format!("The Java set in settings isn't there anymore ({path}). Fix lets the launcher use its own."),
            Self::LowDisk(free) => format!("Only {free} MB is free on the game's disk. Updates and worlds may fail to save."),
        }
    }
}

/// What's wrong, from the memory given to the game (None = the launcher's default), the PC's
/// memory, the Java path from settings (and whether it exists) and the free disk space.
#[must_use]
pub fn pc_issues(mem_max: Option<u32>, total_mb: u32, java: Option<(String, bool)>, free_disk_mb: Option<u64>) -> Vec<PcIssue> {
    let mut out = Vec::new();
    let suggested = oneclient_common::default_mem_max_for_total(total_mb);
    if let Some(given) = mem_max {
        if given < MIN_GAME_MB && total_mb >= MIN_GAME_MB + SYSTEM_MB {
            out.push(PcIssue::RamTooLow(given, suggested));
        } else if total_mb > 0 && given + SYSTEM_MB > total_mb && given > suggested {
            out.push(PcIssue::RamTooHigh(given, suggested.min(total_mb.saturating_sub(SYSTEM_MB)).max(1024), total_mb));
        }
    }
    if let Some((path, false)) = java
        && !path.trim().is_empty()
    {
        out.push(PcIssue::JavaMissing(path));
    }
    if let Some(free) = free_disk_mb
        && free < LOW_DISK_MB
    {
        out.push(PcIssue::LowDisk(free));
    }
    out
}

fn fix_update(issue: &PcIssue) -> Option<ProfileUpdate> {
    match issue {
        PcIssue::RamTooLow(_, want) | PcIssue::RamTooHigh(_, want, _) => {
            Some(ProfileUpdate { mem_max: Patch::Set(*want), ..Default::default() })
        }
        PcIssue::JavaMissing(_) => Some(ProfileUpdate { java_path: Patch::Clear, ..Default::default() }),
        PcIssue::LowDisk(_) => None,
    }
}

pub(crate) fn issue_row(issue: &PcIssue, on_fix: impl FnMut(Event<PressEventData>) + 'static) -> Element {
    let fix_label = if matches!(issue, PcIssue::LowDisk(_)) { "Open folder" } else { "Fix" };
    rect()
        .horizontal()
        .width(Size::fill())
        .content(Content::Flex)
        .cross_align(Alignment::Center)
        .spacing(10.)
        .padding(Gaps::new(10., 12., 10., 12.))
        .corner_radius(rounded(10.))
        .background(colors::with_alpha(colors::card(), 235))
        .border(border_all_color(1., colors::code_warn()))
        .child(Icon::new(IconType::AlertTriangle).size(16.).color(colors::code_warn()))
        .child(rect().width(Size::flex(1.)).child(label().text(issue.text()).font_size(text_size(12.)).color(colors::fg_primary())))
        .child(Button::new().primary().small().text(fix_label).on_press(on_fix))
        .into_element()
}

/// The warnings above PLAY (nothing when all is fine).
#[derive(PartialEq)]
pub struct PcCheck;

impl Component for PcCheck {
    fn render(&self) -> impl IntoElement {
        let dispatch = use_dispatch();
        let mut issues = use_state(Vec::<PcIssue>::new);
        let mut fixed = use_state(Vec::<PcIssue>::new);
        let check = move || {
            spawn(async move {
                let Ok(state) = crate::launcher::state() else { return };
                let profile = state.settings.read().global_game_settings.clone();
                let found = tokio::task::spawn_blocking(move || {
                    let java = profile.java_path.clone().map(|p| {
                        let exists = std::path::Path::new(&p).is_file();
                        (p, exists)
                    });
                    let free = oneclient_common::paths::data_dir()
                        .ok()
                        .and_then(oneclient_core::settings::data_dir::available_space)
                        .map(|b| b / (1024 * 1024));
                    pc_issues(profile.mem_max, oneclient_common::total_ram_mb(), java, free)
                })
                .await
                .unwrap_or_default();
                issues.set(found);
            });
        };
        use_hook(check);

        let shown: Vec<PcIssue> = issues.read().iter().filter(|i| !fixed.read().contains(i)).cloned().collect();
        if shown.is_empty() {
            return rect().into_element();
        }
        let mut list = rect().vertical().width(Size::fill()).spacing(8.);
        for issue in shown {
            let dispatch = dispatch.clone();
            let this = issue.clone();
            list = list.child(issue_row(&issue, move |_| {
                match fix_update(&this) {
                    Some(update) => dispatch.update_global_profile(update),
                    None => {
                        if let Ok(dir) = oneclient_common::paths::data_dir() {
                            crate::platform::open_path(&dir.to_string_lossy());
                        }
                    }
                }
                fixed.write().push(this.clone());
            }));
        }
        list.into_element()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn memory_too_low_or_too_high_is_noticed() {
        assert_eq!(pc_issues(Some(1024), 16_384, None, None), [PcIssue::RamTooLow(1024, 4096)]);
        assert_eq!(pc_issues(Some(7000), 8192, None, None), [PcIssue::RamTooHigh(7000, 3072, 8192)]);
        assert!(pc_issues(Some(4096), 16_384, None, None).is_empty());
        assert!(pc_issues(None, 4096, None, None).is_empty(), "the launcher's own default is fine");
        // a 4 GB PC can't do better than 2 GB, so 1 GB isn't flagged as too low
        assert!(pc_issues(Some(1536), 3500, None, None).is_empty());
    }

    #[test]
    fn missing_java_and_a_full_disk_are_noticed() {
        let issues = pc_issues(None, 16_384, Some(("C:/gone/java.exe".into(), false)), Some(900));
        assert_eq!(issues, [PcIssue::JavaMissing("C:/gone/java.exe".into()), PcIssue::LowDisk(900)]);
        assert!(pc_issues(None, 16_384, Some(("C:/java.exe".into(), true)), Some(50_000)).is_empty());
    }

    #[test]
    fn fixes_set_the_suggested_memory_or_clear_java() {
        let up = fix_update(&PcIssue::RamTooLow(1024, 4096)).unwrap();
        assert_eq!(up.mem_max, Patch::Set(4096));
        let up = fix_update(&PcIssue::JavaMissing("x".into())).unwrap();
        assert_eq!(up.java_path, Patch::Clear);
        assert!(fix_update(&PcIssue::LowDisk(10)).is_none());
    }
}
