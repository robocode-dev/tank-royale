const FORM = 'https://github.com/robocode-dev/tank-royale/issues/new?template=web_client_feedback.yml';

/**
 * The form for what players think of the page. It gets the version, which the Swing client puts in the address of the page,
 * and nothing else about the player, the server or the battle.
 */
export function feedbackPage(search: string): string {
  const version = new URLSearchParams(search).get('version');
  return version ? `${FORM}&version=${encodeURIComponent(version)}` : FORM;
}
