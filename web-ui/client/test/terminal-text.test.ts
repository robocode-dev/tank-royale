import {expect, it} from 'vitest';
import examples from '../../../lib/look/src/test/resources/terminal-text.json';
import {terminalLines} from '../src/terminal-text.js';

// `AnsiLineParserTest` in the Swing client reads the same examples.
it.each(examples)('WEB-016: Positive: terminal colors and styles are read as in the Swing client: $text', ({text, lines}) => {
  expect(terminalLines(text)).toEqual(lines);
});
