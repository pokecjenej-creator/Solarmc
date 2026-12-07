//! What counts as a cheat: weighted signatures matched against what a jar contains.
//! The rules are data so new cheats can be added on the server without a launcher release.

use std::collections::{BTreeSet, HashSet};

use serde::{Deserialize, Serialize};

const BUILTIN: &str = include_str!("rules.json");

/// Endings cheat clients put on module class names (`KillauraHack`, `KillAuraModule`).
const MODULE_SUFFIXES: [&str; 4] = ["", "Hack", "Module", "Feature"];

/// Well-known library namespaces whose class names never count as cheat modules
const LIBRARY_PACKAGES: [&str; 7] = [
    "androidx/",
    "kotlin/",
    "kotlinx/",
    "org/jetbrains/",
    "org/apache/",
    "com/google/",
    "org/lwjgl/",
];

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct Rules {
    pub version: u32,
    /// A jar is a cheat once the weights of its distinct matched signatures add up to this
    pub threshold: u32,
    pub signatures: Vec<Signature>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct Signature {
    pub id: String,
    /// Shown to the player when the jar is blocked
    pub label: String,
    pub weight: u32,
    /// Class path prefixes, `/`-separated (`meteordevelopment/meteorclient/`)
    #[serde(default)]
    pub packages: Vec<String>,
    /// Simple class names, case-sensitive, also matched with the usual module suffixes
    #[serde(default)]
    pub class_names: Vec<String>,
    /// Whole string constants, compared ignoring case
    #[serde(default)]
    pub strings: Vec<String>,
    /// Substrings of string constants, case-sensitive (obfuscator watermarks)
    #[serde(default)]
    pub contains: Vec<String>,
    /// `class_names` also match as a word inside a longer name (`AutoClickerInputMixin`,
    /// `MixinAutoTotem`): the name followed by the end or a non-lowercase character
    #[serde(default)]
    pub loose: bool,
    /// Regexes over class paths; the signature matches once `min_count` classes match one
    #[serde(default)]
    pub path_patterns: Vec<String>,
    #[serde(default = "one")]
    pub min_count: u32,
}

fn one() -> u32 {
    1
}

/// Everything read out of a jar and the jars nested in it.
#[derive(Debug, Default)]
pub struct Evidence {
    /// Class paths without `.class` (`net/wurstclient/hacks/KillauraHack`)
    pub classes: HashSet<String>,
    /// Simple class names, inner class part dropped (`KillauraHack`)
    pub simple_names: HashSet<String>,
    /// String constants as they are
    pub strings: HashSet<String>,
}

impl Evidence {
    pub fn add_class(&mut self, path: &str) {
        let path = path.strip_suffix(".class").unwrap_or(path);
        // The game's own classes (named on NeoForge, `Spider`, `Flight`...) say nothing about a mod
        if path.starts_with("net/minecraft/") || path.starts_with("com/mojang/") {
            return;
        }
        self.classes.insert(path.to_owned());
        // Libraries mods bundle have their own `Scaffold` and `Velocity` (Jetpack Compose)
        if LIBRARY_PACKAGES.iter().any(|lib| path.starts_with(lib)) {
            return;
        }
        let simple = path.rsplit('/').next().unwrap_or(path);
        let simple = simple.split('$').next().unwrap_or(simple);
        if !simple.is_empty() {
            self.simple_names.insert(simple.to_owned());
        }
    }

    pub fn add_string(&mut self, text: String) {
        // Class references in the pool name classes too, also when the jar hides its class files
        if text.contains('/') && !text.contains(' ') && !text.contains(';') && !text.contains('(') {
            self.add_class(&text);
        }
        self.strings.insert(text);
    }
}

#[derive(Debug, Clone, Default, Serialize, Deserialize, PartialEq, Eq)]
pub struct Verdict {
    pub score: u32,
    /// Labels of the matched signatures, sorted
    pub found: Vec<String>,
    pub flagged: bool,
}

impl Rules {
    /// The rules this launcher build ships with
    #[must_use]
    pub fn builtin() -> Self {
        serde_json::from_str(BUILTIN).expect("the built-in mod guard rules are valid")
    }

    /// Rules from the server or disk are only used when they look sane
    #[must_use]
    pub fn is_usable(&self) -> bool {
        self.threshold > 0 && !self.signatures.is_empty()
    }

    #[must_use]
    pub fn evaluate(&self, evidence: &Evidence) -> Verdict {
        let lowered: HashSet<String> = evidence.strings.iter().map(|s| s.to_lowercase()).collect();
        let mut found = BTreeSet::new();
        let mut score = 0u32;
        for sig in &self.signatures {
            if sig.matches(evidence, &lowered) && found.insert(sig.label.clone()) {
                score = score.saturating_add(sig.weight);
            }
        }
        Verdict {
            score,
            flagged: score >= self.threshold,
            found: found.into_iter().collect(),
        }
    }
}

impl Signature {
    fn matches(&self, evidence: &Evidence, lowered: &HashSet<String>) -> bool {
        self.matches_paths(evidence)
            || self.loose
                && self.class_names.iter().any(|name| {
                    evidence.simple_names.iter().any(|simple| contains_word(simple, name))
                })
            || self.packages
            .iter()
            .any(|prefix| evidence.classes.iter().any(|class| class.starts_with(prefix.as_str())))
            || self.class_names.iter().any(|name| {
                MODULE_SUFFIXES
                    .iter()
                    .any(|suffix| evidence.simple_names.contains(&format!("{name}{suffix}")))
            })
            || self
                .strings
                .iter()
                .any(|s| lowered.contains(&s.to_lowercase()))
            || self
                .contains
                .iter()
                .any(|needle| evidence.strings.iter().any(|s| s.contains(needle.as_str())))
    }

    fn matches_paths(&self, evidence: &Evidence) -> bool {
        if self.path_patterns.is_empty() {
            return false;
        }
        let patterns: Vec<regex::Regex> = self
            .path_patterns
            .iter()
            .filter_map(|p| regex::Regex::new(p).ok())
            .collect();
        let needed = self.min_count.max(1) as usize;
        evidence
            .classes
            .iter()
            .filter(|class| patterns.iter().any(|re| re.is_match(class)))
            .take(needed)
            .count()
            >= needed
    }
}

/// `name` inside `simple`, not running on into a lowercase letter (`AutoClicker` in
/// `AutoClickerInputMixin`, not `Aura` in `Auras`)
fn contains_word(simple: &str, name: &str) -> bool {
    simple.match_indices(name).any(|(at, _)| {
        !simple[at + name.len()..].starts_with(|c: char| c.is_ascii_lowercase())
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn evidence(classes: &[&str], strings: &[&str]) -> Evidence {
        let mut ev = Evidence::default();
        for c in classes {
            ev.add_class(c);
        }
        for s in strings {
            ev.add_string((*s).to_owned());
        }
        ev
    }

    #[test]
    fn the_builtin_rules_parse_and_are_usable() {
        let rules = Rules::builtin();
        assert!(rules.is_usable());
        let mut ids = HashSet::new();
        assert!(rules.signatures.iter().all(|s| ids.insert(s.id.clone())), "signature ids are unique");
    }

    #[test]
    fn a_known_cheat_client_package_is_flagged_on_its_own() {
        let ev = evidence(&["meteordevelopment/meteorclient/MeteorClient.class"], &[]);
        let verdict = Rules::builtin().evaluate(&ev);
        assert!(verdict.flagged);
        assert_eq!(verdict.found, vec!["Meteor Client"]);
    }

    #[test]
    fn a_renamed_mod_with_combat_modules_is_flagged() {
        let ev = evidence(
            &[
                "xyz/coolmod/feature/KillAuraModule.class",
                "xyz/coolmod/feature/Velocity.class",
                "xyz/coolmod/feature/Reach.class",
            ],
            &[],
        );
        let verdict = Rules::builtin().evaluate(&ev);
        assert!(verdict.flagged, "{verdict:?}");
        assert!(verdict.found.contains(&"Kill Aura".to_owned()));
    }

    #[test]
    fn module_names_hidden_in_strings_are_found() {
        let ev = evidence(&["a/a.class"], &["TriggerBot", "Hits the entity under the crosshair"]);
        assert!(Rules::builtin().evaluate(&ev).flagged);
    }

    #[test]
    fn generic_words_alone_are_not_a_cheat() {
        // Classes and strings ordinary mods have: Sodium, Mouse Tweaks, physics and HUD mods
        let ev = evidence(
            &[
                "net/caffeinemc/mods/sodium/client/SodiumClientMod.class",
                "yalter/mousetweaks/MouseTweaks.class",
                "com/example/physics/Velocity.class",
                "com/example/hud/Reach.class",
                "com/example/camera/Freecam.class",
            ],
            &["velocity", "reach", "speed", "step", "timer", "fly", "scaffolding", "esp"],
        );
        let verdict = Rules::builtin().evaluate(&ev);
        assert!(!verdict.flagged, "{verdict:?}");
    }

    #[test]
    fn references_to_the_games_own_classes_are_ignored() {
        let ev = evidence(
            &[],
            &["net/minecraft/world/entity/monster/Spider", "com/mojang/blaze3d/Fly"],
        );
        assert_eq!(Rules::builtin().evaluate(&ev).score, 0);
    }

    #[test]
    fn library_class_names_are_not_modules() {
        // Jetpack Compose, bundled by polycompose, has both
        let ev = evidence(
            &["androidx/compose/material/Scaffold.class", "androidx/compose/ui/unit/Velocity.class"],
            &[],
        );
        assert_eq!(Rules::builtin().evaluate(&ev).score, 0);
    }

    fn sig(json: &str) -> Signature {
        serde_json::from_str(json).unwrap()
    }

    #[test]
    fn a_loose_name_matches_inside_longer_class_names_only_at_a_word_end() {
        let s = sig(r#"{"id":"a","label":"A","weight":1,"class_names":["AutoClicker"],"loose":true}"#);
        let lowered = HashSet::new();
        assert!(s.matches(&evidence(&["x/AutoClickerInputMixin.class"], &[]), &lowered));
        assert!(s.matches(&evidence(&["x/MixinAutoClicker.class"], &[]), &lowered));
        assert!(!s.matches(&evidence(&["x/AutoClickers.class"], &[]), &lowered));
        let strict = sig(r#"{"id":"a","label":"A","weight":1,"class_names":["AutoClicker"]}"#);
        assert!(!strict.matches(&evidence(&["x/AutoClickerInputMixin.class"], &[]), &lowered));
    }

    #[test]
    fn a_path_pattern_needs_its_minimum_count_of_classes() {
        let s = sig(r#"{"id":"o","label":"O","weight":1,"path_patterns":["^[a-z]/[a-z]/"],"min_count":3}"#);
        let lowered = HashSet::new();
        assert!(!s.matches(&evidence(&["a/b/C.class", "a/b/D.class"], &[]), &lowered));
        assert!(s.matches(&evidence(&["a/b/C.class", "a/b/D.class", "c/d/E.class"], &[]), &lowered));
    }

    #[test]
    fn obfuscated_names_from_a_paid_cheat_are_flagged() {
        // Hashed packages plus short obfuscated names, like the 67 Client and kuzi samples
        let mut classes: Vec<String> =
            (0..30).map(|i| format!("p78e5d1dbaa0b/pd4bc7b9eb14a/C{i}.class")).collect();
        classes.extend((0..120).map(|i| format!("a/a/a/{}.class", (b'a' + (i % 26) as u8) as char)));
        classes.extend((0..120).map(|i| format!("a/b/c/x{i}.class")));
        let refs: Vec<&str> = classes.iter().map(String::as_str).collect();
        let verdict = Rules::builtin().evaluate(&evidence(&refs, &[]));
        assert!(verdict.flagged, "{verdict:?}");
    }

    #[test]
    fn each_signature_counts_once() {
        let ev = evidence(
            &["a/Reach.class", "b/Reach.class", "c/ReachModule.class"],
            &["reach", "Reach"],
        );
        let rules = Rules::builtin();
        let reach = rules.signatures.iter().find(|s| s.id == "reach").unwrap().weight;
        assert_eq!(rules.evaluate(&ev).score, reach);
    }

    #[test]
    fn class_references_in_strings_count_as_classes() {
        let mut ev = Evidence::default();
        ev.add_string("net/wurstclient/WurstClient".to_owned());
        assert!(Rules::builtin().evaluate(&ev).flagged);
    }
}
