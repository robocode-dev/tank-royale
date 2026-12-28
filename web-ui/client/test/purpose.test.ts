import {readdirSync, readFileSync} from 'node:fs';
import {expect, it} from 'vitest';

it('Arch: every test says what it is for: one acceptance criterion, or Unit or Arch', () => {
  const folder = new URL('./', import.meta.url);
  const nameless = readdirSync(folder).filter(file => file.endsWith('.test.ts')).flatMap(file =>
    [...readFileSync(new URL(file, folder), 'utf8').matchAll(/\bit(?:\.each\(.*\))?\(\s*(['"`])(.*?)\1/g)]
      .map(match => match[2]!)
      .filter(name => !/^((WEB|SND)-\d{3}|Unit|Arch): /.test(name) || (name.match(/(WEB|SND)-\d{3}/g)?.length ?? 0) > 1)
      .map(name => `${file}: ${name}`));
  expect(nameless).toEqual([]);
});
