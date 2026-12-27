import {Battle} from './battle.js';
import type {Recording} from './recording.js';

/** Plays a recording. The viewer decides which turn is shown, unlike in a live battle. */
export class Playback {
  /** The battle as it was at the moment shown, and one turn more while it plays, so that the view can glide between them. */
  readonly battle = new Battle();
  /** The moment shown, counted in turns from the beginning of the recording, with a fraction while it plays. */
  position = 0;
  isPlaying = false;
  turnsPerSecond = 30;
  /** The recording has been played to its end, so the results are known. */
  hasFinished = false;
  /** The last turn the battle has received. */
  private received = -1;

  constructor(readonly recording: Recording) {
    this.goTo(0);
  }

  /** The turn shown, as in the battle, with a fraction. */
  get turn() {
    const {recording} = this;
    const index = Math.floor(this.position);
    const turn = recording.turnNumber(index);
    if (index >= recording.roundAt(index).last) return turn;
    return turn + (this.position - index) * (recording.turnNumber(index + 1) - turn);
  }

  /** Plays on, or from the beginning after the end. */
  play() {
    if (this.hasFinished) this.goTo(0);
    this.isPlaying = true;
  }

  /** Stops at a whole turn. */
  pause() {
    if (!this.isPlaying) return;
    this.isPlaying = false;
    const {last} = this.recording.roundAt(Math.floor(this.position));
    this.show(Math.min(Math.ceil(this.position), last));
  }

  /** Shows the turn after or before. */
  step(turns: number) {
    this.pause();
    this.goTo(this.position + turns);
  }

  goTo(index: number) {
    this.hasFinished = false;
    this.show(Math.max(0, Math.min(this.recording.length - 1, Math.round(index))));
  }

  /** Moves on by the time since the last picture. */
  advance(seconds: number) {
    if (!this.isPlaying) return;
    const {last} = this.recording.roundAt(Math.floor(this.position));
    if (this.position >= last && last === this.recording.length - 1) {
      this.isPlaying = false;
      this.hasFinished = true;
      if (this.recording.end) this.battle.receive(this.recording.end);
      return;
    }
    const next = this.position + this.turnsPerSecond * seconds;
    // The last turn of a round is always shown, and so is the first of the next, also when it plays fast.
    this.position = Math.min(next, this.position < last ? last : last + 1);
    const index = Math.floor(this.position);
    this.receiveUntil(Math.min(index + 1, this.recording.roundAt(index).last));
  }

  private show(index: number) {
    this.position = index;
    this.receiveUntil(index);
  }

  /** Makes the battle know the turns up to this one and none after it. */
  private receiveUntil(index: number) {
    const start = this.recording.memoryBefore(index);
    if (this.received > index || this.received < start.index || this.battle.phase === 'ended') {
      this.battle.restore(start.memory);
      this.received = start.index;
    }
    while (this.received < index) this.battle.receive(this.recording.tick(++this.received));
  }
}
