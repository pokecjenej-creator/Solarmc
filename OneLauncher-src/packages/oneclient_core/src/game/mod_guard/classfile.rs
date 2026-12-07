//! Just enough of the JVM class file format to pull the text out of a class: the UTF-8 entries of its
//! constant pool (class names, method names, string literals). Nothing is loaded or run.

const MAGIC: [u8; 4] = [0xCA, 0xFE, 0xBA, 0xBE];

/// The UTF-8 constants of a class file, in pool order. Empty for anything that isn't a class file;
/// a truncated or malformed pool gives the constants read up to the damage.
#[must_use]
pub fn utf8_constants(bytes: &[u8]) -> Vec<String> {
    let mut out = Vec::new();
    if bytes.len() < 10 || bytes[..4] != MAGIC {
        return out;
    }
    let count = u16::from_be_bytes([bytes[8], bytes[9]]) as usize;
    let mut pos = 10;
    let mut index = 1;
    while index < count {
        let Some(&tag) = bytes.get(pos) else { break };
        pos += 1;
        let skip = match tag {
            1 => {
                let Some(len) = bytes.get(pos..pos + 2) else { break };
                let len = u16::from_be_bytes([len[0], len[1]]) as usize;
                let Some(text) = bytes.get(pos + 2..pos + 2 + len) else { break };
                out.push(String::from_utf8_lossy(text).into_owned());
                2 + len
            }
            7 | 8 | 16 | 19 | 20 => 2,
            15 => 3,
            3 | 4 | 9 | 10 | 11 | 12 | 17 | 18 => 4,
            5 | 6 => {
                // longs and doubles take two pool slots
                index += 1;
                8
            }
            _ => break,
        };
        pos += skip;
        index += 1;
    }
    out
}

#[cfg(test)]
pub(crate) mod tests {
    use super::*;

    /// A class file whose constant pool holds `strings` (as UTF-8 entries) and a long, to check slot
    /// counting. The rest of the class is left out, the reader never looks past the pool.
    pub(crate) fn class_with(strings: &[&str]) -> Vec<u8> {
        let mut pool = Vec::new();
        let mut slots = 1u16;
        pool.extend([5u8, 0, 0, 0, 0, 0, 0, 0, 1]);
        slots += 2;
        for s in strings {
            pool.push(1);
            pool.extend((s.len() as u16).to_be_bytes());
            pool.extend(s.as_bytes());
            slots += 1;
            pool.extend([8u8, 0, 1]);
            slots += 1;
        }
        let mut class = MAGIC.to_vec();
        class.extend([0, 0, 0, 65]);
        class.extend(slots.to_be_bytes());
        class.extend(pool);
        class.extend([0, 0x21]);
        class
    }

    #[test]
    fn reads_the_utf8_constants_past_wide_entries() {
        let class = class_with(&["KillAura", "onTick", "net/minecraft/class_310"]);
        assert_eq!(
            utf8_constants(&class),
            vec!["KillAura", "onTick", "net/minecraft/class_310"]
        );
    }

    #[test]
    fn anything_but_a_class_file_has_no_constants() {
        assert!(utf8_constants(b"PK\x03\x04 not a class").is_empty());
        assert!(utf8_constants(&[]).is_empty());
    }

    #[test]
    fn a_truncated_pool_keeps_what_was_read() {
        let mut class = class_with(&["first", "second"]);
        class.truncate(class.len() - 12);
        assert_eq!(utf8_constants(&class), vec!["first"]);
    }
}
