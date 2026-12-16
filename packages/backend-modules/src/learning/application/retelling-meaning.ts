// The target and the learner's words are visible to the same model. A correction
// can leak into the back-translation. Check the latter against the learner alone,
// never edit it or use it as evidence for the assessment.
export function consistentRetellingMeaning(
  transcript: string,
  meaning: string,
) {
  if (!/\p{Script=Han}/u.test(meaning)) return false;
  const en = transcript.normalize("NFKC").toLowerCase().replaceAll("’", "'");
  const zh = meaning.normalize("NFKC");
  if (/^(?:你说的|译文|中文翻译)\s*[，,:：]/u.test(zh)) return false;
  if (
    /\b(?:not|never|without|no)\b|n't\b/u.test(en) &&
    !/[不没未别无非莫]/u.test(zh)
  )
    return false;

  // Compare weekday names separately so the 一 in 星期一 is not a quantity.
  const days = [
    ...en.matchAll(
      /\b(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\b/gu,
    ),
  ].map(([day]) => weekdays.indexOf(day));
  const translatedDays = [...zh.matchAll(weekdayZh)].map(([, day]) =>
    "一二三四五六日".indexOf(day === "天" ? "日" : day!),
  );
  if (days.join() !== translatedDays.join()) return false;

  const spoken = en
    .replace(/:00\b/gu, "")
    .replace(numberWord, (number: string) =>
      String(
        number.split(/[ -]/u).reduce((sum, word) => sum + values.get(word)!, 0),
      ),
    );
  const translated = normalizeNumbersZh(zh);
  // An identical hour can still refer to opposite halves of the day.
  if (
    (/\bmorning\b|\d\s*a\.?m\b/u.test(spoken) &&
      !/早|上午|凌晨|清晨/u.test(zh)) ||
    (/\b(?:afternoon|evening)\b|\d\s*p\.?m\b/u.test(spoken) &&
      !/下午|晚|傍晚|午后|中午/u.test(zh))
  )
    return false;
  const sourceValues = numbers(spoken);
  const translatedValues = numbers(translated);
  // 一 is also common in nonnumeric expressions such as 想一想 and 一起.
  if (!sourceValues.length && !/[0-9]点/u.test(translated)) {
    return translatedValues.every((value) => value === "1");
  }
  return sourceValues.join() === translatedValues.join();
}

// If the quote was omitted, an explicit numerical correction can support
// highlighting a single substitution. Feedback about just one number is insufficient.
export function correctionMentionsBothNumbers(
  actual: string,
  expected: string,
  feedback: string,
): boolean {
  const toNumber = (word: string) =>
    /^\d+$/u.test(word) ? Number(word) : values.get(word.toLowerCase());
  const source = toNumber(actual);
  const reference = toNumber(expected);
  if (source === undefined || reference === undefined || source === reference)
    return false;
  const cited = numbers(normalizeNumbersZh(feedback.normalize("NFKC")));
  return cited.includes(String(source)) && cited.includes(String(reference));
}

function normalizeNumbersZh(text: string) {
  return text
    .replace(weekdayZh, " ")
    .replace(/:00\b/gu, "")
    .replace(/点半/gu, "点30")
    .replace(/[零〇一二两三四五六七八九十百千万]+/gu, chineseNumber);
}

const weekdays = [
  "monday",
  "tuesday",
  "wednesday",
  "thursday",
  "friday",
  "saturday",
  "sunday",
];
const weekdayZh = /(?:星期|礼拜|周)([一二三四五六日天])/gu;
const units = "zero one two three four five six seven eight nine".split(" ");
const teens =
  "ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(
    " ",
  );
const tens = "twenty thirty forty fifty sixty seventy eighty ninety".split(" ");
const values = new Map([
  ...[...units, ...teens].map((word, i) => [word, i] as const),
  ...tens.map((word, i) => [word, (i + 2) * 10] as const),
]);
const numberWord = new RegExp(
  `\\b(?:(?:${tens.join("|")})(?:[ -](?:${units.slice(1).join("|")}))?|${[...units, ...teens].join("|")})\\b`,
  "gu",
);

function numbers(text: string) {
  return [...text.replace(/(?<=\d),(?=\d{3}\b)/gu, "").matchAll(/\d+/gu)].map(
    ([value]) => value.replace(/^0+(?=\d)/u, ""),
  );
}

function chineseNumber(text: string): string {
  const digits = text
    .replaceAll("两", "二")
    .replaceAll("〇", "零")
    .replace(/[零一二三四五六七八九]/gu, (digit) =>
      String("零一二三四五六七八九".indexOf(digit)),
    );
  if (/^\d+$/u.test(digits)) return digits;
  const parts =
    /^(?:(\d)?万)?(?:(\d)千)?(?:0?(\d)百)?(?:0?(\d)?十)?(?:0?(\d))?$/u.exec(
      digits,
    );
  if (!parts) return " ";
  const [, myriad, thousands, hundreds, tens, ones] = parts;
  return String(
    Number(myriad ?? 0) * 10000 +
      Number(thousands ?? 0) * 1000 +
      Number(hundreds ?? 0) * 100 +
      Number(tens ?? (digits.includes("十") ? 1 : 0)) * 10 +
      Number(ones ?? 0),
  );
}
