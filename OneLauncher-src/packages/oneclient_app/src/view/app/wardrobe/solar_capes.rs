//! Solar Client capes in the wardrobe preview, animated like in game.
//!
//! The server only has one still picture per cape, so animated capes stood still in the preview. The frames
//! (`textures/capes/<id>_<n>.png`) are embedded from the mod's own resources and stacked into the vertical sheet the
//! renderer plays. Frame times follow the mod's `CapeCatalog`: 125 ms, the snowman cape 200 ms.

use std::cell::RefCell;
use std::collections::HashMap;
use std::io::Cursor;

use bytes::Bytes;

#[derive(rust_embed::RustEmbed)]
#[folder = "../../../Rclient/mod/src/main/resources/assets/rclient/textures/capes/"]
#[include = "*.png"]
struct CapeTextures;

const FRAME_MS: u32 = 125;

fn frame_ms(id: &str) -> u32 {
    if id == "cape_snowman" { 200 } else { FRAME_MS }
}

thread_local! {
    static CACHE: RefCell<HashMap<String, Option<(Bytes, u32)>>> = RefCell::new(HashMap::new());
}

/// The texture of the Solar cape `id` and how long one frame lasts in ms (0 for a still cape), or `None` for capes
/// the launcher does not ship (newer ones come from the server instead).
pub fn sheet(id: &str) -> Option<(Bytes, u32)> {
    if !id.chars().all(|c| c.is_ascii_lowercase() || c.is_ascii_digit() || c == '_') {
        return None;
    }
    CACHE.with(|cache| cache.borrow_mut().entry(id.to_string()).or_insert_with(|| build(id)).clone())
}

fn file(name: &str) -> Option<Vec<u8>> {
    CapeTextures::get(name).map(|f| f.data.into_owned())
}

fn build(id: &str) -> Option<(Bytes, u32)> {
    let frames: Vec<Vec<u8>> = (0..).map_while(|n| file(&format!("{id}_{n}.png"))).collect();
    if frames.len() < 2 {
        return file(&format!("{id}.png")).map(|still| (Bytes::from(still), 0));
    }
    let frames: Vec<image::RgbaImage> = frames
        .iter()
        .map(|png| image::load_from_memory(png).ok().map(|i| i.to_rgba8()))
        .collect::<Option<_>>()?;
    let (w, h) = frames[0].dimensions();
    let mut sheet = image::RgbaImage::new(w, h * frames.len() as u32);
    for (n, frame) in frames.iter().enumerate() {
        // a frame of another size would break the sheet: scale it to the first one
        let frame = if frame.dimensions() == (w, h) {
            frame.clone()
        } else {
            image::imageops::resize(frame, w, h, image::imageops::FilterType::Nearest)
        };
        image::imageops::replace(&mut sheet, &frame, 0, (h * n as u32) as i64);
    }
    let mut png = Vec::new();
    sheet.write_to(&mut Cursor::new(&mut png), image::ImageFormat::Png).ok()?;
    Some((Bytes::from(png), frame_ms(id)))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn size(png: &[u8]) -> (u32, u32) {
        image::load_from_memory(png).unwrap().to_rgba8().dimensions()
    }

    #[test]
    fn an_animated_cape_is_a_sheet_of_all_its_frames() {
        let (png, ms) = sheet("anim_aurora").expect("anim_aurora is shipped");
        let (w, h) = size(&png);
        assert_eq!(h, w / 2 * 8, "8 frames of a 2:1 cape");
        assert_eq!(ms, 125);
    }

    #[test]
    fn the_snowman_cape_plays_its_slower_story() {
        let (png, ms) = sheet("cape_snowman").expect("cape_snowman is shipped");
        let (w, h) = size(&png);
        assert_eq!(h, w / 2 * 60);
        assert_eq!(ms, 200);
    }

    #[test]
    fn a_still_cape_is_its_own_picture() {
        let (png, ms) = sheet("classic").expect("classic is shipped");
        let (w, h) = size(&png);
        assert_eq!(h, w / 2);
        assert_eq!(ms, 0);
    }

    #[test]
    fn unknown_and_unsafe_ids_have_no_cape() {
        assert!(sheet("nope_not_a_cape").is_none());
        assert!(sheet("../secret").is_none());
    }
}
