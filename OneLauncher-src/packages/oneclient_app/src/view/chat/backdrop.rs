//! Solar: chat backgrounds, picked in Settings > Appearance and drawn behind the messages.

use freya::prelude::*;

/// (id, name) of every chat background, in the order the picker shows them.
pub const CHAT_BACKGROUNDS: [(&str, &str); 7] = [
    ("none", "Plain"),
    ("night", "Solar Night"),
    ("sunrise", "Sunrise"),
    ("winter", "Winter"),
    ("aurora", "Aurora"),
    ("forest", "Forest"),
    ("candy", "Candy Cane"),
];

/// Top-to-bottom colours of a background as (a, r, g, b, stop %); empty for "none".
/// An unknown id (from a newer launcher) falls back to Solar Night.
pub fn stops(id: &str) -> &'static [(u8, u8, u8, u8, f32)] {
    match id {
        "none" => &[],
        "sunrise" => &[(255, 40, 18, 52, 0.), (255, 120, 40, 60, 55.), (255, 214, 104, 40, 100.)],
        "winter" => &[(255, 14, 26, 48, 0.), (255, 34, 64, 104, 60.), (255, 150, 186, 220, 100.)],
        "aurora" => &[(255, 8, 14, 30, 0.), (255, 16, 92, 84, 45.), (255, 60, 40, 110, 100.)],
        "forest" => &[(255, 10, 22, 16, 0.), (255, 22, 56, 34, 60.), (255, 64, 92, 40, 100.)],
        "candy" => &[(255, 52, 10, 20, 0.), (255, 120, 24, 40, 55.), (255, 230, 190, 196, 100.)],
        _ => &[(255, 12, 8, 24, 0.), (255, 34, 18, 44, 65.), (255, 72, 28, 36, 100.)],
    }
}

/// True if the id is one the picker knows.
pub fn known(id: &str) -> bool {
    CHAT_BACKGROUNDS.iter().any(|(known, _)| *known == id)
}

/// The gradient for a background id, or None for "none". `alpha` scales it (the window keeps its own colour below).
pub fn gradient(id: &str, alpha: f32) -> Option<LinearGradient> {
    let stops = stops(id);
    if stops.is_empty() {
        return None;
    }
    let mut g = LinearGradient::new().angle(0.);
    for &(a, r, gr, b, at) in stops {
        let a = (a as f32 * alpha.clamp(0., 1.)).round() as u8;
        g = g.stop((Color::from_argb(a, r, gr, b), at));
    }
    Some(g)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn every_listed_background_has_colours_except_plain() {
        for (id, name) in CHAT_BACKGROUNDS {
            assert!(known(id));
            assert!(!name.is_empty());
            assert_eq!(stops(id).is_empty(), id == "none", "{id}");
            assert_eq!(gradient(id, 1.).is_none(), id == "none", "{id}");
        }
    }

    #[test]
    fn stops_run_from_top_to_bottom() {
        for (id, _) in CHAT_BACKGROUNDS {
            let s = stops(id);
            for w in s.windows(2) {
                assert!(w[0].4 < w[1].4, "{id}");
            }
            if let (Some(first), Some(last)) = (s.first(), s.last()) {
                assert_eq!((first.4, last.4), (0., 100.), "{id}");
            }
        }
    }

    #[test]
    fn unknown_ids_fall_back_to_solar_night() {
        assert!(!known("lava"));
        assert_eq!(stops("lava"), stops("night"));
    }

    fn bubble(text: &str, mine: bool) -> Element {
        rect()
            .width(Size::fill())
            .main_align(if mine { Alignment::End } else { Alignment::Start })
            .horizontal()
            .child(
                rect()
                    .padding(Gaps::new(6., 10., 6., 10.))
                    .corner_radius(CornerRadius::new_all(10.))
                    .background(if mine { Color::from_rgb(214, 110, 34) } else { Color::from_argb(220, 40, 34, 52) })
                    .child(label().text(text.to_string()).font_size(12.).color(Color::WHITE)),
            )
            .into_element()
    }

    fn picture_app() -> impl IntoElement {
        let tiles = CHAT_BACKGROUNDS.iter().map(|(id, name)| {
            let tile = rect()
                .vertical()
                .width(Size::px(230.))
                .height(Size::px(190.))
                .corner_radius(CornerRadius::new_all(12.))
                .overflow(Overflow::Clip)
                .padding(10.)
                .spacing(8.)
                .background(Color::from_rgb(16, 14, 20))
                .child(label().text(name.to_string()).font_size(13.).color(Color::from_rgb(255, 196, 0)))
                .child(bubble("hey! new capes are out", false))
                .child(bubble("the fireplace one is so good", true))
                .child(bubble("gift swap at spawn?", false))
                .child(bubble("omw", true));
            match gradient(id, 0.55) {
                Some(g) => rect().corner_radius(CornerRadius::new_all(12.)).background(Color::from_rgb(16, 14, 20))
                    .child(tile.background(g)).into_element(),
                None => tile.into_element(),
            }
        });
        rect()
            .width(Size::fill())
            .height(Size::fill())
            .background(Color::from_rgb(10, 9, 12))
            .padding(16.)
            .horizontal()
            .spacing(12.)
            .content(Content::Wrap { wrap_spacing: Some(12.) })
            .children(tiles.collect::<Vec<_>>())
    }

    /// `SOLAR_CHATBG_PNG=out.png cargo test -p oneclient_app --lib chat_backgrounds_picture -- --ignored`
    #[test]
    #[ignore]
    fn chat_backgrounds_picture() {
        let path = std::env::var("SOLAR_CHATBG_PNG").expect("SOLAR_CHATBG_PNG");
        use freya_testing::prelude::*;
        let mut test = TestingRunner::new(picture_app as fn() -> _, Size2D::new(1000., 440.), |_| {}, 1.0).0;
        test.poll(std::time::Duration::from_millis(16), std::time::Duration::from_millis(300));
        test.render_to_file(path);
    }

    #[test]
    fn the_default_setting_is_a_known_background() {
        let d = oneclient_core::settings::LauncherSettings::default().chat_background;
        assert!(known(&d), "{d}");
    }
}
