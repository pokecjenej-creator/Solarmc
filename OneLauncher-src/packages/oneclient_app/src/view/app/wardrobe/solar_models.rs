//! Solar Client store cosmetics (hats, wings, pets, auras, boots...) in the wardrobe's 3D preview.
//!
//! The mod describes each one as data (`Rclient/mod/.../assets/rclient/cosmetics/<id>.json`: cubes in Java model
//! pixels, y down, an attach point and simple animations) with a 64x64 texture. This turns that definition into the
//! Bedrock geometry and animation the preview's renderer draws, so the preview shows what other players see in game.
//! Both files are embedded from the mod's own resources, so the launcher never drifts from the mod.

use std::cell::RefCell;
use std::collections::HashMap;

use bytes::Bytes;
use oneclient_polyplus::api::BodySlot;
use serde::Deserialize;
use serde_json::{Value, json};

use crate::hooks::wardrobe::CosmeticBundle;

#[derive(rust_embed::RustEmbed)]
#[folder = "../../../Rclient/mod/src/main/resources/assets/rclient/"]
#[include = "cosmetics/*.json"]
#[include = "textures/cosmetics/*.png"]
struct ModAssets;

/// The mod's hand-written items (halos, crowns, older auras and boots), recorded in game by the mod's
/// `CosmeticRecordGameTest`: every cube with its transform 10 times a second over 10 seconds.
#[derive(rust_embed::RustEmbed)]
#[folder = "../../../Rclient/cosmetics/recorded/"]
#[include = "*.json"]
struct Recorded;

#[derive(Deserialize)]
struct Recording {
    slot: String,
    fps: f32,
    tracks: Vec<Track>,
}

#[derive(Deserialize)]
struct Track {
    leg: i32,
    #[serde(default)]
    glow: bool,
    from: [f32; 3],
    size: [f32; 3],
    #[serde(default)]
    inflate: f32,
    uv: [f32; 2],
    /// Per frame: translation (pixels, y down), ZYX rotation (degrees), scale; None when not drawn.
    keys: Vec<Option<[f32; 9]>>,
}

/// Store slots that hold a 3D model, in the order the store lists them.
pub const MODEL_SLOTS: [&str; 6] = ["hat", "face", "back", "pet", "aura", "boots"];

#[derive(Deserialize)]
struct Def {
    slot: String,
    attach: String,
    parts: Vec<Part>,
    #[serde(default)]
    anims: Vec<Anim>,
}

#[derive(Deserialize)]
struct Part {
    name: String,
    #[serde(default)]
    parent: Option<String>,
    origin: [f32; 3],
    size: [f32; 3],
    pivot: [f32; 3],
    #[serde(default)]
    rot: [f32; 3],
    #[serde(default)]
    swatch: u32,
    #[serde(default)]
    glow: bool,
    #[serde(default)]
    inflate: f32,
}

#[derive(Deserialize)]
struct Anim {
    #[serde(rename = "type")]
    kind: String,
    #[serde(default)]
    part: Option<String>,
    #[serde(default)]
    args: Vec<f32>,
}

/// Game ticks, as the mod's animations count time.
const TICKS: &str = "(q.anim_time * 20)";
const DEG_PER_RAD: f32 = 57.295_78;
/// The animations loop forever; the renderer needs a length.
const ANIMATION_LENGTH: f32 = 3600.;

/// The preview slot a Solar store slot draws in, and the Poly+ slots it covers (in game Solar wins there).
fn covers(slot: &str) -> &'static [BodySlot] {
    match slot {
        "hat" => &[BodySlot::Hat],
        "face" => &[BodySlot::Glasses],
        "back" => &[BodySlot::Wings, BodySlot::Backpack],
        "pet" => &[BodySlot::Pet, BodySlot::Shoulder],
        "aura" => &[BodySlot::Aura],
        "boots" => &[BodySlot::Boots],
        _ => &[],
    }
}

/// The slot the model is drawn as. The models name their own player bones, so this only keeps the Poly+ particle
/// colour (which tints the Aura slot) off Solar's auras.
fn render_slot(slot: &str) -> Option<BodySlot> {
    Some(match slot {
        "hat" => BodySlot::Hat,
        "face" => BodySlot::Glasses,
        "back" => BodySlot::Wings,
        "pet" => BodySlot::Shoulder,
        "aura" => BodySlot::Backpack,
        "boots" => BodySlot::Boots,
        _ => return None,
    })
}

thread_local! {
    static CACHE: RefCell<HashMap<String, Option<Built>>> = RefCell::new(HashMap::new());
}

#[derive(Clone)]
struct Built {
    covers: &'static [BodySlot],
    slot: BodySlot,
    bundle: CosmeticBundle,
}

fn cached(id: &str) -> Option<Built> {
    CACHE.with(|cache| cache.borrow_mut().entry(id.to_string()).or_insert_with(|| build(id)).clone())
}

/// The preview model of the Solar store item `id`, or `None` for items without one (capes, emotes, unknown ids).
pub fn bundle(id: &str) -> Option<(BodySlot, CosmeticBundle)> {
    cached(id).map(|built| (built.slot, built.bundle))
}

/// The Poly+ slots the Solar item `id` covers (empty when it has no model).
pub fn covered(id: &str) -> &'static [BodySlot] {
    cached(id).map_or(&[], |built| built.covers)
}

fn build(id: &str) -> Option<Built> {
    if !id.chars().all(|c| c.is_ascii_lowercase() || c.is_ascii_digit() || c == '_') {
        return None;
    }
    let texture = ModAssets::get(&format!("textures/cosmetics/{id}.png"))
        .map(|file| Bytes::copy_from_slice(&file.data));
    let (slot, (geometry, animation)) = if let Some(json) = ModAssets::get(&format!("cosmetics/{id}.json")) {
        let def: Def = match serde_json::from_slice(&json.data) {
            Ok(def) => def,
            Err(err) => {
                tracing::warn!("Solar cosmetic {id} could not be read: {err}");
                return None;
            }
        };
        (def.slot.clone(), convert(id, &def))
    } else {
        let json = Recorded::get(&format!("{id}.json"))?;
        let rec: Recording = match serde_json::from_slice(&json.data) {
            Ok(rec) => rec,
            Err(err) => {
                tracing::warn!("Solar cosmetic recording {id} could not be read: {err}");
                return None;
            }
        };
        (rec.slot.clone(), convert_recorded(id, &rec))
    };
    Some(Built {
        covers: covers(&slot),
        slot: render_slot(&slot)?,
        bundle: CosmeticBundle {
            geometry: Some(Bytes::from(geometry.to_string())),
            animation: animation.map(|a| Bytes::from(a.to_string())),
            texture,
            sheet: None,
            pet: None,
        },
    })
}

/// Where the mod draws a model from: the player bone it follows and that point in Bedrock model space
/// (Java pixels with y up from the feet: x, 24 - y, z). Leg models are drawn once per leg.
fn anchors(attach: &str) -> &'static [(&'static str, [f32; 3])] {
    match attach {
        "head" => &[("head", [0., 24., 0.])],
        "back" => &[("body", [0., 24., 2.])],
        // pets float beside the right shoulder, a bit above it
        "shoulder" => &[("body", [-11., 30., 0.])],
        "legs" => &[("rightLeg", [-1.9, 12., 0.]), ("leftLeg", [1.9, 12., 0.])],
        _ => &[("body", [0., 24., 0.])],
    }
}

/// Three expressions (x, y, z) that add up the animations on one bone channel.
#[derive(Default)]
struct Channel([Vec<String>; 3]);

impl Channel {
    fn add(&mut self, axis: usize, expr: String) {
        self.0[axis].push(expr);
    }

    fn to_json(&self) -> Option<Value> {
        if self.0.iter().all(Vec::is_empty) {
            return None;
        }
        Some(json!(self.0.each_ref().map(|terms| {
            if terms.is_empty() { "0".to_string() } else { terms.join(" + ") }
        })))
    }
}

#[derive(Default)]
struct BoneAnim {
    rotation: Channel,
    position: Channel,
}

/// One of the mod's animations as Bedrock channels. Rotations are in the same degrees as the mod's (see
/// `plusrenderer::math::bedrock_rotation`); positions in model space are y up, the mod's are y down.
/// `pulse` (brightness) and `follow` (pets turning with the head) have no counterpart here and are left out.
fn animate(anim: &Anim, out: &mut BoneAnim) {
    let g = |i: usize| anim.args.get(i).copied().unwrap_or(0.);
    let sin = |speed: f32| format!("math.sin({TICKS} * {})", speed * DEG_PER_RAD);
    match anim.kind.as_str() {
        "spin" => {
            let axis = (g(1) as usize).min(2);
            out.rotation.add(axis, format!("{TICKS} * {}", g(0)));
        }
        "bob" => out.position.add(1, format!("{} * {}", -g(0), sin(g(1)))),
        "flap" => out.rotation.add(
            1,
            format!(
                "{} + {} * (0.5 + 0.5 * math.sin({TICKS} * {}))",
                g(0),
                g(1) - g(0),
                g(2) * 360.
            ),
        ),
        "sway" => out.rotation.add(2, format!("{} * {}", g(0), sin(g(1)))),
        _ => {}
    }
}

/// Bedrock geometry (and animation, when the model moves) for a Solar cosmetic definition.
fn convert(id: &str, def: &Def) -> (Value, Option<Value>) {
    let orbit = def
        .anims
        .iter()
        .find(|a| a.part.is_none() && a.kind == "orbit")
        .map(|a| a.args.clone());
    let copies = orbit.as_ref().map_or(1, |o| (o.get(1).copied().unwrap_or(1.) as usize).clamp(1, 32));

    let mut bones = Vec::new();
    let mut anims: Vec<(String, BoneAnim)> = Vec::new();
    for (leg, (player_bone, anchor)) in anchors(&def.attach).iter().enumerate() {
        for copy in 0..copies {
            let prefix = format!("s{leg}_{copy}_");
            // orbit: each copy circles the anchor; whole: the model's own animations, about the anchor
            let orbit_bone = format!("{prefix}orbit");
            let whole_bone = format!("{prefix}whole");
            bones.push(json!({ "name": orbit_bone, "parent": player_bone, "pivot": anchor }));
            bones.push(json!({ "name": whole_bone, "parent": orbit_bone, "pivot": anchor }));
            if let Some(o) = &orbit {
                let g = |i: usize| o.get(i).copied().unwrap_or(0.);
                let angle = format!("{TICKS} * {} + {}", g(2) * DEG_PER_RAD, copy as f32 * 360. / copies as f32);
                let mut path = BoneAnim::default();
                path.position.add(0, format!("{} * math.cos({angle})", g(0)));
                path.position.add(1, format!("{}", -g(3)));
                path.position.add(2, format!("{} * math.sin({angle})", g(0)));
                anims.push((orbit_bone.clone(), path));
            }
            let mut whole = BoneAnim::default();
            for anim in def.anims.iter().filter(|a| a.part.is_none()) {
                animate(anim, &mut whole);
            }
            anims.push((whole_bone.clone(), whole));

            // Parts: a pivot is relative to its parent's (or the anchor), a cube's origin to its own pivot.
            let mut pivots: HashMap<&str, ([f32; 3], String)> = HashMap::new();
            for part in &def.parts {
                let (base, parent) = part
                    .parent
                    .as_deref()
                    .and_then(|p| pivots.get(p).cloned())
                    .unwrap_or((*anchor, whole_bone.clone()));
                let pivot = [base[0] + part.pivot[0], base[1] - part.pivot[1], base[2] + part.pivot[2]];
                let name = format!("{prefix}{}{}", if part.glow { "glow_" } else { "" }, part.name);
                let [ox, oy, oz] = part.origin;
                let sy = part.size[1];
                bones.push(json!({
                    "name": name,
                    "parent": parent,
                    "pivot": pivot,
                    "rotation": part.rot,
                    "cubes": [{
                        "origin": [pivot[0] + ox, pivot[1] - oy - sy, pivot[2] + oz],
                        "size": part.size,
                        "inflate": part.inflate,
                        "uv": [(part.swatch % 2) as f32 * 32., (part.swatch / 2) as f32 * 16.],
                    }],
                }));
                let mut own = BoneAnim::default();
                for anim in def.anims.iter().filter(|a| a.part.as_deref() == Some(part.name.as_str())) {
                    animate(anim, &mut own);
                }
                anims.push((name.clone(), own));
                pivots.insert(part.name.as_str(), (pivot, name));
            }
        }
    }

    let geometry = json!({
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": format!("geometry.solar.{id}"),
                "texture_width": 64,
                "texture_height": 64,
            },
            "bones": bones,
        }],
    });

    let moving: serde_json::Map<String, Value> = anims
        .into_iter()
        .filter_map(|(bone, anim)| {
            let mut channels = serde_json::Map::new();
            if let Some(r) = anim.rotation.to_json() {
                channels.insert("rotation".into(), r);
            }
            if let Some(p) = anim.position.to_json() {
                channels.insert("position".into(), p);
            }
            (!channels.is_empty()).then(|| (bone, Value::Object(channels)))
        })
        .collect();
    let animation = (!moving.is_empty()).then(|| {
        json!({
            "format_version": "1.8.0",
            "animations": {
                "animation.solar.idle": {
                    "loop": true,
                    "animation_length": ANIMATION_LENGTH,
                    "bones": moving,
                },
            },
        })
    });
    (geometry, animation)
}

/// Rounds to 3 decimals, which keeps the animation JSON small.
fn r3(v: f32) -> f32 {
    (v * 1000.).round() / 1000.
}

/// A keyframe channel: one value when it never changes, else a time -> value map.
fn keyframes(values: &[[f32; 3]], fps: f32) -> Option<Value> {
    let first = values.first()?;
    if values.iter().all(|v| v == first) {
        return Some(json!(first.map(r3)));
    }
    let map: serde_json::Map<String, Value> = values
        .iter()
        .enumerate()
        .map(|(i, v)| (format!("{:.2}", i as f32 / fps), json!(v.map(r3))))
        .collect();
    Some(Value::Object(map))
}

/// Bedrock geometry and a looping keyframe animation for a recorded hand-written item: one bone per cube, pivoted
/// at the item's attach point, moved frame by frame exactly as the mod drew it.
fn convert_recorded(id: &str, rec: &Recording) -> (Value, Option<Value>) {
    let attach = match rec.slot.as_str() {
        "hat" => "head",
        "boots" => "legs",
        _ => "root",
    };
    let anchors = anchors(attach);
    let fps = rec.fps.max(1.);
    let mut bones = Vec::new();
    let mut moving = serde_json::Map::new();
    for (n, track) in rec.tracks.iter().enumerate() {
        let Some(&(player_bone, anchor)) = anchors.get(track.leg.max(0) as usize) else {
            continue;
        };
        // a frame without the cube keeps the nearest pose, shrunk to nothing
        let Some(seen) = track.keys.iter().flatten().next().copied() else {
            continue;
        };
        let mut last = seen;
        let frames: Vec<([f32; 9], bool)> = track
            .keys
            .iter()
            .map(|k| match k {
                Some(k) => {
                    last = *k;
                    (*k, true)
                }
                None => (last, false),
            })
            .collect();
        let name = format!("{}rec{n}", if track.glow { "glow_" } else { "" });
        let [fx, fy, fz] = track.from;
        bones.push(json!({
            "name": name,
            "parent": player_bone,
            "pivot": anchor,
            "cubes": [{
                "origin": [anchor[0] + fx, anchor[1] - fy - track.size[1], anchor[2] + fz],
                "size": track.size,
                "inflate": track.inflate,
                "uv": track.uv,
            }],
        }));
        let position: Vec<[f32; 3]> = frames.iter().map(|(k, _)| [k[0], -k[1], k[2]]).collect();
        let rotation: Vec<[f32; 3]> = frames.iter().map(|(k, _)| [k[3], k[4], k[5]]).collect();
        let scale: Vec<[f32; 3]> = frames
            .iter()
            .map(|(k, shown)| if *shown { [k[6], k[7], k[8]] } else { [0.; 3] })
            .collect();
        let mut channels = serde_json::Map::new();
        for (key, values, rest) in [
            ("position", &position, [0.; 3]),
            ("rotation", &rotation, [0.; 3]),
            ("scale", &scale, [1.; 3]),
        ] {
            match keyframes(values, fps) {
                Some(Value::Array(a)) if a == json!(rest).as_array().cloned().unwrap_or_default() => {}
                Some(v) => {
                    channels.insert(key.into(), v);
                }
                None => {}
            }
        }
        if !channels.is_empty() {
            moving.insert(name, Value::Object(channels));
        }
    }

    let geometry = json!({
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": format!("geometry.solar.{id}"),
                "texture_width": 64,
                "texture_height": 64,
            },
            "bones": bones,
        }],
    });
    let length = rec.tracks.iter().map(|t| t.keys.len()).max().unwrap_or(1).saturating_sub(1) as f32 / fps;
    let animation = (!moving.is_empty()).then(|| {
        json!({
            "format_version": "1.8.0",
            "animations": {
                "animation.solar.idle": {
                    "loop": true,
                    "animation_length": length,
                    "bones": moving,
                },
            },
        })
    });
    (geometry, animation)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn ids() -> Vec<String> {
        ModAssets::iter()
            .filter_map(|path| {
                path.strip_prefix("cosmetics/")
                    .and_then(|p| p.strip_suffix(".json"))
                    .map(str::to_string)
            })
            .collect()
    }

    #[test]
    fn every_solar_model_is_embedded_with_its_texture() {
        let ids = ids();
        assert!(ids.len() >= 150, "only {} Solar models embedded", ids.len());
        for id in &ids {
            let (_, bundle) = bundle(id).unwrap_or_else(|| panic!("{id} has no preview model"));
            assert!(bundle.texture.is_some(), "{id} has no texture");
        }
    }

    #[test]
    fn every_solar_model_parses_and_animates_in_the_renderer() {
        for id in ids() {
            let (_, bundle) = bundle(&id).unwrap();
            let geometry = std::str::from_utf8(bundle.geometry.as_deref().unwrap()).unwrap();
            let model = plusrenderer::bedrock::parse_one(geometry)
                .unwrap_or_else(|err| panic!("{id}: geometry does not parse: {err}"));
            assert!(model.bones.iter().any(|b| !b.cubes.is_empty()), "{id} draws nothing");
            if let Some(animation) = bundle.animation.as_deref() {
                let mut scene = plusrenderer::Scene::default();
                scene.load_player(0, plusrenderer::Arms::Wide);
                scene.load_cosmetic(1, model, plusrenderer::BodySlot::Hat, None, Some([64, 64]));
                scene
                    .load_animation(1, std::str::from_utf8(animation).unwrap())
                    .unwrap_or_else(|err| panic!("{id}: animation does not load: {err}"));
            }
        }
    }

    #[test]
    fn a_hat_sits_on_the_head_at_neck_height() {
        let def: Def = serde_json::from_str(
            r#"{"slot":"hat","attach":"head","parts":[
                {"name":"brim","origin":[-5,-9,-5],"size":[10,1,10],"pivot":[0,0,0],"swatch":1,"glow":true}]}"#,
        )
        .unwrap();
        let (geometry, animation) = convert("test", &def);
        let bones = geometry["minecraft:geometry"][0]["bones"].as_array().unwrap();
        let brim = bones.iter().find(|b| b["name"] == "s0_0_glow_brim").expect("a glowing brim bone");
        assert_eq!(bones[0]["parent"], "head");
        assert_eq!(brim["pivot"], json!([0., 24., 0.]));
        // 9 px above the neck (y down in the mod) and 1 px thick: 32..33 above the feet
        assert_eq!(brim["cubes"][0]["origin"], json!([-5., 32., -5.]));
        assert_eq!(brim["cubes"][0]["uv"], json!([32., 0.]));
        assert!(animation.is_none());
    }

    #[test]
    fn boots_are_drawn_on_both_legs() {
        let def: Def = serde_json::from_str(
            r#"{"slot":"boots","attach":"legs","parts":[
                {"name":"b","origin":[-2,10,-2],"size":[4,2,4],"pivot":[0,0,0]}]}"#,
        )
        .unwrap();
        let (geometry, _) = convert("test", &def);
        let parents: Vec<&str> = geometry["minecraft:geometry"][0]["bones"]
            .as_array()
            .unwrap()
            .iter()
            .filter_map(|b| b["parent"].as_str())
            .filter(|p| p.ends_with("Leg"))
            .collect();
        assert_eq!(parents, ["rightLeg", "leftLeg"]);
    }

    #[test]
    fn an_orbiting_aura_has_one_copy_per_orbiter_and_moves() {
        let def: Def = serde_json::from_str(
            r#"{"slot":"aura","attach":"root","parts":[
                {"name":"p","origin":[0,0,0],"size":[1,1,1],"pivot":[0,0,0]}],
               "anims":[{"type":"orbit","args":[9,4,0.03,8]},{"type":"bob","args":[6,0.08],"part":"p"}]}"#,
        )
        .unwrap();
        let (geometry, animation) = convert("test", &def);
        let cubes = geometry["minecraft:geometry"][0]["bones"]
            .as_array()
            .unwrap()
            .iter()
            .filter(|b| b.get("cubes").is_some())
            .count();
        assert_eq!(cubes, 4);
        let bones = &animation.unwrap()["animations"]["animation.solar.idle"]["bones"];
        assert!(bones["s0_3_orbit"]["position"][0].as_str().unwrap().contains("math.cos"));
        assert!(bones["s0_0_p"]["position"][1].as_str().unwrap().contains("math.sin"));
    }

    #[test]
    fn solar_wings_take_the_place_of_poly_wings_and_backpacks() {
        assert_eq!(covered("wings_phoenix"), [BodySlot::Wings, BodySlot::Backpack]);
        assert!(covered("none").is_empty());
    }

    /// Writes what the preview draws for a set of Solar items to $SOLAR_PREVIEW_PNG, to look at by eye:
    /// `SOLAR_PREVIEW_PNG=out.png cargo test -p oneclient_app --lib solar_preview_picture -- --ignored`
    #[test]
    #[ignore]
    fn solar_preview_picture() {
        let path = std::env::var("SOLAR_PREVIEW_PNG").expect("SOLAR_PREVIEW_PNG");
        let ids = std::env::var("SOLAR_PREVIEW_IDS")
            .unwrap_or_else(|_| "halo_sun,wings_phoenix,face_shades,boots_gold,aura_coins".into());
        let cosmetics = ids.split(',').filter_map(bundle).collect();
        let png = crate::components::player_model::render_png(cosmetics, &[30., 150., 270.], 1.5);
        std::fs::write(path, png).unwrap();
    }

    #[test]
    fn every_hand_written_item_has_a_recorded_preview_model() {
        let recorded: Vec<String> = Recorded::iter()
            .filter_map(|p| p.strip_suffix(".json").map(str::to_string))
            .collect();
        assert!(recorded.len() >= 39, "only {} recordings", recorded.len());
        for id in &recorded {
            let (_, bundle) = bundle(id).unwrap_or_else(|| panic!("{id} has no preview model"));
            assert!(bundle.texture.is_some(), "{id} has no texture");
            let geometry = std::str::from_utf8(bundle.geometry.as_deref().unwrap()).unwrap();
            let model = plusrenderer::bedrock::parse_one(geometry).unwrap_or_else(|e| panic!("{id}: {e}"));
            assert!(model.bones.iter().any(|b| !b.cubes.is_empty()), "{id} draws nothing");
            if let Some(animation) = bundle.animation.as_deref() {
                let mut scene = plusrenderer::Scene::default();
                scene.load_player(0, plusrenderer::Arms::Wide);
                scene.load_cosmetic(1, model, plusrenderer::BodySlot::Hat, None, Some([64, 64]));
                scene
                    .load_animation(1, std::str::from_utf8(animation).unwrap())
                    .unwrap_or_else(|e| panic!("{id}: animation does not load: {e}"));
            }
        }
    }

    #[test]
    fn recorded_halos_crowns_and_ears_are_hats() {
        for id in ["halo_sun", "crown_flame", "cat_ears", "wizard_hat"] {
            assert_eq!(bundle(id).map(|(slot, _)| slot), Some(render_slot("hat").unwrap()), "{id}");
        }
        assert!(bundle("aura_hearts").is_some());
        assert!(bundle("boots_flame").is_some());
    }

    #[test]
    fn capes_emotes_and_unknown_ids_have_no_model() {
        assert!(bundle("none").is_none());
        assert!(bundle("../secret").is_none());
        assert!(bundle("gold").is_none());
    }
}
