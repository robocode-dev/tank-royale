import {describe, expect, it} from 'vitest';
import {BotTexts} from '../src/bot-texts.js';
import {bot, killed, tick} from './server.js';

const notes = (texts: BotTexts, id = 1) => texts.of(id)?.notes.map(({kind, text, round, turn}) => [kind, text, round, turn]);

describe('what the bots have written', () => {
  it('WEB-016: Positive: both outputs are kept with their turn, below the round they belong to', () => {
    const texts = new BotTexts();
    texts.add(tick(1, {botStates: [bot(1, {stdOut: 'a\n'}), bot(2)]}), 1, true);
    texts.add(tick(2, {botStates: [bot(1, {stdOut: 'b', stdErr: 'wrong'}), bot(2)]}), 2, false);
    texts.add(tick(3, {botStates: [bot(2)], events: [killed(1)]}), 3, false);
    texts.add(tick(1, {roundNumber: 2, botStates: [bot(1, {stdOut: 'c'}), bot(2)]}), 4, true);
    expect(notes(texts)).toEqual([['round', '', 1, 1], ['output', 'a\n', 1, 1], ['output', 'b', 1, 2],
      ['error', 'wrong', 1, 2], ['destroyed', '', 1, 3], ['round', '', 2, 1], ['output', 'c', 2, 1]]);
    expect(notes(texts, 2)).toEqual([['round', '', 1, 1], ['round', '', 2, 1]]);
  });

  it('WEB-016: Positive: it is known where the text begins when the page was opened during a round', () => {
    const texts = new BotTexts();
    texts.add(tick(345, {roundNumber: 2}), 1, true);
    expect(notes(texts)).toEqual([['begin', '', 2, 345]]);
  });

  it('WEB-016: Negative: the text of a bot is not taken for that of another bot with the same number in the next battle', () => {
    const texts = new BotTexts();
    texts.add(tick(1, {botStates: [bot(1, {name: 'Walls', stdOut: 'I am Walls'})]}), 1, true);
    texts.add(tick(1, {botStates: [bot(1, {name: 'Fire', stdOut: 'I am Fire'})]}), 2, true);
    expect(texts.of(1)!.name).toBe('Fire');
    expect(notes(texts)).toEqual([['round', '', 1, 1], ['output', 'I am Fire', 1, 1]]);
  });

  it('WEB-016: Negative: something in a recording that is not text is left out', () => {
    const texts = new BotTexts();
    texts.add(tick(1, {botStates: [bot(1, {stdOut: 5 as unknown as string, stdErr: {} as unknown as string})]}), 1, true);
    expect(notes(texts)).toEqual([['round', '', 1, 1]]);
  });

  it('WEB-017: Positive: the newest text of each bot is kept up to a limit', () => {
    const texts = new BotTexts(1000);
    for (let turn = 1; turn <= 500; turn++) {
      texts.add(tick(turn, {botStates: [bot(1, {stdOut: `turn ${turn}`.padEnd(20)}), bot(2)]}), turn, turn === 1);
      expect(texts.of(1)!.notes.length).toBeLessThanOrEqual(64);
    }
    const kept = texts.of(1)!.notes;
    expect(kept.length).toBeGreaterThanOrEqual(50);
    expect(kept.at(-1)!.text).toContain('turn 500');
    texts.add(tick(501, {botStates: [bot(1, {stdOut: `${'x'.repeat(5000)}end`})]}), 501, false);
    expect(texts.of(1)!.notes.at(-1)!.text).toMatch(/^x{997}end$/);
  });

  it('WEB-018: Positive: the notes until any moment are found', () => {
    const texts = new BotTexts();
    for (const moment of [3, 5, 5, 9]) texts.add(tick(moment, {botStates: [bot(1, {stdOut: 'x'})]}), moment, false);
    expect([0, 3, 4, 5, 8, 9, 99].map(moment => texts.of(1)!.countUntil(moment))).toEqual([0, 2, 2, 4, 4, 5, 5]);
    expect([2, 3].map(moment => texts.of(1)!.hasWritten(moment))).toEqual([false, true]);
  });
});
