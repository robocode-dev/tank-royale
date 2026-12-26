import ca from '../texts/ca.json';
import da from '../texts/da.json';
import en from '../texts/en.json';
import es from '../texts/es.json';

export type TextKey = keyof typeof en;

export const LANGUAGES: Record<string, Record<TextKey, string>> = {en, ca, da, es};

/** The language of the Swing client, which it puts in the address, or else of the browser. */
export function chooseLanguage(search: string, browserLanguages: readonly string[]): string {
  const wanted = [new URLSearchParams(search).get('lang') ?? '', ...browserLanguages];
  return wanted.map(tag => tag.slice(0, 2).toLowerCase()).find(tag => tag in LANGUAGES) ?? 'en';
}

export function format(text: string, value: string | number) {
  return text.replace('{0}', () => String(value));
}
