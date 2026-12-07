//! Solar+ page: support Solar Client by paying what you want once a month on Ko-fi. Only looks and coins, no
//! advantage in game. Shows your personal code (goes into the Ko-fi message so the payment reaches your account),
//! the Open Ko-fi button, your current Solar+ and what each amount unlocks (server: solar-plus.ts).

use freya::prelude::*;

use crate::components::{Button, ScrollArea, TextInput};
use crate::rclient_net::{self, PlusAdmin, PlusStatus};
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;

#[derive(PartialEq)]
pub struct SolarPlus;

/// Solar+ blue (the badge colour players get).
fn plus_blue() -> Color {
    Color::from_rgb(0x00, 0xE5, 0xFF)
}

/// What each Ko-fi amount unlocks for 30 days (keep in sync with solar-plus.ts).
const TIERS: [(u8, &str, &str); 4] = [
    (0, "Under 100 Kč", "Coins only: 1 Kč = 10 coins"),
    (1, "100 Kč and more", "Blue Solar badge + coins"),
    (2, "300 Kč and more", "Blue badge + the animated Solar+ cape + coins"),
    (3, "500 Kč and more", "Badge + cape + Solar+ wings and halo + the SOLAR+ tag + coins"),
];

/// "2027-01-05T12:00:00Z" -> "5. 1. 2027" (the date part only; anything else is shown as it is).
pub fn short_date(iso: &str) -> String {
    let date = iso.get(..10).unwrap_or(iso);
    let parts: Vec<&str> = date.split('-').collect();
    match parts.as_slice() {
        [y, m, d] => format!("{}. {}. {}", d.trim_start_matches('0'), m.trim_start_matches('0'), y),
        _ => iso.to_string(),
    }
}

impl Component for SolarPlus {
    fn render(&self) -> impl IntoElement {
        let mut status = use_state(|| None::<Result<PlusStatus, String>>);
        let copied = use_state(|| false);
        let reload = move || {
            spawn(async move {
                status.set(Some(rclient_net::plus_status().await));
            });
        };
        use_hook(move || reload());

        let body: Element = match status.read().clone() {
            None => note("Loading your Solar+..."),
            Some(Err(e)) => rect()
                .vertical()
                .spacing(12.)
                .child(note(&e))
                .child(Button::new().secondary().text("Try again").on_press(move |_| reload()))
                .into_element(),
            Some(Ok(s)) => rect()
                .vertical()
                .width(Size::fill())
                .spacing(20.)
                .child(
                    rect()
                        .horizontal()
                        .width(Size::fill())
                        .content(Content::Flex)
                        .spacing(20.)
                        .child(code_card(&s, copied))
                        .child(status_card(&s)),
                )
                .child(tiers_card(s.tier))
                .into_element(),
        };

        rect().vertical().width(Size::fill()).height(Size::fill()).overflow(Overflow::Clip).child(
            ScrollArea::new().width(Size::fill()).height(Size::fill()).child(
                rect()
                    .vertical()
                    .width(Size::fill())
                    .padding(Gaps::new(0., 40., 40., 40.))
                    .spacing(24.)
                    .child(header())
                    .child(body),
            ),
        )
    }
}

fn header() -> Element {
    rect()
        .vertical()
        .spacing(2.)
        .child(label().text("Solar+").font_size(text_size(32.)).font_weight(FontWeight::BOLD).color(plus_blue()))
        .child(
            label()
                .text("Support Solar Client: pay what you want once a month on Ko-fi. Solar+ is only looks and coins, never an advantage in game.")
                .font_size(text_size(14.))
                .color(colors::fg_secondary()),
        )
        .into_element()
}

fn card() -> Rect {
    rect()
        .vertical()
        .padding(Gaps::new_all(20.))
        .spacing(10.)
        .background(colors::card())
        .corner_radius(rounded(12.))
        .border(border_all_color(1., colors::component_border()))
}

fn title(text: &str) -> Element {
    label()
        .text(text.to_string())
        .font_size(text_size(13.))
        .font_weight(FontWeight::SEMI_BOLD)
        .color(colors::fg_secondary())
        .into_element()
}

fn note(text: &str) -> Element {
    label().text(text.to_string()).font_size(text_size(15.)).color(colors::fg_secondary()).into_element()
}

fn code_card(s: &PlusStatus, mut copied: State<bool>) -> Element {
    let to_copy = s.code.clone();
    let kofi = s.kofi_url.clone();
    let mut buttons = rect().horizontal().spacing(10.).child(
        Button::new().secondary().text(if *copied.read() { "Copied!" } else { "Copy code" }).on_press(move |_| {
            if freya::text_edit::Clipboard::set(to_copy.clone()).is_ok() {
                copied.set(true);
            }
        }),
    );
    if let Some(url) = kofi.clone() {
        buttons = buttons.child(Button::new().primary().text("Open Ko-fi").on_press(move |_| crate::platform::open_url(&url)));
    }
    card()
        .width(Size::flex(1.0))
        .child(title("YOUR SOLAR+ CODE"))
        .child(label().text(s.code.clone()).font_size(text_size(34.)).font_weight(FontWeight::BOLD).color(plus_blue()))
        .child(note("Put this code in the message when you pay on Ko-fi, so the payment reaches your account."))
        .child(buttons)
        .child(if kofi.is_none() { note("The Ko-fi page isn't set up yet. Check back soon.") } else { rect().into_element() })
        .into_element()
}

fn status_card(s: &PlusStatus) -> Element {
    let (headline, line) = match (s.tier, s.until.as_deref()) {
        (0, _) | (_, None) => ("No Solar+ yet".to_string(), "Every payment adds 30 days. Coins arrive right away.".to_string()),
        (t, Some(until)) => (format!("Solar+ tier {t}"), format!("Active until {}. Another payment adds 30 days.", short_date(until))),
    };
    card()
        .width(Size::flex(1.0))
        .child(title("YOUR SOLAR+"))
        .child(
            label()
                .text(headline)
                .font_size(text_size(28.))
                .font_weight(FontWeight::BOLD)
                .color(if s.tier > 0 { plus_blue() } else { colors::fg_primary() }),
        )
        .child(note(&line))
        .child(note(&format!("You have {} coins.", s.coins)))
        .into_element()
}

fn tiers_card(current: u8) -> Element {
    let mut c = card().width(Size::fill()).child(title("WHAT YOU GET FOR 30 DAYS"));
    for (tier, amount, what) in TIERS {
        let mine = tier == current && current > 0;
        c = c.child(
            rect()
                .horizontal()
                .width(Size::fill())
                .padding(Gaps::new_symmetric(10., 14.))
                .corner_radius(rounded(8.))
                .background(if mine { colors::with_alpha(plus_blue(), 40) } else { colors::component_bg() })
                .cross_align(Alignment::Center)
                .spacing(16.)
                .child(
                    label()
                        .text(amount)
                        .width(Size::px(150.))
                        .font_size(text_size(15.))
                        .font_weight(FontWeight::SEMI_BOLD)
                        .color(plus_blue()),
                )
                .child(label().text(what).font_size(text_size(15.)).color(colors::fg_primary())),
        );
    }
    c.child(note("Pay more than one step and you get that step; any amount gives coins. Ko-fi takes CZK, EUR or USD."))
        .into_element()
}

/// Admin card: the Ko-fi page link players open, and Ko-fi payments whose message had no valid Solar+ code (an admin
/// types the player's name and gives the payment to them).
#[derive(PartialEq)]
pub struct PlusAdminCard;

impl Component for PlusAdminCard {
    fn render(&self) -> impl IntoElement {
        let mut data = use_state(|| None::<Result<PlusAdmin, String>>);
        let mut note_line = use_state(|| None::<(bool, String)>);
        let url = use_state(String::new);
        let name = use_state(String::new);
        let mut url_c = url;
        use_hook(move || {
            spawn(async move {
                let r = rclient_net::admin_plus(None).await;
                if let Ok(a) = &r {
                    url_c.set(a.kofi_url.clone().unwrap_or_default());
                }
                data.set(Some(r));
            });
        });
        let save_url = move || {
            let link = url.read().trim().to_string();
            spawn(async move {
                match rclient_net::admin_plus(Some(link)).await {
                    Ok(a) => {
                        note_line.set(Some((true, "Ko-fi link saved.".to_string())));
                        data.set(Some(Ok(a)));
                    }
                    Err(e) => note_line.set(Some((false, e))),
                }
            });
        };
        let mut assign = move |txn: String| {
            let who = name.read().trim().to_string();
            if who.is_empty() {
                note_line.set(Some((false, "Type the player's name first.".to_string())));
                return;
            }
            spawn(async move {
                match rclient_net::admin_plus_assign(txn, who.clone()).await {
                    Ok(a) => {
                        note_line.set(Some((true, format!("Payment given to {who}."))));
                        data.set(Some(Ok(a)));
                    }
                    Err(e) => note_line.set(Some((false, e))),
                }
            });
        };

        let list: Element = match data.read().clone() {
            None => note("Loading..."),
            Some(Err(e)) => note(&e),
            Some(Ok(a)) if a.unassigned.is_empty() => note("No payments waiting: every Ko-fi payment found its player."),
            Some(Ok(a)) => {
                let mut col = rect().vertical().width(Size::fill()).spacing(6.);
                for p in a.unassigned {
                    let txn = p.txn.clone();
                    col = col.child(
                        rect()
                            .horizontal()
                            .width(Size::fill())
                            .spacing(14.)
                            .cross_align(Alignment::Center)
                            .padding(Gaps::new_symmetric(8., 12.))
                            .corner_radius(rounded(8.))
                            .background(colors::component_bg())
                            .child(
                                label()
                                    .text(format!("{} {} ({} Kč)", p.amount, p.currency, p.czk.round()))
                                    .width(Size::px(170.))
                                    .font_weight(FontWeight::SEMI_BOLD)
                                    .color(plus_blue()),
                            )
                            .child(
                                label()
                                    .text(format!("from {}, {}  code: {}", p.from, short_date(&p.at), p.code.clone().unwrap_or_else(|| "none".into())))
                                    .width(Size::flex(1.0))
                                    .color(colors::fg_secondary()),
                            )
                            .child(Button::new().secondary().text("Assign").on_press(move |_| assign(txn.clone()))),
                    );
                }
                col.into_element()
            }
        };

        card()
            .width(Size::fill())
            .child(title("SOLAR+  (Ko-fi page link and payments without a valid code)"))
            .child(
                rect()
                    .horizontal()
                    .spacing(10.)
                    .cross_align(Alignment::Center)
                    .child(rect().width(Size::px(420.)).child(TextInput::new(url).placeholder("https://ko-fi.com/yourpage")))
                    .child(Button::new().primary().text("Save").on_press(move |_| save_url())),
            )
            .maybe_child(note_line.read().clone().map(|(ok, text)| {
                label()
                    .text(text)
                    .font_size(text_size(14.))
                    .color(if ok { colors::success() } else { colors::danger() })
                    .into_element()
            }))
            .child(
                rect()
                    .horizontal()
                    .spacing(10.)
                    .cross_align(Alignment::Center)
                    .child(note("Give a payment to:"))
                    .child(rect().width(Size::px(220.)).child(TextInput::new(name).placeholder("Player name"))),
            )
            .child(list)
    }
}

#[cfg(test)]
mod tests {
    use super::short_date;

    #[test]
    fn dates_read_day_month_year() {
        assert_eq!(short_date("2027-01-05T12:00:00Z"), "5. 1. 2027");
        assert_eq!(short_date("2026-12-31"), "31. 12. 2026");
        assert_eq!(short_date("soon"), "soon");
    }
}
