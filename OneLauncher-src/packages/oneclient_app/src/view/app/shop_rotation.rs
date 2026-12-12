//! The Hourly Shop: 200 store items in four rows of 50. Every hour one row is replaced, so 50 items change each
//! hour and every item stays for four hours. Everything follows from the UTC hour, so all players see the same shop.
//! Rare items turn up less often than common ones.

use chrono::{DateTime, Utc};

/// Items in the shop at once.
pub const SHOP_SIZE: usize = 200;
/// Rows; one is replaced every hour.
pub const ROWS: usize = 4;
pub const PER_ROW: usize = SHOP_SIZE / ROWS;

#[derive(Clone, Copy, Debug, PartialEq, Eq, PartialOrd, Ord, Hash)]
pub enum Rarity {
    Common = 0,
    Rare = 1,
    Epic = 2,
    Legendary = 3,
}

impl Rarity {
    /// Pricier items are rarer.
    pub fn of_price(price: u32) -> Self {
        match price {
            0..=450 => Rarity::Common,
            451..=700 => Rarity::Rare,
            701..=950 => Rarity::Epic,
            _ => Rarity::Legendary,
        }
    }

    pub fn label(self) -> &'static str {
        match self {
            Rarity::Common => "COMMON",
            Rarity::Rare => "RARE",
            Rarity::Epic => "EPIC",
            Rarity::Legendary => "LEGENDARY",
        }
    }

    /// How likely an item is to be picked for a row, against the others.
    fn weight(self) -> u64 {
        match self {
            Rarity::Common => 8,
            Rarity::Rare => 5,
            Rarity::Epic => 3,
            Rarity::Legendary => 1,
        }
    }
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct ShopSlot {
    pub id: String,
    /// 0..ROWS
    pub row: usize,
    /// 4 for the row that came in this hour, 1 for the row that leaves at the next hour
    pub hours_left: u8,
    pub rarity: Rarity,
}

/// Hours since 1970 (UTC).
pub fn hour_of(now: DateTime<Utc>) -> i64 {
    now.timestamp().div_euclid(3600)
}

/// Time to the next change, "23:41" (minutes:seconds).
pub fn countdown(now: DateTime<Utc>) -> String {
    let secs = 3600 - now.timestamp().rem_euclid(3600);
    format!("{:02}:{:02}", secs / 60, secs % 60)
}

fn fnv(s: &str) -> u64 {
    s.bytes().fold(0xcbf2_9ce4_8422_2325, |h, b| (h ^ u64::from(b)).wrapping_mul(0x0100_0000_01b3))
}

fn splitmix(state: &mut u64) -> u64 {
    *state = state.wrapping_add(0x9e37_79b9_7f4a_7c15);
    let mut z = *state;
    z = (z ^ (z >> 30)).wrapping_mul(0xbf58_476d_1ce4_e5b9);
    z = (z ^ (z >> 27)).wrapping_mul(0x94d0_49bb_1331_11eb);
    z ^ (z >> 31)
}

/// The shop at `hour` from the store's (id, price) list.
///
/// Items are split into 8 fixed buckets by their id. Row `r` fills itself from bucket `r` in even "epochs" and from
/// bucket `r + 4` in odd ones, where an epoch is the 4 hours between two changes of that row - so a row never shows
/// the same item twice in a row, rows never share an item, and exactly one row changes each hour.
pub fn shop(items: &[(String, u32)], hour: i64) -> Vec<ShopSlot> {
    let mut out = Vec::with_capacity(SHOP_SIZE);
    for row in 0..ROWS {
        let since = hour - row as i64;
        let epoch = since.div_euclid(ROWS as i64);
        let age = since.rem_euclid(ROWS as i64) as u8;
        let bucket = row as u64 + if epoch.rem_euclid(2) == 0 { 0 } else { ROWS as u64 };
        let mut pool: Vec<(&str, Rarity)> = items
            .iter()
            .filter(|(id, _)| fnv(id) % (2 * ROWS as u64) == bucket)
            .map(|(id, price)| (id.as_str(), Rarity::of_price(*price)))
            .collect();
        pool.sort_by(|a, b| a.0.cmp(b.0));
        let mut seed = fnv(&format!("solar-shop:{row}:{epoch}"));
        let mut picked = Vec::with_capacity(PER_ROW);
        while picked.len() < PER_ROW && !pool.is_empty() {
            let total: u64 = pool.iter().map(|(_, r)| r.weight()).sum();
            let mut roll = splitmix(&mut seed) % total;
            let at = pool
                .iter()
                .position(|(_, r)| {
                    if roll < r.weight() {
                        true
                    } else {
                        roll -= r.weight();
                        false
                    }
                })
                .unwrap_or(0);
            picked.push(pool.remove(at));
        }
        // rarest first inside a row
        picked.sort_by(|a, b| b.1.cmp(&a.1).then(a.0.cmp(b.0)));
        out.extend(picked.into_iter().map(|(id, rarity)| ShopSlot { id: id.to_string(), row, hours_left: ROWS as u8 - age, rarity }));
    }
    // the newest row first
    out.sort_by(|a, b| b.hours_left.cmp(&a.hours_left));
    out
}

#[cfg(test)]
mod tests {
    use super::*;
    use chrono::TimeZone;
    use std::collections::HashSet;

    fn pool(n: usize) -> Vec<(String, u32)> {
        // prices cycle through all four rarities
        (0..n).map(|i| (format!("item_{i}"), [350, 600, 850, 1200][i % 4])).collect()
    }

    fn ids(shop: &[ShopSlot]) -> HashSet<String> {
        shop.iter().map(|s| s.id.clone()).collect()
    }

    #[test]
    fn rarity_comes_from_the_price() {
        assert_eq!(Rarity::of_price(300), Rarity::Common);
        assert_eq!(Rarity::of_price(450), Rarity::Common);
        assert_eq!(Rarity::of_price(500), Rarity::Rare);
        assert_eq!(Rarity::of_price(700), Rarity::Rare);
        assert_eq!(Rarity::of_price(750), Rarity::Epic);
        assert_eq!(Rarity::of_price(950), Rarity::Epic);
        assert_eq!(Rarity::of_price(1000), Rarity::Legendary);
        assert_eq!(Rarity::Legendary.label(), "LEGENDARY");
    }

    #[test]
    fn the_shop_has_200_different_items_in_four_rows_of_50() {
        let p = pool(1400);
        let shop = shop(&p, 500_000);
        assert_eq!(shop.len(), SHOP_SIZE);
        assert_eq!(ids(&shop).len(), SHOP_SIZE);
        for row in 0..ROWS {
            assert_eq!(shop.iter().filter(|s| s.row == row).count(), PER_ROW);
        }
    }

    #[test]
    fn the_same_hour_gives_the_same_shop() {
        let p = pool(1400);
        assert_eq!(shop(&p, 123_456), shop(&p, 123_456));
    }

    #[test]
    fn exactly_50_items_change_every_hour() {
        let p = pool(1400);
        for hour in 490_000..490_012 {
            let (a, b) = (ids(&shop(&p, hour)), ids(&shop(&p, hour + 1)));
            assert_eq!(a.difference(&b).count(), PER_ROW, "hour {hour}");
        }
    }

    #[test]
    fn the_new_row_is_marked_and_stays_four_hours() {
        let p = pool(1400);
        let now = shop(&p, 700_001);
        let fresh: Vec<&ShopSlot> = now.iter().filter(|s| s.hours_left == 4).collect();
        assert_eq!(fresh.len(), PER_ROW);
        let mut left: Vec<u8> = now.iter().map(|s| s.hours_left).collect();
        left.sort();
        left.dedup();
        assert_eq!(left, vec![1, 2, 3, 4]);
        // the row with 1 hour left is gone an hour later, the others stay
        let next = ids(&shop(&p, 700_002));
        assert!(now.iter().filter(|s| s.hours_left == 1).all(|s| !next.contains(&s.id)));
        assert!(now.iter().filter(|s| s.hours_left > 1).all(|s| next.contains(&s.id)));
    }

    #[test]
    fn rare_items_turn_up_less_often() {
        let p = pool(1400);
        let mut seen = [0usize; 4];
        for hour in (800_000..800_400).step_by(4) {
            for s in shop(&p, hour) {
                seen[s.rarity as usize] += 1;
            }
        }
        // the pool has as many of each rarity; the shop shows fewer of the rarer ones
        assert!(seen[0] > seen[1] && seen[1] > seen[2] && seen[2] > seen[3], "{seen:?}");
        assert!(seen[3] > 0);
    }

    #[test]
    fn a_small_store_still_works() {
        let p = pool(30);
        let shop = shop(&p, 42);
        assert_eq!(ids(&shop).len(), shop.len());
        assert!(shop.len() <= 30);
        assert!(super::shop(&[], 42).is_empty());
    }

    #[test]
    fn countdown_to_the_next_hour() {
        let t = chrono::Utc.with_ymd_and_hms(2026, 12, 10, 14, 36, 19).unwrap();
        assert_eq!(hour_of(t), t.timestamp() / 3600);
        assert_eq!(countdown(t), "23:41");
        let t = chrono::Utc.with_ymd_and_hms(2026, 12, 10, 14, 59, 59).unwrap();
        assert_eq!(countdown(t), "00:01");
        let t = chrono::Utc.with_ymd_and_hms(2026, 12, 10, 15, 0, 0).unwrap();
        assert_eq!(countdown(t), "60:00");
    }
}
