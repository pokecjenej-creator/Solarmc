//! Solar: the FPS summaries the mod writes when you leave a world (`<game dir>/solar-fps/*.json`),
//! and how the last visit compares with the week before.

use std::path::Path;

use serde::Deserialize;

#[derive(Clone, Debug, PartialEq, Deserialize)]
pub struct FpsVisit {
    /// epoch milliseconds
    pub start: i64,
    pub end: i64,
    pub avg: i64,
    pub low1: i64,
    pub min: i64,
    pub samples: i64,
    #[serde(default)]
    pub server: String,
}

#[derive(Clone, Debug, PartialEq)]
pub struct FpsReport {
    pub last: FpsVisit,
    /// average FPS over the 7 days before the last visit (weighted by length), None without earlier visits
    pub week_avg: Option<i64>,
    pub week_low1: Option<i64>,
}

impl FpsReport {
    /// +12 when the last visit ran 12 % faster than the week before.
    #[must_use]
    pub fn change_percent(&self) -> Option<i64> {
        let week = self.week_avg.filter(|w| *w > 0)?;
        Some(((self.last.avg - week) as f64 * 100. / week as f64).round() as i64)
    }
}

/// The visits in `<game dir>/solar-fps`, oldest first.
#[must_use]
pub fn fps_visits(game_dir: &Path) -> Vec<FpsVisit> {
    let mut out: Vec<FpsVisit> = std::fs::read_dir(game_dir.join("solar-fps"))
        .into_iter()
        .flatten()
        .flatten()
        .filter_map(|e| std::fs::read_to_string(e.path()).ok())
        .filter_map(|t| serde_json::from_str(&t).ok())
        .collect();
    out.sort_by_key(|v| v.start);
    out
}

/// The last visit and the week before it.
#[must_use]
pub fn fps_report(visits: &[FpsVisit]) -> Option<FpsReport> {
    let last = visits.iter().max_by_key(|v| v.start)?.clone();
    let week_ms = 7 * 24 * 3600 * 1000;
    let earlier: Vec<&FpsVisit> = visits
        .iter()
        .filter(|v| v.start < last.start && v.start >= last.start - week_ms && v.samples > 0)
        .collect();
    let weight: i64 = earlier.iter().map(|v| v.samples).sum();
    let weighted = |f: fn(&FpsVisit) -> i64| (weight > 0).then(|| earlier.iter().map(|v| f(v) * v.samples).sum::<i64>() / weight);
    Some(FpsReport { week_avg: weighted(|v| v.avg), week_low1: weighted(|v| v.low1), last })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn visit(day: i64, avg: i64, low1: i64, samples: i64) -> FpsVisit {
        FpsVisit { start: day * 86_400_000, end: day * 86_400_000 + samples * 1000, avg, low1, min: low1, samples, server: "mc.hypixel.net".into() }
    }

    #[test]
    fn the_last_visit_is_compared_with_the_week_before() {
        let visits = [visit(1, 50, 10, 100), visit(5, 100, 40, 300), visit(7, 120, 50, 100), visit(10, 132, 60, 60)];
        let r = fps_report(&visits).unwrap();
        assert_eq!(r.last.avg, 132);
        // days 5 and 7 are within the week (day 1 is not): (100*300 + 120*100) / 400 = 105
        assert_eq!(r.week_avg, Some(105));
        assert_eq!(r.week_low1, Some(42));
        assert_eq!(r.change_percent(), Some(26));
    }

    #[test]
    fn a_first_visit_has_nothing_to_compare() {
        let r = fps_report(&[visit(3, 90, 30, 50)]).unwrap();
        assert_eq!(r.week_avg, None);
        assert_eq!(r.change_percent(), None);
        assert!(fps_report(&[]).is_none());
    }

    #[test]
    fn reads_what_the_mod_writes() {
        let dir = std::env::temp_dir().join(format!("solar-fps-{}", std::process::id()));
        std::fs::create_dir_all(dir.join("solar-fps")).unwrap();
        std::fs::write(
            dir.join("solar-fps").join("1.json"),
            r#"{"start":1,"end":2,"avg":70,"low1":60,"min":60,"samples":31,"server":"mc.hypixel.net"}"#,
        )
        .unwrap();
        std::fs::write(dir.join("solar-fps").join("bad.json"), "{").unwrap();
        let v = fps_visits(&dir);
        assert_eq!(v.len(), 1);
        assert_eq!(v[0].server, "mc.hypixel.net");
        let _ = std::fs::remove_dir_all(&dir);
    }
}
