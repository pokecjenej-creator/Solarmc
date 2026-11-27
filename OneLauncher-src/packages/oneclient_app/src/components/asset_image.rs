use std::borrow::Cow;

use freya::elements::image::{AspectRatio, ImageCover, ImageHandle, image};
use freya::prelude::*;

use super::local_image::decode;
use crate::AppAssets;

#[derive(PartialEq)]
pub struct AssetImage {
    path: Cow<'static, str>,
    size: f32,
}

impl AssetImage {
    /// An embedded asset (a `&'static str` or a path built at runtime, e.g. `format!("rclient_cosmetics/{id}.png")`).
    pub fn new(path: impl Into<Cow<'static, str>>, size: f32) -> Self {
        Self { path: path.into(), size }
    }

    /// True if the launcher has this asset embedded.
    pub fn exists(path: &str) -> bool {
        AppAssets::get(path).is_some()
    }
}

impl Component for AssetImage {
    fn render(&self) -> impl IntoElement {
        let path = self.path.clone();
        let size = self.size;

        // decoded once per path; the cache follows the path when the same component shows another asset
        // (e.g. a store grid switching tabs)
        let mut cache = use_state(|| None::<(Cow<'static, str>, Option<ImageHandle>)>);
        let cached = cache.read().clone().filter(|(p, _)| *p == path).map(|(_, h)| h);
        let handle = cached.unwrap_or_else(|| {
            let handle = AppAssets::get_bytes(&path).as_ref().and_then(decode);
            cache.set(Some((path.clone(), handle.clone())));
            handle
        });

        rect()
            .key(path)
            .width(Size::px(size))
            .height(Size::px(size))
            .center()
            .maybe_child(handle.map(|handle| {
                image(handle)
                    .width(Size::fill())
                    .height(Size::fill())
                    .aspect_ratio(AspectRatio::Min)
                    .image_cover(ImageCover::Center)
                    .into_element()
            }))
    }
}
