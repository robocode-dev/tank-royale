/**
 * Decides which moment of a live battle is shown. Turns arrive unevenly over the network, so the shown moment stays about
 * a turn behind the newest and moves at the speed the turns arrive with. That lets the view glide between two turns.
 */
export class Playhead {
  /** The moment shown, as a turn number with a fraction. */
  position = 0;
  private newest = 0;
  private hasStarted = false;
  private turnsPerSecond = 30;
  /** The turn and time the speed was last measured. */
  private measured = {turn: 0, at: 0};

  /** Shows a new round from its first known turn. */
  restart() {
    this.hasStarted = false;
  }

  /** Tells that a turn has arrived, with the time in milliseconds. */
  onTurn(turn: number, now: number) {
    this.newest = turn;
    if (!this.hasStarted) {
      this.hasStarted = true;
      this.position = turn;
      this.measured = {turn, at: now};
      return;
    }
    // Turns often arrive a few at a time, so the speed is measured over a while.
    const seconds = (now - this.measured.at) / 1000;
    if (seconds < MEASURED_SECONDS) return;
    const measured = Math.min(MAX_TURNS_PER_SECOND, (turn - this.measured.turn) / seconds);
    this.turnsPerSecond += (measured - this.turnsPerSecond) * (1 - Math.exp(-seconds / SMOOTHING_SECONDS));
    this.measured = {turn, at: now};
  }

  /** Moves on by the time since the last picture. */
  advance(seconds: number) {
    const behind = this.newest - this.position;
    if (behind > Math.max(MAX_TURNS_BEHIND, this.turnsPerSecond * MAX_SECONDS_BEHIND)) {
      this.position = this.newest - TURNS_BEHIND; // the page was hidden, or the computer cannot keep up
      return;
    }
    const wanted = Math.max(TURNS_BEHIND, this.turnsPerSecond * SECONDS_BEHIND);
    // It never stands still before the newest turn, so it ends there when the battle is paused.
    const speed = this.turnsPerSecond * Math.min(2, Math.max(0.25, 1 + (behind - wanted) / Math.max(4, wanted)));
    this.position = Math.min(this.newest, this.position + speed * seconds);
  }
}

const MEASURED_SECONDS = 0.1;
const SMOOTHING_SECONDS = 0.4;
const MAX_TURNS_PER_SECOND = 1000;
const TURNS_BEHIND = 1;
const SECONDS_BEHIND = 0.03;
const MAX_TURNS_BEHIND = 12;
const MAX_SECONDS_BEHIND = 0.4;
