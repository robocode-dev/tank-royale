# Classic Robocode robots

Robots written for Classic Robocode can fight in Tank Royale through the [Robocode API bridge](https://github.com/robocode-dev/robocode-api-bridge). The bridge turns a compiled Classic robot jar into a Tank Royale bot, and the robot then runs through a reproduction of the Classic robot API, so it does not need to be changed or recompiled.


<ThemeImage
  dark-src="/images/gui/dark/classic-menu.png"
  light-src="/images/gui/light/classic-menu.png"
  alt="The Classic menu with import, update, guide and feedback commands"
/>

## What you need

- A full JDK 11 or newer. The bridge's bots start as Java source, which needs the compiler that only a JDK has; a Java runtime (JRE) alone is not enough. Tank Royale uses the Java in `JAVA_HOME` when it is set, otherwise `java` on the path.
- Classic robot jars: a folder of them, such as a LiteRumble collection, or a Classic Robocode installation.

## Import your robots

### Open the import dialog

Choose **Classic > Import Robots...**.

<ThemeImage
  dark-src="/images/gui/dark/classic-import.png"
  light-src="/images/gui/light/classic-import.png"
  alt="The Classic Robocode Robots dialog before installing the bridge"
/>

### Install or update the bridge

Press **Install Bridge...** the first time. Tank Royale asks GitHub for the newest bridge compatible with this version of Tank Royale and shows the download size before you confirm. It checks the file size, SHA-256 and version before keeping the download.

<ThemeImage
  dark-src="/images/gui/dark/classic-bridge-confirmation.png"
  light-src="/images/gui/light/classic-bridge-confirmation.png"
  alt="Confirmation showing the bridge version and download size"
/>

To update later, use **Check for Update...** in the dialog or **Classic > Check for Bridge Update...**. The update uses the same confirmation dialog. Tank Royale imports your existing robots again so that they use the new bridge and retain what they have learned.

### Choose a folder and import

Press **Browse...** and select the folder of robot JARs or the Classic Robocode installation. You can also enter the folder path directly. Then press **Import**.

<ThemeImage
  dark-src="/images/gui/dark/classic-folder-picker.png"
  light-src="/images/gui/light/classic-folder-picker.png"
  alt="The Robot folder picker with an example folder selected"
/>

### Review the results

The table shows each robot jar's result: imported, already imported, or failed with the reason. Tank Royale adds its folder of imported robots to the bot root directories, so the robots appear among the bots when you start a battle. Importing the same folder again updates the robots and keeps what they have learned.


<ThemeImage
  dark-src="/images/gui/dark/classic-import-results.png"
  light-src="/images/gui/light/classic-import-results.png"
  alt="The import results table showing two successfully imported sample robots"
/>

A team jar becomes a team entry with its members. Select the team entry in the battle dialog to let the members play as a team.

## When something goes wrong

The screen explains the bridge's errors in plain words. The most common is a Java without a compiler: install a JDK, set `JAVA_HOME` to it and restart Tank Royale.

If a robot fails to import or behaves differently than in Classic Robocode, select it and press **Report a Problem...** on the screen; for a problem with no particular robot, choose **Classic > Feedback > Report a Problem...**. **Classic > Feedback > Suggest a New Feature...** opens the bridge's form for ideas. Your browser opens the bridge's problem form with the bridge, Tank Royale and Java versions, the operating system and the robot jar's name filled in. No folder names from your computer are filled in, and you can read and change everything before you submit it.

**Classic > Bridge Guide** opens the bridge's own [guide](https://github.com/robocode-dev/robocode-api-bridge/blob/main/guide/README.md), which explains how to use it without Tank Royale's screen and lists what does not yet behave exactly as in Classic Robocode.
