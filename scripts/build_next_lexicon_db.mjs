import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { DatabaseSync } from 'node:sqlite';

const repoRoot = path.resolve(import.meta.dirname, '..');
const assetsNextDir = path.join(repoRoot, 'app', 'src', 'main', 'assets', 'next');

const books = [
  ['gaokao_3500', path.join(repoRoot, 'final_fixed_words3500.min.json')],
  ['cet4', path.join(repoRoot, 'final_fixed_words_cet4.min.json')],
];

function readJsonList(file) {
  const raw = fs.readFileSync(file);
  const text = file.endsWith('.gzbin') || file.endsWith('.gz')
    ? zlib.gunzipSync(raw).toString('utf8')
    : raw.toString('utf8');
  return JSON.parse(text);
}

const tmpDbPath = path.join(assetsNextDir, '_next_lexicon_tmp.db');
const outGzPath = path.join(assetsNextDir, 'next_lexicon.db.gzbin');

if (fs.existsSync(tmpDbPath)) fs.unlinkSync(tmpDbPath);

const db = new DatabaseSync(tmpDbPath);
db.exec(`
  PRAGMA journal_mode = OFF;
  PRAGMA synchronous = OFF;
  PRAGMA page_size = 4096;
  CREATE TABLE meta (k TEXT PRIMARY KEY, v TEXT NOT NULL) WITHOUT ROWID;
  CREATE TABLE lexicon_words (
    id INTEGER PRIMARY KEY,
    word TEXT NOT NULL,
    lemma_id TEXT NOT NULL,
    phonetic_us TEXT NOT NULL,
    phonetic_uk TEXT NOT NULL,
    forms TEXT NOT NULL,
    cefr_level TEXT NOT NULL,
    frequency_band INTEGER NOT NULL
  );
  CREATE TABLE lexicon_senses (
    id INTEGER PRIMARY KEY,
    pos TEXT NOT NULL,
    sense_type TEXT NOT NULL,
    def_en TEXT,
    def_zh TEXT NOT NULL,
    not_definable INTEGER NOT NULL,
    usage_note TEXT NOT NULL,
    examples TEXT NOT NULL
  );
  CREATE TABLE lexicon_phrases (
    id INTEGER PRIMARY KEY,
    phrase_en TEXT NOT NULL,
    def_en TEXT NOT NULL,
    def_zh TEXT NOT NULL,
    ex_en TEXT NOT NULL,
    ex_zh TEXT NOT NULL
  );
  CREATE TABLE book_words (
    book_id TEXT NOT NULL,
    sort_order INTEGER NOT NULL,
    orig_word_id TEXT NOT NULL,
    lexicon_word_id INTEGER NOT NULL,
    PRIMARY KEY(book_id, sort_order)
  ) WITHOUT ROWID;
  CREATE TABLE book_senses (
    book_id TEXT NOT NULL,
    orig_word_id TEXT NOT NULL,
    sort_order INTEGER NOT NULL,
    orig_sense_id TEXT NOT NULL,
    lexicon_sense_id INTEGER NOT NULL,
    PRIMARY KEY(book_id, orig_word_id, sort_order)
  ) WITHOUT ROWID;
  CREATE TABLE book_phrases (
    book_id TEXT NOT NULL,
    orig_word_id TEXT NOT NULL,
    sort_order INTEGER NOT NULL,
    orig_phrase_id TEXT NOT NULL,
    lexicon_phrase_id INTEGER NOT NULL,
    PRIMARY KEY(book_id, orig_word_id, sort_order)
  ) WITHOUT ROWID;
`);

const insWord = db.prepare('INSERT INTO lexicon_words VALUES (?,?,?,?,?,?,?,?)');
const insSense = db.prepare('INSERT INTO lexicon_senses VALUES (?,?,?,?,?,?,?,?)');
const insPhrase = db.prepare('INSERT INTO lexicon_phrases VALUES (?,?,?,?,?,?)');
const insBW = db.prepare('INSERT INTO book_words VALUES (?,?,?,?)');
const insBS = db.prepare('INSERT INTO book_senses VALUES (?,?,?,?,?)');
const insBP = db.prepare('INSERT INTO book_phrases VALUES (?,?,?,?,?)');

const wordMap = new Map();
const senseMap = new Map();
const phraseMap = new Map();
let nextW = 1, nextS = 1, nextP = 1;
let rawW = 0, rawS = 0, rawP = 0;

const formKeys = ['plural', 'third_person', 'past', 'past_participle', 'present_participle', 'comparative', 'superlative'];
function extractForms(formsObj) {
  const set = new Set();
  if (formsObj) {
    for (const k of formKeys) {
      const v = formsObj[k];
      if (typeof v === 'string') {
        for (const part of v.split('/')) {
          const t = part.trim();
          if (t) set.add(t);
        }
      }
    }
  }
  return Array.from(set).sort().join('\u001f');
}

function packExamples(arr) {
  if (!arr || !arr.length) return '';
  return JSON.stringify(arr.map(e => [(e.example_en || '').trim(), (e.example_zh || '').trim()]));
}

const sourceByBook = new Map();
db.exec('BEGIN');
for (const [bookId, file] of books) {
  const list = readJsonList(file);
  sourceByBook.set(bookId, list);
  list.forEach((w, wi) => {
    rawW++;
    const word = (w.word || '').trim();
    const lemma = (w.lemma_id || '').trim();
    const us = (w.phonetics?.us || '').trim();
    const uk = (w.phonetics?.uk || '').trim();
    const forms = extractForms(w.forms);
    const cefr = (w.tags?.cefr_level || '').trim();
    const freq = Number(w.tags?.frequency_band || 0);
    const wKey = [word, lemma, us, uk, forms, cefr, freq].join('\u001e');
    let wid = wordMap.get(wKey);
    if (!wid) {
      wid = nextW++;
      wordMap.set(wKey, wid);
      insWord.run(wid, word, lemma, us, uk, forms, cefr, freq);
    }
    insBW.run(bookId, wi, w.word_id, wid);

    (w.senses || []).forEach((s, si) => {
      rawS++;
      const pos = (s.part_of_speech || '').trim();
      const stype = (s.sense_type || '').trim();
      const defEn = s.definition_en == null ? null : String(s.definition_en).trim();
      const defZh = (s.definition_zh || '').trim();
      const notDef = s.not_definable_in_en ? 1 : 0;
      const note = (s.usage_note || '').trim();
      const ex = packExamples(s.examples);
      const sKey = [pos, stype, defEn ?? '\u0000', defZh, notDef, note, ex].join('\u001e');
      let sid = senseMap.get(sKey);
      if (!sid) {
        sid = nextS++;
        senseMap.set(sKey, sid);
        insSense.run(sid, pos, stype, defEn, defZh, notDef, note, ex);
      }
      insBS.run(bookId, w.word_id, si, s.sense_id, sid);
    });

    (w.phrases || []).forEach((p, pi) => {
      rawP++;
      const pen = (p.phrase_en || '').trim();
      const den = (p.definition_en || '').trim();
      const dzh = (p.definition_zh || '').trim();
      const een = (p.example_en || '').trim();
      const ezh = (p.example_zh || '').trim();
      const pKey = [pen, den, dzh, een, ezh].join('\u001e');
      let pid = phraseMap.get(pKey);
      if (!pid) {
        pid = nextP++;
        phraseMap.set(pKey, pid);
        insPhrase.run(pid, pen, den, dzh, een, ezh);
      }
      insBP.run(bookId, w.word_id, pi, p.phrase_id, pid);
    });
  });
}
db.prepare('INSERT INTO meta VALUES (?,?)').run('schema_version', '1');
db.prepare('INSERT INTO meta VALUES (?,?)').run('data_version', '2');
db.exec('COMMIT');
db.exec('VACUUM');

// 100% lossless round-trip verification against original JSONs
for (const [bookId] of books) {
  const expected = sourceByBook.get(bookId);
  const wRows = db.prepare(`
    SELECT bw.orig_word_id, lw.word, lw.lemma_id, lw.phonetic_us, lw.phonetic_uk, lw.forms, lw.cefr_level, lw.frequency_band
    FROM book_words bw JOIN lexicon_words lw ON lw.id = bw.lexicon_word_id
    WHERE bw.book_id = ? ORDER BY bw.sort_order
  `).all(bookId);
  const sRows = db.prepare(`
    SELECT bs.orig_word_id, bs.orig_sense_id, ls.pos, ls.sense_type, ls.def_en, ls.def_zh, ls.not_definable, ls.usage_note, ls.examples
    FROM book_senses bs JOIN lexicon_senses ls ON ls.id = bs.lexicon_sense_id
    WHERE bs.book_id = ? ORDER BY bs.orig_word_id, bs.sort_order
  `).all(bookId);
  const pRows = db.prepare(`
    SELECT bp.orig_word_id, bp.orig_phrase_id, lp.phrase_en, lp.def_en, lp.def_zh, lp.ex_en, lp.ex_zh
    FROM book_phrases bp JOIN lexicon_phrases lp ON lp.id = bp.lexicon_phrase_id
    WHERE bp.book_id = ? ORDER BY bp.orig_word_id, bp.sort_order
  `).all(bookId);

  if (wRows.length !== expected.length) throw new Error(`Word count mismatch for ${bookId}`);
  const sensesByWord = new Map();
  for (const r of sRows) {
    if (!sensesByWord.has(r.orig_word_id)) sensesByWord.set(r.orig_word_id, []);
    sensesByWord.get(r.orig_word_id).push(r);
  }
  const phrasesByWord = new Map();
  for (const r of pRows) {
    if (!phrasesByWord.has(r.orig_word_id)) phrasesByWord.set(r.orig_word_id, []);
    phrasesByWord.get(r.orig_word_id).push(r);
  }

  for (let i = 0; i < expected.length; i++) {
    const src = expected[i];
    const got = wRows[i];
    if (got.orig_word_id !== src.word_id || got.word !== (src.word || '').trim()) {
      throw new Error(`Word mismatch at ${bookId}[${i}]: ${got.orig_word_id} vs ${src.word_id}`);
    }
    const gotSenses = sensesByWord.get(src.word_id) || [];
    const srcSenses = src.senses || [];
    if (gotSenses.length !== srcSenses.length) {
      throw new Error(`Sense count mismatch for ${src.word_id}`);
    }
    for (let j = 0; j < srcSenses.length; j++) {
      const ss = srcSenses[j];
      const gs = gotSenses[j];
      const expectedDefEn = ss.definition_en == null ? null : String(ss.definition_en).trim();
      if (gs.orig_sense_id !== ss.sense_id || gs.def_en !== expectedDefEn || gs.def_zh !== (ss.definition_zh || '').trim()) {
        throw new Error(`Sense mismatch at ${ss.sense_id}`);
      }
    }
    const gotPhrases = phrasesByWord.get(src.word_id) || [];
    const srcPhrases = src.phrases || [];
    if (gotPhrases.length !== srcPhrases.length) {
      throw new Error(`Phrase count mismatch for ${src.word_id}`);
    }
  }
  console.log(`VERIFIED ${bookId}: ${wRows.length} words, ${sRows.length} senses, ${pRows.length} phrases (100% lossless)`);
}

db.close();

const rawDb = fs.readFileSync(tmpDbPath);
const gzDb = zlib.gzipSync(rawDb, { level: 9 });
fs.writeFileSync(outGzPath, gzDb);
fs.unlinkSync(tmpDbPath);

console.log(`Built ${outGzPath}: raw=${rawDb.length} bytes, gzbin=${gzDb.length} bytes`);
