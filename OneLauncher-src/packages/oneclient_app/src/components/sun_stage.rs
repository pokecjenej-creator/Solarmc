//! The Solar sun of the start screen, animated like the game's launch screen: it drops in with a little overshoot,
//! light rays fade in and turn slowly behind it, and a soft glow breathes.

use freya::animation::{AnimNum, Ease, Function, OnCreation, OnFinish, use_animation};
use freya::prelude::*;

use crate::components::AssetImage;
use crate::motion::use_animations_enabled;
use crate::theme::{colors, rounded};

const STAGE: f32 = 156.;
const SUN: f32 = 80.;
const RAYS: usize = 12;

#[derive(PartialEq)]
pub struct SunStage;

impl Component for SunStage {
    fn render(&self) -> impl IntoElement {
        let animated = use_animations_enabled();

        let drop = use_animation(|conf| {
            conf.on_creation(OnCreation::Run);
            AnimNum::new(0., 1.).time(900).ease(Ease::Out).function(Function::Back)
        });
        let rays_in = use_animation(|conf| {
            conf.on_creation(OnCreation::Run);
            AnimNum::new(0., 1.).time(1400).ease(Ease::Out).function(Function::Cubic)
        });
        let spin = use_animation(|conf| {
            conf.on_creation(OnCreation::Run);
            conf.on_finish(OnFinish::restart());
            AnimNum::new(0., 360.).time(30_000).function(Function::Linear)
        });
        let glow = use_animation(|conf| {
            conf.on_creation(OnCreation::Run);
            conf.on_finish(OnFinish::reverse());
            AnimNum::new(0., 1.).time(1800).ease(Ease::InOut).function(Function::Sine)
        });

        let d = drop.get().value();
        let rays = rays_in.get().value().clamp(0., 1.);
        // with animations off the rays stand still instead of looping every frame
        let turn = if animated { spin.get().value() } else { 0. };
        let breath = if animated { glow.get().value() } else { 0.5 };

        let mut stage = rect().width(Size::px(STAGE)).height(Size::px(STAGE));

        for i in 0..RAYS {
            let len = 34. + (i % 3) as f32 * 9.;
            let width = 3. + (i % 2) as f32 * 2.;
            let alpha = rays * (36. + 40. * breath * ((i % 4) as f32 / 3.));
            stage = stage.child(
                rect()
                    .position(Position::new_absolute().left(0.).top(0.))
                    .width(Size::px(STAGE))
                    .height(Size::px(STAGE))
                    .cross_align(Alignment::Center)
                    .rotate(turn + i as f32 * (360. / RAYS as f32))
                    .child(rect().height(Size::px(STAGE / 2. - 26. - len)))
                    .child(
                        rect()
                            .width(Size::px(width))
                            .height(Size::px(len))
                            .corner_radius(rounded(width / 2.))
                            .background(colors::brand().with_a(alpha.round().clamp(0., 255.) as u8)),
                    ),
            );
        }

        let halo = 92. + 14. * breath;
        stage = stage.child(
            rect()
                .position(Position::new_absolute().left((STAGE - halo) / 2.).top((STAGE - halo) / 2. + 4.))
                .width(Size::px(halo))
                .height(Size::px(halo))
                .corner_radius(rounded(halo / 2.))
                .background(colors::brand().with_a((rays * (22. + 22. * breath)).round() as u8)),
        );

        let size = SUN * (0.45 + 0.55 * d);
        let fall = (1. - d.min(1.)) * -36.;
        stage = stage.child(
            rect()
                .position(Position::new_absolute().left((STAGE - size) / 2.).top((STAGE - size) / 2. + fall))
                .opacity((d * 2.5).clamp(0., 1.))
                .child(AssetImage::new("solar-logo.png", size)),
        );

        stage.into_element()
    }
}

#[cfg(test)]
mod tests {
    use std::time::Duration;

    use freya_testing::prelude::*;

    use super::*;
    use crate::hooks::use_provide_station;
    use crate::state::AppState;

    fn app() -> impl IntoElement {
        use_provide_station(AppState::default);
        rect()
            .width(Size::fill())
            .height(Size::fill())
            .center()
            .background(colors::page())
            .child(SunStage)
    }

    #[test]
    fn the_sun_mounts_and_animates_without_the_app_around_it() {
        let mut test = launch_test(app);
        test.poll(Duration::from_millis(16), Duration::from_millis(300));
        test.render();
    }

    /// Writes the start screen's sun at a few moments to $SOLAR_SUN_PNG_DIR, to look at by eye:
    /// `SOLAR_SUN_PNG_DIR=out cargo test -p oneclient_app --lib sun_stage_pictures -- --ignored`
    #[test]
    #[ignore]
    fn sun_stage_pictures() {
        let dir = std::path::PathBuf::from(std::env::var("SOLAR_SUN_PNG_DIR").expect("SOLAR_SUN_PNG_DIR"));
        let mut test = launch_test(app);
        let mut at = 0;
        for ms in [120u64, 400, 900, 2500] {
            test.poll(Duration::from_millis(16), Duration::from_millis(ms - at));
            at = ms;
            test.render_to_file(dir.join(format!("sun-{ms}.png")));
        }
    }
}
