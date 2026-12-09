//! Solar's winter home background and the snowfall drawn over the whole launcher. Two scenes take
//! turns: LilReaper6 and VETRIXX build a snowman (make_scene.py), then swap Christmas presents by the
//! tree (make_gift_scene.py); both are pixel art from Rclient/launcher/home-scene.

use std::time::{Duration, Instant};

use bytes::Bytes;
use freya::engine::prelude::{Paint, SamplingOptions, SkData, SkImage, SkRect};
use freya::prelude::*;
use skia_safe::canvas::SrcRectConstraint;
use skia_safe::{FilterMode, MipmapMode};

use crate::AppAssets;
use crate::use_settings_snapshot;

const BACKGROUND_ASSET: &str = "backgrounds/solar_winter.png";
const FRAMES_ASSET: &str = "backgrounds/solar_winter_frames.png";
const GIFTS_ASSET: &str = "backgrounds/solar_gifts_frames.png";

// keep in sync with make_scene.py
const SCENE_W: f32 = 480.;
const SCENE_H: f32 = 270.;
const REGION: (f32, f32, f32, f32) = (224., 104., 256., 144.);
const FRAMES: usize = 120;
const COLS: usize = 8;
const FRAME_TIME: Duration = Duration::from_millis(100);
/// Shown when animations are off: the finished snowman.
const STILL_FRAME: usize = 95;
/// Frames in one round of both scenes (snowman, then presents).
const ROUND: usize = FRAMES * 2;

/// Which sheet (0 snowman, 1 presents) and which of its frames to show at `tick` (0..ROUND).
fn cell(tick: usize) -> (usize, usize) {
    let t = tick % ROUND;
    (t / FRAMES, t % FRAMES)
}

/// Which part of the scene stays in view when the window's shape crops it: the snowman is on the right.
const ANCHOR: (f32, f32) = (1.0, 0.75);

fn decode(bytes: &Bytes) -> Option<SkImage> {
    let data = unsafe { SkData::new_bytes(bytes) };
    let img = SkImage::from_encoded(data)?;
    Some(img.make_raster_image(None, None).unwrap_or(img))
}

fn asset(path: &str) -> Bytes {
    AppAssets::get_bytes(path).unwrap_or_default()
}

/// Fills its parent with the animated scene, cropped like a cover image.
#[derive(PartialEq, Clone, Copy)]
pub struct WinterScene {
    pub fade_opacity: f32,
}

impl Component for WinterScene {
    fn render(&self) -> impl IntoElement {
        let animate = use_settings_snapshot().settings.animations_enabled;
        let images = use_state(|| {
            let bg = decode(&asset(BACKGROUND_ASSET));
            let frames = decode(&asset(FRAMES_ASSET));
            let gifts = decode(&asset(GIFTS_ASSET));
            (bg, frames, gifts)
        });
        let mut frame = use_state(|| if animate { 0 } else { STILL_FRAME });

        let mut task = use_state(|| None::<OwnedTaskHandle>);
        use_side_effect_with_deps(&animate, move |&animate| {
            if animate {
                let handle = spawn(async move {
                    let window = Platform::get().current_window();
                    loop {
                        tokio::time::sleep(FRAME_TIME).await;
                        let next = (*frame.peek() + 1) % ROUND;
                        frame.set(next);
                        window.request_redraw();
                    }
                });
                task.set(Some(handle.owned()));
            } else {
                task.set(None);
                frame.set(STILL_FRAME);
            }
        });

        let (bg, snowman, gifts) = images.read().clone();
        let tick = *frame.read();
        let (sheet, current) = cell(tick);
        let frames = if sheet == 1 && gifts.is_some() { gifts } else { snowman };

        let render_cb = RenderCallback::new(move |ctx: &mut FillRenderContext| {
            let RenderTarget::Background { canvas, .. } = &ctx.target else {
                return;
            };
            let (w, h) = (ctx.size.width, ctx.size.height);
            if w <= 0. || h <= 0. {
                return;
            }
            let scale = (w / SCENE_W).max(h / SCENE_H);
            let (sw, sh) = (SCENE_W * scale, SCENE_H * scale);
            let ox = (w - sw) * ANCHOR.0;
            let oy = (h - sh) * ANCHOR.1;
            let sampling = SamplingOptions::new(FilterMode::Nearest, MipmapMode::None);
            let paint = Paint::default();
            if let Some(bg) = &bg {
                canvas.draw_image_rect_with_sampling_options(
                    bg,
                    None,
                    SkRect::from_xywh(ox, oy, sw, sh),
                    sampling,
                    &paint,
                );
            }
            if let Some(frames) = &frames {
                let (rx, ry, rw, rh) = REGION;
                let col = (current % COLS) as f32;
                let row = (current / COLS) as f32;
                let src = SkRect::from_xywh(col * rw, row * rh, rw, rh);
                let dst = SkRect::from_xywh(ox + rx * scale, oy + ry * scale, rw * scale, rh * scale);
                canvas.draw_image_rect_with_sampling_options(
                    frames,
                    Some((&src, SrcRectConstraint::Strict)),
                    dst,
                    sampling,
                    &paint,
                );
            }
        });

        rect()
            .width(Size::fill())
            .height(Size::fill())
            .position(Position::new_absolute())
            .overflow(Overflow::Clip)
            .interactive(false)
            .opacity(self.fade_opacity)
            .child(
                rect()
                    .key(tick as u64)
                    .width(Size::fill())
                    .height(Size::fill())
                    .background(render_cb),
            )
    }
}

/// Pixel snowflakes falling over the whole launcher. Mouse clicks go straight through.
#[derive(PartialEq, Clone, Copy)]
pub struct Snowfall;

const FLAKES: u32 = 110;

fn hash(i: u32, salt: u32) -> f32 {
    let mut x = i.wrapping_mul(0x9E37_79B9) ^ salt.wrapping_mul(0x85EB_CA6B);
    x ^= x >> 15;
    x = x.wrapping_mul(0x2C1B_3C6D);
    x ^= x >> 12;
    x = x.wrapping_mul(0x297A_2D39);
    x ^= x >> 15;
    (x & 0x00FF_FFFF) as f32 / 16_777_216.
}

impl Component for Snowfall {
    fn render(&self) -> impl IntoElement {
        let settings = use_settings_snapshot().settings;
        if !settings.snow_enabled {
            return rect().into_element();
        }
        let start = use_state(Instant::now);
        let mut tick = use_state(|| 0u32);
        let mut task = use_state(|| None::<OwnedTaskHandle>);
        use_hook(move || {
            let handle = spawn(async move {
                let window = Platform::get().current_window();
                loop {
                    tokio::time::sleep(Duration::from_millis(40)).await;
                    let next = tick.peek().wrapping_add(1);
                    tick.set(next);
                    window.request_redraw();
                }
            });
            task.set(Some(handle.owned()));
        });

        let t = start.read().elapsed().as_secs_f32();
        let now = *tick.read();

        let render_cb = RenderCallback::new(move |ctx: &mut FillRenderContext| {
            let RenderTarget::Background { canvas, .. } = &ctx.target else {
                return;
            };
            let (w, h) = (ctx.size.width, ctx.size.height);
            if w <= 0. || h <= 0. {
                return;
            }
            let mut paint = Paint::default();
            paint.set_anti_alias(false);
            for i in 0..FLAKES {
                let depth = hash(i, 1); // 0 = far (small, slow), 1 = near
                let size = (2. + (depth * 3.).floor() * 1.5).round();
                let speed = 18. + depth * 46.;
                let travel = h + 40.;
                let y = (hash(i, 2) * travel + t * speed) % travel - 20.;
                let sway = (t * (0.4 + hash(i, 3) * 0.8) + hash(i, 4) * 6.3).sin() * (6. + depth * 14.);
                let x = ((hash(i, 5) * (w + 40.) + t * 6. + sway) % (w + 40.)) - 20.;
                let alpha = (110. + depth * 120.) as u8;
                paint.set_color(Color::from_argb(alpha, 255, 255, 255));
                let (px, py) = ((x / 2.).round() * 2., (y / 2.).round() * 2.);
                canvas.draw_rect(SkRect::from_xywh(px, py, size, size), &paint);
            }
        });

        rect()
            .width(Size::fill())
            .height(Size::fill())
            .position(Position::new_absolute())
            .layer(Layer::Relative(20))
            .interactive(false)
            .child(
                rect()
                    .key(now as u64)
                    .width(Size::fill())
                    .height(Size::fill())
                    .background(render_cb),
            )
            .into_element()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_two_scenes_take_turns() {
        assert_eq!(cell(0), (0, 0));
        assert_eq!(cell(FRAMES - 1), (0, FRAMES - 1));
        assert_eq!(cell(FRAMES), (1, 0));
        assert_eq!(cell(ROUND - 1), (1, FRAMES - 1));
        assert_eq!(cell(ROUND), (0, 0));
        assert_eq!(cell(STILL_FRAME), (0, STILL_FRAME));
    }

    #[test]
    fn both_scene_sheets_are_bundled() {
        for path in [BACKGROUND_ASSET, FRAMES_ASSET, GIFTS_ASSET] {
            let bytes = asset(path);
            assert!(!bytes.is_empty(), "{path}");
            assert!(decode(&bytes).is_some(), "{path}");
        }
    }
}
