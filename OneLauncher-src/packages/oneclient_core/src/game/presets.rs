//! Solar: one-click video presets written into a version's options.txt (and Iris' shader switch):
//! PvP (low detail, most FPS), Balanced, and Building (far view, shaders on).
//! Keys for older versions (fancyGraphics, ao as a number) are written too; the game ignores what it doesn't know.

use std::path::Path;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Preset {
    Pvp,
    Balanced,
    Building,
}

impl Preset {
    pub const ALL: [Self; 3] = [Self::Pvp, Self::Balanced, Self::Building];

    #[must_use]
    pub fn name(self) -> &'static str {
        match self {
            Self::Pvp => "PvP",
            Self::Balanced => "Balanced",
            Self::Building => "Building",
        }
    }

    #[must_use]
    pub fn description(self) -> &'static str {
        match self {
            Self::Pvp => "Low detail, short view, no V-Sync: the most FPS.",
            Self::Balanced => "Fancy graphics and a medium view distance.",
            Self::Building => "Far view, smooth lighting and shaders on.",
        }
    }

    /// The options.txt lines this preset sets.
    #[must_use]
    pub fn options(self) -> &'static [(&'static str, &'static str)] {
        match self {
            Self::Pvp => &[
                ("renderDistance", "8"),
                ("simulationDistance", "6"),
                ("graphicsMode", "0"),
                ("fancyGraphics", "false"),
                ("particles", "2"),
                ("entityShadows", "false"),
                ("maxFps", "260"),
                ("enableVsync", "false"),
                ("ao", "false"),
                ("biomeBlendRadius", "0"),
                ("renderClouds", "\"false\""),
                ("entityDistanceScaling", "0.75"),
            ],
            Self::Balanced => &[
                ("renderDistance", "12"),
                ("simulationDistance", "8"),
                ("graphicsMode", "1"),
                ("fancyGraphics", "true"),
                ("particles", "1"),
                ("entityShadows", "true"),
                ("maxFps", "144"),
                ("enableVsync", "false"),
                ("ao", "true"),
                ("biomeBlendRadius", "2"),
                ("renderClouds", "\"fast\""),
                ("entityDistanceScaling", "1.0"),
            ],
            Self::Building => &[
                ("renderDistance", "20"),
                ("simulationDistance", "12"),
                ("graphicsMode", "1"),
                ("fancyGraphics", "true"),
                ("particles", "0"),
                ("entityShadows", "true"),
                ("maxFps", "120"),
                ("enableVsync", "true"),
                ("ao", "true"),
                ("biomeBlendRadius", "5"),
                ("renderClouds", "\"true\""),
                ("entityDistanceScaling", "1.5"),
            ],
        }
    }

    fn shaders(self) -> bool {
        self == Self::Building
    }
}

/// `text` with each key set to its value (lines replaced in place, missing keys added at the end).
#[must_use]
pub fn set_options(text: &str, pairs: &[(&str, &str)]) -> String {
    let mut done = vec![false; pairs.len()];
    let mut out: Vec<String> = text
        .lines()
        .map(|line| {
            let key = line.split_once(':').map(|(k, _)| k);
            match key.and_then(|k| pairs.iter().position(|(pk, _)| *pk == k)) {
                Some(i) => {
                    done[i] = true;
                    format!("{}:{}", pairs[i].0, pairs[i].1)
                }
                None => line.to_string(),
            }
        })
        .collect();
    for (i, (k, v)) in pairs.iter().enumerate() {
        if !done[i] {
            out.push(format!("{k}:{v}"));
        }
    }
    let mut joined = out.join("\n");
    joined.push('\n');
    joined
}

/// The preset whose values options.txt has now, if any.
#[must_use]
pub fn current_preset(text: &str) -> Option<Preset> {
    let value = |key: &str| text.lines().find_map(|l| l.split_once(':').filter(|(k, _)| *k == key).map(|(_, v)| v.trim()));
    Preset::ALL
        .into_iter()
        .find(|p| ["renderDistance", "graphicsMode", "particles", "maxFps"].iter().all(|k| {
            let want = p.options().iter().find(|(pk, _)| pk == k).map(|(_, v)| *v);
            value(k).is_some() && value(k) == want
        }))
}

/// Writes the preset into `<game dir>/options.txt` and switches Iris' shaders when Iris is set up.
pub fn apply_preset(game_dir: &Path, preset: Preset) -> std::io::Result<()> {
    std::fs::create_dir_all(game_dir)?;
    let options = game_dir.join("options.txt");
    let text = std::fs::read_to_string(&options).unwrap_or_default();
    std::fs::write(&options, set_options(&text, preset.options()))?;
    let iris = game_dir.join("config").join("iris.properties");
    if let Ok(text) = std::fs::read_to_string(&iris) {
        let value = if preset.shaders() { "true" } else { "false" };
        let next: Vec<String> = text
            .lines()
            .map(|l| if l.starts_with("enableShaders=") { format!("enableShaders={value}") } else { l.to_string() })
            .collect();
        let mut next = next.join("\n");
        if !next.contains("enableShaders=") {
            next.push_str(&format!("\nenableShaders={value}"));
        }
        std::fs::write(&iris, next + "\n")?;
    }
    Ok(())
}

/// The preset options.txt matches now.
#[must_use]
pub fn preset_of(game_dir: &Path) -> Option<Preset> {
    std::fs::read_to_string(game_dir.join("options.txt")).ok().and_then(|t| current_preset(&t))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn keys_are_replaced_in_place_and_missing_ones_added() {
        let text = "version:3955\nrenderDistance:32\nkey_key.jump:key.keyboard.space\n";
        let out = set_options(text, &[("renderDistance", "8"), ("maxFps", "260")]);
        assert_eq!(out, "version:3955\nrenderDistance:8\nkey_key.jump:key.keyboard.space\nmaxFps:260\n");
    }

    #[test]
    fn the_preset_is_recognised_after_applying_it() {
        let dir = std::env::temp_dir().join(format!("solar-preset-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(dir.join("config")).unwrap();
        std::fs::write(dir.join("options.txt"), "renderDistance:12\nkey_key.attack:key.mouse.left\n").unwrap();
        std::fs::write(dir.join("config").join("iris.properties"), "shaderPack=Complementary.zip\nenableShaders=false\n").unwrap();

        apply_preset(&dir, Preset::Building).unwrap();
        assert_eq!(preset_of(&dir), Some(Preset::Building));
        let iris = std::fs::read_to_string(dir.join("config").join("iris.properties")).unwrap();
        assert!(iris.contains("enableShaders=true") && iris.contains("shaderPack=Complementary.zip"));
        assert!(std::fs::read_to_string(dir.join("options.txt")).unwrap().contains("key_key.attack:key.mouse.left"));

        apply_preset(&dir, Preset::Pvp).unwrap();
        assert_eq!(preset_of(&dir), Some(Preset::Pvp));
        assert!(std::fs::read_to_string(dir.join("config").join("iris.properties")).unwrap().contains("enableShaders=false"));
        let _ = std::fs::remove_dir_all(&dir);
    }

    #[test]
    fn hand_tuned_settings_are_no_preset() {
        assert_eq!(current_preset("renderDistance:17\ngraphicsMode:1\n"), None);
    }
}
