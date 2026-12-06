# The Rumble in the GUI

Everything you need for the Rumble is in the **Rumble** menu of the Tank Royale desktop program. The Rumble is a public Beta.

<ThemeImage
  dark-src="/images/gui/dark/rumble-menu.png"
  light-src="/images/gui/light/rumble-menu.png"
  alt="The Rumble menu"
/>

| Menu item | What it does | Needs GitHub sign-in |
|-----------|--------------|----------------------|
| **Get started** | Shows the three ways to take part | No |
| **Submit or update bot** | [Checks your bot and sends it to the Rumble](bot-author-guide.md) | Yes, to send |
| **My bots** | [Shows where your bots stand](bot-author-guide.md#follow-your-bots) | Yes |
| **Download bots** | [Gets other people's bots to read and practise against](download-bots.md) | No |
| **Contribute battles** | [Runs ranked battles on your computer](client-guide.md) | Yes |
| **Results and queue** | [Shows the results your computer has sent](client-guide.md#results-and-queue) | No |
| **Rankings** | Opens the [live dashboard](https://robocode-dev.github.io/rumble-data/) in your browser | No |
| **GitHub Account** | Signs you in and out | |
| **Help** | Opens these pages in your browser | No |
| **Feedback** | Opens the Rumble feedback form for a problem or feature suggestion | No, to open the form |

## Get started

**Get started** shows the three ways to take part and takes you straight to each of them. **Give feedback** opens the Rumble feedback form.

<ThemeImage
  dark-src="/images/gui/dark/rumble-get-started.png"
  light-src="/images/gui/light/rumble-get-started.png"
  alt="Get started"
/>

## GitHub account

You need a free GitHub account to submit bots and to contribute battles. You can create one on GitHub's own page from this screen.

<ThemeImage
  dark-src="/images/gui/dark/rumble-account-signed-out.png"
  light-src="/images/gui/light/rumble-account-signed-out.png"
  alt="GitHub Account before signing in"
/>

To sign in:

1. Press **Sign in with GitHub**.
2. Open the GitHub page that the screen offers, and enter the code it shows. The code is copied for you.
3. Approve the access in your browser. The screen then registers you with the Rumble and shows your client ID.

<ThemeImage
  dark-src="/images/gui/dark/rumble-account-signed-in.png"
  light-src="/images/gui/light/rumble-account-signed-in.png"
  alt="GitHub Account after signing in"
/>

The client ID names your computer in the results you send. Your sign-in is kept encrypted on your computer. **Sign out** removes it. Access at GitHub stops only when you also revoke the Rumble app in your GitHub settings. Never share the sign-in code or the `signin.bin` file with anyone.

## Feedback

Choose **Rumble > Feedback > Report a Problem...** if something went wrong, or **Rumble > Feedback > Suggest a New Feature...** if you have an idea. Both open the [Rumble feedback form](https://github.com/robocode-dev/tank-royale/issues/new?template=rumble_feedback.yml) in your browser with the matching category selected. **Rumble > Get started > Give feedback** opens the same form so you can choose a category yourself.

GitHub sign-in is required to submit the form. Keep tokens, sign-in codes and other secrets out of your feedback. For general Tank Royale feedback, use **Help > Feedback**.
