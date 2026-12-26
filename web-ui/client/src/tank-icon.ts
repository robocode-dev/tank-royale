import {type BotColors, DEFAULT_COLORS} from './battle.js';

/** A small drawing of a bot in its colors, seen from above. The colors come from the server, so they are checked. */
export function tankIcon(colors: BotColors) {
  const [body, turret, radar, gun, tracks] =
    colors.map((color, i) => /^#[\da-f]{3,8}$/i.test(color) ? color : DEFAULT_COLORS[i]);
  return `<g fill="${tracks}"><rect x="-18" y="-18" width="36" height="9.7" rx="1.5"/>
    <rect x="-18" y="8.3" width="36" height="9.7" rx="1.5"/></g>
    <rect x="-15.8" y="-12.2" width="31.6" height="24.4" rx="1" fill="${body}"/>
    <rect x="-15.8" y="-12.2" width="7.2" height="24.4" fill="#0006"/>
    <path d="M6-2.6h6v1h12v3.2h-12v1h-6z" fill="${gun}"/>
    <rect x="-9.3" y="-7.9" width="15.8" height="15.8" rx="1" fill="${turret}" stroke="#0009"/>
    <rect x="-9" y="-7.5" width="4.7" height="15" fill="#0006"/><circle r="2.6" fill="${radar}"/>
    <path d="M-1-8.5Q-10.8 0-1 8.5z" fill="${radar}" stroke="#0006" stroke-width=".7"/>`;
}
