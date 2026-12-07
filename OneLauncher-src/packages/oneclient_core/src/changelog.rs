use crate::LauncherResult;
use oneclient_net::RequestClient;

/// Solar Client's own changelog, compiled into the launcher. `release.ps1` copies `Rclient/CHANGELOG.md`
/// here on every release, so each launcher shows the notes up to its own version.
const CHANGELOG_MD: &str = include_str!("../CHANGELOG.md");

#[derive(Debug, Clone, PartialEq, Eq, serde::Deserialize)]
pub struct ChangelogEntry {
    pub version: String,
    pub body: String,
}

/// The release notes, newest first. Kept async (and taking the client) so callers don't change.
#[tracing::instrument(level = "debug", skip(_net))]
pub async fn fetch_changelog(_net: &RequestClient) -> LauncherResult<Vec<ChangelogEntry>> {
    Ok(parse(CHANGELOG_MD))
}

/// Splits the changelog into one entry per `## <version> (<date>)` section; the date line goes into the body.
fn parse(md: &str) -> Vec<ChangelogEntry> {
    let mut out: Vec<ChangelogEntry> = Vec::new();
    for line in md.lines() {
        if let Some(head) = line.strip_prefix("## ") {
            let head = head.trim();
            let (version, date) = match head.split_once(' ') {
                Some((v, rest)) => (v, rest.trim().trim_start_matches('(').trim_end_matches(')')),
                None => (head, ""),
            };
            let body = if date.is_empty() { String::new() } else { format!("*{date}*\n") };
            out.push(ChangelogEntry { version: version.to_string(), body });
        } else if let Some(entry) = out.last_mut() {
            entry.body.push_str(line);
            entry.body.push('\n');
        }
    }
    for e in &mut out {
        e.body = e.body.trim().to_string();
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn splits_sections_newest_first() {
        let md = "# Solar Client changelog\n\n## 1.0.33 (2026-12-05)\n\n### New\n- Wheel\n\n## 1.0.32 (2026-12-04)\n\n- Cards\n";
        let e = parse(md);
        assert_eq!(e.len(), 2);
        assert_eq!(e[0].version, "1.0.33");
        assert_eq!(e[0].body, "*2026-12-05*\n\n### New\n- Wheel");
        assert_eq!(e[1].version, "1.0.32");
        assert_eq!(e[1].body, "*2026-12-04*\n\n- Cards");
    }

    #[test]
    fn the_bundled_changelog_is_solars() {
        let e = parse(CHANGELOG_MD);
        assert!(!e.is_empty());
        assert!(e[0].version.starts_with("1."));
        assert!(CHANGELOG_MD.starts_with("# Solar Client changelog"));
    }
}
