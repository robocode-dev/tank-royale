---
id: CH-157
type: change
status: open
links: [G-001, P-009, CAP-027, ADR-065]
title: The web client is released as experimental, with a place to say what is missing
---

A player who opens a battle in the browser can see that this way of watching is experimental, and can say what they prefer and what they miss. The answers decide whether the web client is developed further. The [plan for the web client](../../docs/plans/P-009-web-first-battles.md) asks for this before the milestone about watching battles in a browser (M-057) can end.

## What was found

- The web client is finished as a battle view and is ready to go out with the next ordinary release. Nothing on the page, in the Swing client or on the website says that it is experimental, or asks for an opinion.
- The Rumble already has what is needed here: a form on GitHub, opened from the client. Players know the pattern, and the answers end up in one place.
- The Swing client has a **Feedback** menu for problems and new features. The web client is not mentioned there.
- Downloads cannot show which client people prefer, because both are in the same jar.

## What the player gets

- **On the page:** the word **Experimental** beside the name, and a link **Give feedback**. The link opens the form in a new tab, so the battle goes on.
- **In the Swing client:** **Battle > Open in Browser (experimental)**, and **Feedback > Web View Feedback...**, which opens the same form.
- **The form on GitHub** takes a minute or two. It asks:
  1. Where do you prefer to watch battles: in the browser, in the GUI, or does it depend? (required)
  2. Why?
  3. What do you miss in the browser, or what did not work?
  4. The version of Tank Royale, the browser and the operating system.
- **On the website:** the section about watching in the browser says that it is experimental, what that means, where it has been tried, and how to give feedback.

Experimental means that the page can change or be removed in a later release. It does not mean that battles can go wrong: the page only shows them, and bots, scores and recordings are the same.

**Added after the maintainer's first trial:** the page was silent until the maintainer changed the view. Browsers allow no sound before the player has clicked or pressed a key, and the page said so only in small grey text at the bottom. A button over the battle, **Click for sound**, says it instead and goes away when there is sound.

## What is sent

Nothing, until the player sends the form. The link fills in the version of Tank Royale, and nothing else. It has no address of a server, no secret and no names of bots. The program counts nothing and reports nothing by itself. The form is public and needs a GitHub account, and the website says so.

## How the answers are used

- The form gives its issues a label of their own, so they can be found together.
- Eight weeks after the release, the answers are summed up in an analysis in this repository, also what players say elsewhere, such as in GitHub Discussions. The maintainer then decides whether to go on, and the decision is recorded in the plan.
- Few answers are also an answer. The plan already says that the work can stop here, and what is built is useful without the rest.

## How it is built

The change is in the page, the menus of the Swing client, the website and a form in `.github/ISSUE_TEMPLATE`. The Swing client gives the page its version, as it already gives it the language and the address of the server. The texts on the page and in the menus come in all the languages the Swing client has. The form is in English, like the others. The server, the protocol and the Bot APIs do not change.

## The release

This change does not release anything. It makes the next ordinary release the experimental one, and the maintainer decides when that is. A separate test version is not suggested, because few would find it, and the plan asks what ordinary players prefer.

- The release is a minor one, 1.8.0, since it has new features and nothing that breaks the APIs.
- **It also has the corrected movement, turning and firing of bots.** The version of the engine's behaviour has gone from 3 to 4, so the Rumble's rankings start over when the Rumble moves to it. The changelog already says so. When the Rumble moves is decided separately.
- **macOS does not hold the release back.** If the maintainer has not tried the browsers there before it, the website says that macOS has not been tried, and the form shows who uses it. The milestone stays open until it has been tried.

## What could go wrong

- **Assumption most likely to fail:** that players answer at all. A form is only filled in by those who find it, so the link is on the page itself, and the release notes ask for answers.
- **Those who answer are not everybody.** People with a strong opinion and a GitHub account are heard the most, and classes at schools the least. The summary must say how many answered and not present it as a vote.
- **Alternative:** a thread in GitHub Discussions. It is easier to talk in, but the answers are harder to compare, and it needs an account too. It can still be used beside the form.
- **It could meet every criterion and still fail** if "experimental" scares players away from trying it. The word is therefore small and has a short explanation, and there is no warning to click away.

## What changes in the accepted requirements

Three new criteria for the web client (CAP-027). No accepted criterion changes.

- **WEB-026, integration:** the page says that it is experimental, also when no battle is shown, and has a link to the form. The link opens in a new tab, so that the battle goes on, and its address has the version of Tank Royale but no address of a server, secret or bot name.
- **WEB-027, integration:** the Swing client marks the command that opens the page as experimental, and has a command for feedback about it that opens the same form.

- **WEB-028, integration:** when the browser keeps the sound off because the player has not touched the page, a button over the battle asks for a click. It goes away when there is sound, when the player turns the sound off and when no battle is shown.

## Not part of this change

- The release itself, and moving the Rumble to it.
- Counting use or sending anything automatically.
- New features on the page.

## Human evidence

The maintainer opened the page from **Battle > Open in Browser (experimental)** in the GUI on 2026-12-28. In the first trial there was no sound until they changed the view, which led to the button **Click for sound**. They then tried the new version and were asked to check five things: the word for experimental on the page, the button for sound, that the link for feedback opens while the battle goes on, the command for feedback in the menu, and opening the page from the menu. They approved it.

The form itself could not be tried. GitHub shows a form only when it is on the main branch, and until then the link opens an ordinary new issue. The maintainer opens the form once after the push, and the label it uses must be created on GitHub. The check of the form's file in this change is that a test compares its address and field with those the page and the Swing client use.
