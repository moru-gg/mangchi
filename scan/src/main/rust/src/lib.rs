//! Looks through mods' jars for the texts in their code and for all else there is to read in them, at the order of
//! the values in a line, and draws the words of a picture in another language. This is the way in from Java, where
//! `gg.moru.mangchi.scan.Native` has the other side of it; what a text is, what counts as a line of it, which order
//! is right and how a picture looks, the app's own code knows.

use std::borrow::Cow;
use std::fs::File;
use std::io::BufReader;
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::path::Path;
use std::sync::atomic::{AtomicBool, Ordering::Relaxed};
use std::sync::mpsc::{RecvTimeoutError, channel};
use std::time::Duration;

use jni::errors::{Result, ThrowRuntimeExAndDefault};
use jni::objects::{JByteArray, JClass};
use jni::sys::jint;
use jni::{Env, EnvUnowned, jni_sig, jni_str};
use moru_core::archive::Archive;
use moru_core::glossary::LangPair;
use moru_core::handlers::Handler;
use moru_core::jar::code_text::{self, TextUse};
use moru_core::order;
use moru_core::rows::{self, Rows, Stand, Way};
use moru_recipe::{Recipe, Undrawn};
use rayon::{ThreadPoolBuilder, prelude::*};

/// How long an interrupted thread may take to notice.
const PATIENCE: Duration = Duration::from_millis(50);
/// All mods and nearly all modpacks are in this language.
const ENGLISH: &str = "en_us";

/// `static native byte[] texts(byte[] jars, int threads)`
///
/// `jars` are paths in UTF-8 with a zero between two. For each of them, in the same order, there is the
/// number of its texts, or -1 when it can't be read, and then each text's key and the text itself in
/// UTF-8, with their lengths before them. A number has four bytes, the highest first.
#[unsafe(no_mangle)]
pub extern "system" fn Java_gg_moru_mangchi_scan_Native_texts<'local>(
    mut env: EnvUnowned<'local>,
    _class: JClass<'local>,
    jars: JByteArray<'local>,
    threads: jint,
) -> JByteArray<'local> {
    // What goes wrong, a panic too, is an exception in Java.
    env.with_env(|env| {
        let jars = String::from_utf8_lossy_owned(env.convert_byte_array(&jars)?);
        let jars: Vec<&str> = jars.split('\0').collect();
        let found = look_through(env, &jars, threads as usize, |jar, stop| {
            let mut bytes = Vec::new();
            let texts = find(Path::new(jar), stop)?;
            bytes.extend((texts.len() as u32).to_be_bytes());
            for (key, text) in &texts {
                put(&mut bytes, key);
                put(&mut bytes, text);
            }
            Some(bytes)
        })?;
        env.byte_array_from_slice(&found)
    })
    .resolve::<ThrowRuntimeExAndDefault>()
}

/// `static native byte[] rows(byte[] files, byte[] language, int threads)`
///
/// `files` are the game folder and, from there on, the ways to files in it, in UTF-8 with a zero between two. For each
/// of them, in the same order, there is the number of files with something to translate in it, or -1 when it can't be
/// read: a mod or a pack has many, any other file is one itself or none. Each of these is its path in there with the
/// length before it, what it is for in a byte (`purpose`), the number of its rows, and for each row eight bytes with
/// the hash of its text and one that is 1 where the file for the language beside it has words for it. Neither
/// language files are among them nor scripts.
#[unsafe(no_mangle)]
pub extern "system" fn Java_gg_moru_mangchi_scan_Native_rows<'local>(
    mut env: EnvUnowned<'local>,
    _class: JClass<'local>,
    files: JByteArray<'local>,
    language: JByteArray<'local>,
    threads: jint,
) -> JByteArray<'local> {
    env.with_env(|env| {
        let text = |bytes| env.convert_byte_array(bytes).map(String::from_utf8_lossy_owned);
        let (files, language) = (text(&files)?, text(&language)?);
        let (game, files) = files.split_once('\0').unwrap_or((&files, ""));
        let files: Vec<&str> = files.split_terminator('\0').collect();
        let (game, way) = (Path::new(game), Way { from: ENGLISH, to: &language });
        let found = look_through(env, &files, threads as usize, |file, stop| {
            let found = rows_in(game, file, way, stop)?;
            let mut bytes = (found.len() as u32).to_be_bytes().to_vec();
            for file in &found {
                put(&mut bytes, &file.path);
                bytes.push(purpose(file.handler));
                bytes.extend((file.rows.len() as u32).to_be_bytes());
                for (hash, is_there) in &file.rows {
                    bytes.extend(hash.to_be_bytes());
                    bytes.push(u8::from(*is_there));
                }
            }
            Some(bytes)
        })?;
        env.byte_array_from_slice(&found)
    })
    .resolve::<ThrowRuntimeExAndDefault>()
}

/// `static native byte[] stands(byte[] language, byte[] rows)`
///
/// `rows` has for each row its key, its English and what the game says for it in the language, in UTF-8 with the length
/// before each, or -1 when it says nothing. Gives a byte for each row: 0 when there is no word in it to translate, 1 when
/// it is not translated, and 2 when it is.
#[unsafe(no_mangle)]
pub extern "system" fn Java_gg_moru_mangchi_scan_Native_stands<'local>(
    mut env: EnvUnowned<'local>,
    _class: JClass<'local>,
    language: JByteArray<'local>,
    rows: JByteArray<'local>,
) -> JByteArray<'local> {
    env.with_env(|env| {
        let language = String::from_utf8_lossy_owned(env.convert_byte_array(&language)?);
        let rows = env.convert_byte_array(&rows)?;
        let mut left = &rows[..];
        let texts: Vec<Option<&str>> = std::iter::from_fn(|| take(&mut left)).collect();
        let way = Way { from: ENGLISH, to: &language };
        let stand = |row: &[Option<&str>]| match row {
            [Some(key), Some(source), said] => match way.stand(key, source, *said) {
                Stand::Wordless => 0,
                Stand::Open => 1,
                Stand::There => 2,
            },
            _ => 0,
        };
        let stands: Vec<u8> = texts.chunks(3).map(stand).collect();
        env.byte_array_from_slice(&stands)
    })
    .resolve::<ThrowRuntimeExAndDefault>()
}

/// `static native byte[] right(byte[] language, byte[] english, byte[] line)`
///
/// All in UTF-8. Gives the line as the game may show it, nothing in an array when that is just how it is, and
/// null when the game may not show it.
#[unsafe(no_mangle)]
pub extern "system" fn Java_gg_moru_mangchi_scan_Native_right<'local>(
    mut env: EnvUnowned<'local>,
    _class: JClass<'local>,
    language: JByteArray<'local>,
    english: JByteArray<'local>,
    line: JByteArray<'local>,
) -> JByteArray<'local> {
    env.with_env(|env| {
        let text = |bytes| env.convert_byte_array(bytes).map(String::from_utf8_lossy_owned);
        let pair = LangPair::new(ENGLISH, text(&language)?);
        let (english, line) = (text(&english)?, text(&line)?);
        match order::set_right(&pair, &english, &line) {
            Some(Cow::Owned(right)) => env.byte_array_from_slice(right.as_bytes()),
            Some(Cow::Borrowed(_)) => env.byte_array_from_slice(&[]),
            None => Ok(JByteArray::null()),
        }
    })
    .resolve::<ThrowRuntimeExAndDefault>()
}

/// `static native byte[] draw(byte[] language, byte[] png, byte[] recipe, byte[] fonts)`
///
/// `png` is a picture's file as it lies in its pack, `recipe` what the translation says about it, in JSON, and
/// `fonts` a folder with a `<sha256>.ttf` for each font; texts are in UTF-8. Gives the file with all the words
/// in the language. Else there is one line: `fonts <sha256> <sha256> …` for those the folder has not, or why
/// the picture stays as it is.
#[unsafe(no_mangle)]
pub extern "system" fn Java_gg_moru_mangchi_scan_Native_draw<'local>(
    mut env: EnvUnowned<'local>,
    _class: JClass<'local>,
    language: JByteArray<'local>,
    png: JByteArray<'local>,
    recipe: JByteArray<'local>,
    fonts: JByteArray<'local>,
) -> JByteArray<'local> {
    env.with_env(|env| {
        let text = |bytes| env.convert_byte_array(bytes).map(String::from_utf8_lossy_owned);
        let (language, fonts) = (text(&language)?, text(&fonts)?);
        let (png, recipe) = (env.convert_byte_array(&png)?, env.convert_byte_array(&recipe)?);
        env.byte_array_from_slice(&drawn(&language, &png, &recipe, Path::new(&fonts)))
    })
    .resolve::<ThrowRuntimeExAndDefault>()
}

fn drawn(language: &str, png: &[u8], recipe: &[u8], fonts: &Path) -> Vec<u8> {
    let Ok(recipe) = serde_json::from_slice::<Recipe>(recipe) else {
        return b"nobody can read how it is drawn".to_vec();
    };
    match moru_recipe::draw(language, png, &recipe, fonts) {
        Ok(png) => png,
        Err(Undrawn::Fonts(missing)) => {
            let names = missing.iter().map(|font| font.sha256);
            let words: Vec<&str> = ["fonts"].into_iter().chain(names).collect();
            words.join(" ").into_bytes()
        }
        Err(Undrawn::Stays(why)) => why.as_bytes().to_vec(),
    }
}

/// What `each` makes of all files, in their order; -1 for one it can make nothing of.
fn look_through(
    env: &mut Env,
    files: &[&str],
    threads: usize,
    each: impl Fn(&str, &AtomicBool) -> Option<Vec<u8>> + Sync,
) -> Result<Vec<u8>> {
    let pool = ThreadPoolBuilder::new()
        .num_threads(threads)
        .thread_name(|_| "code scan".to_owned())
        .build()
        .expect("the system has threads left");
    let stop = AtomicBool::new(false);
    let (done, all) = channel();
    let of_one = |file: &&str| {
        // One that the finder can't cope with must not take the others with it.
        let found = catch_unwind(AssertUnwindSafe(|| each(file, &stop)));
        let nothing = || (-1i32).to_be_bytes().to_vec();
        found.ok().flatten().unwrap_or_else(nothing)
    };
    pool.in_place_scope(|scope| {
        scope.spawn(|_| {
            let found: Vec<_> = files.par_iter().map(of_one).collect();
            _ = done.send(found.concat());
        });
        // Only this thread is one of Java's, so it is the one that can be interrupted.
        loop {
            if let Err(interrupted) = check_interrupted(env) {
                stop.store(true, Relaxed);
                return Err(interrupted);
            }
            match all.recv_timeout(PATIENCE) {
                Ok(found) => return Ok(found),
                Err(RecvTimeoutError::Timeout) => {}
                Err(RecvTimeoutError::Disconnected) => panic!("the search broke off"),
            }
        }
    })
}

/// Leaves an `InterruptedException` for Java when somebody wants this thread to end.
fn check_interrupted(env: &mut Env) -> Result<()> {
    let thread = jni_str!("java/lang/Thread");
    let is_interrupted = env.call_static_method(
        thread,
        jni_str!("interrupted"),
        jni_sig!(() -> jboolean),
        &[],
    )?;
    if is_interrupted.z()? {
        env.throw_new_void(jni_str!("java/lang/InterruptedException"))?;
    }
    Ok(())
}

fn put(bytes: &mut Vec<u8>, text: &str) {
    bytes.extend((text.len() as u32).to_be_bytes());
    bytes.extend(text.as_bytes());
}

/// The next text that has its length before it. None at the end.
fn take<'b>(bytes: &mut &'b [u8]) -> Option<Option<&'b str>> {
    let (length, rest) = bytes.split_first_chunk()?;
    let Ok(length) = usize::try_from(i32::from_be_bytes(*length)) else {
        *bytes = rest;
        return Some(None);
    };
    let (text, rest) = rest.split_at_checked(length)?;
    *bytes = rest;
    Some(Some(std::str::from_utf8(text).unwrap_or_default()))
}

fn rows_in(game: &Path, file: &str, way: Way, stop: &AtomicBool) -> Option<Vec<Rows>> {
    let path = game.join(file);
    if [".jar", ".zip"].iter().any(|end| file.ends_with(end)) {
        let mut archive = Archive::new(BufReader::new(File::open(path).ok()?)).ok()?;
        return rows::of_archive(&mut archive, way, &|| stop.load(Relaxed));
    }
    if !rows::may_have(file, way) {
        return Some(Vec::new());
    }
    let found = rows::of_file(file, &std::fs::read(path).ok()?, way);
    Some(found.into_iter().collect())
}

/// What the lines of a file are for: 1 quests, 2 books, 3 menus and 4 whatever else there is in data packs.
fn purpose(handler: Handler) -> u8 {
    match handler {
        Handler::FtbQuests | Handler::TheVaultQuest | Handler::BetterQuesting | Handler::Heracles => 1,
        Handler::Patchouli | Handler::TConstruct | Handler::Guide => 2,
        Handler::Menu => 3,
        _ => 4,
    }
}

/// The texts a player may see, by the key each has in its mod's language files.
fn find(jar: &Path, stop: &AtomicBool) -> Option<Vec<(String, String)>> {
    let mut jar = Archive::new(BufReader::new(File::open(jar).ok()?)).ok()?;
    let mods = code_text::find(&mut jar, ENGLISH, &|| stop.load(Relaxed))?;
    let texts = mods.into_iter().flat_map(|of| {
        // What only shows in F3 and what stands in a settings file as a comment nobody translates.
        let seen = of
            .texts
            .into_iter()
            .filter(|text| text.used == TextUse::Shown);
        seen.map(move |text| (code_text::key(&of.id, &text.text), text.text))
    });
    Some(texts.collect())
}
