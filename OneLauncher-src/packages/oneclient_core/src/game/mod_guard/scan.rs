//! Reads a jar (and the jars nested in it) into [`Evidence`]. Static reading only, nothing is run.

use std::future::Future;
use std::pin::Pin;

use super::classfile::utf8_constants;
use super::rules::Evidence;

/// Fabric (`META-INF/jars`) and Forge (`META-INF/jarjar`) nest jars, a cheat can hide in one
const MAX_DEPTH: u8 = 3;
/// Nested jars are read whole: big enough for any real mod (a cheat hid in a 25 MB one)
const MAX_NESTED_JAR: u64 = 512 * 1024 * 1024;
const MAX_CLASS: u64 = 16 * 1024 * 1024;
/// All entries read from one top-level file together, so a zip bomb can't exhaust memory
const MAX_TOTAL: u64 = 2 * 1024 * 1024 * 1024;

/// Everything in `jar`. A file that isn't a readable zip gives empty evidence.
pub async fn read_jar(jar: Vec<u8>) -> Evidence {
    let mut evidence = Evidence::default();
    let mut budget = MAX_TOTAL;
    collect(jar, 0, &mut evidence, &mut budget).await;
    evidence
}

fn collect<'a>(
    jar: Vec<u8>,
    depth: u8,
    evidence: &'a mut Evidence,
    budget: &'a mut u64,
) -> Pin<Box<dyn Future<Output = ()> + Send + 'a>> {
    Box::pin(async move {
        let Ok(reader) = async_zip::base::read::mem::ZipFileReader::new(jar).await else {
            return;
        };
        let wanted: Vec<(usize, String, u64)> = reader
            .file()
            .entries()
            .iter()
            .enumerate()
            .filter_map(|(index, entry)| {
                let name = String::from_utf8_lossy(entry.filename().as_bytes()).into_owned();
                let lower = name.to_ascii_lowercase();
                let limit = if lower.ends_with(".class") {
                    MAX_CLASS
                } else if (lower.ends_with(".jar") || lower.ends_with(".zip")) && depth < MAX_DEPTH {
                    MAX_NESTED_JAR
                } else {
                    return None;
                };
                Some((index, name, limit))
            })
            .collect();
        for (index, name, limit) in wanted {
            let Ok(entry) = reader.reader_without_entry(index).await else {
                continue;
            };
            let cap = limit.min(*budget);
            let mut bytes = Vec::new();
            if futures_lite::AsyncReadExt::read_to_end(
                &mut futures_lite::AsyncReadExt::take(entry, cap + 1),
                &mut bytes,
            )
            .await
            .is_err()
                || bytes.len() as u64 > cap
            {
                continue;
            }
            *budget -= bytes.len() as u64;
            if name.ends_with(".class") {
                evidence.add_class(&name);
                for text in utf8_constants(&bytes) {
                    evidence.add_string(text);
                }
            } else {
                collect(bytes, depth + 1, evidence, budget).await;
            }
        }
    })
}

#[cfg(test)]
pub(crate) mod tests {
    use super::*;
    use crate::game::mod_guard::classfile::tests::class_with;
    use crate::game::mod_guard::rules::Rules;

    pub(crate) async fn jar(entries: &[(&str, Vec<u8>)]) -> Vec<u8> {
        let mut writer =
            async_zip::base::write::ZipFileWriter::new(futures_lite::io::Cursor::new(Vec::new()));
        for (name, data) in entries {
            let builder = async_zip::ZipEntryBuilder::new(
                (*name).to_string().into(),
                async_zip::Compression::Deflate,
            );
            writer.write_entry_whole(builder, data).await.unwrap();
        }
        writer.close().await.unwrap().into_inner()
    }

    #[tokio::test]
    async fn class_names_and_constants_are_read() {
        let bytes = jar(&[
            ("a/b/KillAuraModule.class", class_with(&["Swing at players nearby"])),
            ("fabric.mod.json", b"{}".to_vec()),
        ])
        .await;
        let ev = read_jar(bytes).await;
        assert!(ev.simple_names.contains("KillAuraModule"));
        assert!(ev.strings.contains("Swing at players nearby"));
    }

    #[tokio::test]
    async fn a_cheat_nested_in_a_harmless_jar_is_found() {
        let inner = jar(&[("x/y/Z.class", class_with(&["net/wurstclient/WurstClient"]))]).await;
        let outer = jar(&[
            ("harmless/Mod.class", class_with(&["hello"])),
            ("META-INF/jars/lib.jar", inner),
        ])
        .await;
        assert!(Rules::builtin().evaluate(&read_jar(outer).await).flagged);
    }

    #[tokio::test]
    async fn a_cheat_in_a_big_nested_jar_is_found() {
        // Over the 16 MB that the launcher's general zip reader skips
        let mut state = 0x9E37_79B9_7F4A_7C15u64;
        let padding: Vec<u8> = (0..20 * 1024 * 1024)
            .map(|_| {
                state ^= state << 13;
                state ^= state >> 7;
                state ^= state << 17;
                state as u8
            })
            .collect();
        let inner = jar(&[
            ("x/y/KillAura.class", class_with(&["attack"])),
            ("assets/pad.bin", padding),
        ])
        .await;
        assert!(inner.len() > 16 * 1024 * 1024);
        let outer = jar(&[("Larp/client.jar", inner)]).await;
        assert!(Rules::builtin().evaluate(&read_jar(outer).await).flagged);
    }

    #[tokio::test]
    async fn a_file_that_isnt_a_zip_gives_nothing() {
        let ev = read_jar(b"not a zip at all".to_vec()).await;
        assert!(ev.classes.is_empty() && ev.strings.is_empty());
    }
}
