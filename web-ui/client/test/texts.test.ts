import {describe, expect, it} from 'vitest';
import {tankIcon} from '../src/tank-icon.js';
import {DEFAULT_COLORS} from '../src/battle.js';
import {chooseLanguage, format, LANGUAGES} from '../src/texts.js';

describe('Unit: the texts', () => {
  it('Unit: every language has the same texts, with a place for the same values', () => {
    const describeTexts = (texts: Record<string, string>) =>
      Object.entries(texts).map(([key, text]) => `${key}${(text.match(/\{\d\}/g) ?? []).sort().join('')}`).sort();
    for (const texts of Object.values(LANGUAGES)) {
      expect(describeTexts(texts)).toEqual(describeTexts(LANGUAGES.en!));
      expect(Object.values(texts).every(text => text.trim())).toBe(true);
    }
  });

  it('Unit: the language of the Swing client comes before that of the browser', () => {
    expect(chooseLanguage('?lang=da', ['es-ES'])).toBe('da');
    expect(chooseLanguage('', ['fr', 'es-ES'])).toBe('es');
    expect(chooseLanguage('?lang=xx', ['constructor'])).toBe('en');
  });

  it('Unit: a value is put in as it is', () => {
    expect(format('{0} wins', '$& <b>')).toBe('$& <b> wins');
    expect(format('{1} before {0}', '{1}', 2)).toBe('2 before {1}');
  });

  it('Unit: a color from the server cannot add anything to the page', () => {
    const icon = tankIcon(['"/><script>', ...DEFAULT_COLORS.slice(1)] as unknown as typeof DEFAULT_COLORS);
    expect(icon).not.toContain('script');
  });
});
