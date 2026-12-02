export interface SyntheticSurah {
  readonly number: number;
  readonly name_ar: string;
  readonly ayah_count: number;
}

const syntheticSurahs: readonly SyntheticSurah[] = [
  { number: 1, name_ar: "سورة تجريبية 1", ayah_count: 7 },
  { number: 2, name_ar: "سورة تجريبية 2", ayah_count: 12 },
  { number: 3, name_ar: "سورة تجريبية 3", ayah_count: 5 },
  { number: 4, name_ar: "سورة تجريبية 4", ayah_count: 9 },
  { number: 5, name_ar: "سورة تجريبية 5", ayah_count: 4 }
];

export function getSyntheticSurahs(): readonly SyntheticSurah[] {
  return syntheticSurahs;
}
